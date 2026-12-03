import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** 系统命令执行：参数数组形式、主机白名单、超时与强制回收，杜绝命令注入。 */
final class CommandRunner {
    private static final Pattern HOST = Pattern.compile(
            "^(?=.{1,253}$)[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$");
    private static final Pattern IPV4 = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$");

    private CommandRunner() {
    }

    static boolean isValidHost(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String value = host.trim();
        return IPV4.matcher(value).matches() || HOST.matcher(value).matches();
    }

    static List<String> pingCommand(String host, int count) {
        List<String> cmd = new ArrayList<>();
        cmd.add("ping");
        if (isWindows()) {
            cmd.add("-n");
        } else {
            cmd.add("-c");
        }
        cmd.add(String.valueOf(Math.max(1, Math.min(count, 100))));
        cmd.add(host);
        return cmd;
    }

    static List<String> tracertCommand(String host) {
        List<String> cmd = new ArrayList<>();
        cmd.add(isWindows() ? "tracert" : "traceroute");
        if (isWindows()) {
            cmd.add("-d");
        }
        cmd.add(host);
        return cmd;
    }

    static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    static Charset consoleCharset() {
        return isWindows() ? Charset.forName("GBK") : java.nio.charset.StandardCharsets.UTF_8;
    }

    /** 合并 stdout/stderr，逐行回调，超时后强制结束进程。 */
    static int run(List<String> command, Consumer<String> onLine, long timeoutSeconds) {
        Process process = null;
        Thread reader = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectErrorStream(true);
            process = builder.start();
            final Process current = process;
            reader = new Thread(() -> {
                try (BufferedReader in = new BufferedReader(
                        new InputStreamReader(current.getInputStream(), consoleCharset()))) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        onLine.accept(line);
                    }
                } catch (Exception ignored) {
                    // 进程被强制结束时读取中断属正常情况
                }
            }, "cmd-reader");
            reader.setDaemon(true);
            reader.start();

            if (!process.waitFor(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly();
                onLine.accept("超时：命令执行超过 " + timeoutSeconds + " 秒，已终止");
                return -1;
            }
            reader.join(1000);
            return process.exitValue();
        } catch (Exception e) {
            onLine.accept("错误：" + e.getMessage());
            return -1;
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
            if (reader != null && reader.isAlive()) {
                reader.interrupt();
            }
        }
    }
}
