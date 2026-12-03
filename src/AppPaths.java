import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** 应用目录与配置读写。路径基于程序所在目录，不依赖启动时的当前工作目录。 */
final class AppPaths {
    private static final Path APP_DIR = resolveAppDir();
    private static final Path CONFIG_DIR = APP_DIR.resolve("history_record");

    private AppPaths() {
    }

    private static Path resolveAppDir() {
        String appPath = System.getProperty("jpackage.app-path");
        if (appPath != null && !appPath.isBlank()) {
            return Paths.get(appPath).getParent();
        }
        try {
            Path location = Paths.get(AppPaths.class.getProtectionDomain().getCodeSource()
                    .getLocation().toURI());
            return Files.isDirectory(location) ? location : location.getParent();
        } catch (Exception ignored) {
            return Paths.get(System.getProperty("user.dir", ".")).toAbsolutePath();
        }
    }

    static Path appDir() {
        return APP_DIR;
    }

    static Path configDir() {
        return CONFIG_DIR;
    }

    static void ensureConfigDir() throws IOException {
        Files.createDirectories(CONFIG_DIR);
    }

    /** 把用户输入净化成安全文件名，拒绝路径分隔符与保留字符。 */
    static String safeConfigName(String raw) {
        if (raw == null) {
            return "";
        }
        String name = raw.trim();
        if (name.toLowerCase().endsWith(".cfg")) {
            name = name.substring(0, name.length() - 4);
        }
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 32 || "\\/:*?\"<>|".indexOf(c) >= 0 || c == '.' && i == 0 && name.length() > 1 && name.charAt(1) == '.') {
                sb.append('_');
            } else {
                sb.append(c);
            }
        }
        name = sb.toString().trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) {
            return "";
        }
        return (name.length() > 80 ? name.substring(0, 80) : name) + ".cfg";
    }

    static Path configFile(String displayName) {
        String fileName = displayName.toLowerCase().endsWith(".cfg")
                ? safeConfigName(displayName.substring(0, displayName.length() - 4) + ".cfg")
                : safeConfigName(displayName + ".cfg");
        return fileName.isEmpty() ? null : CONFIG_DIR.resolve(fileName);
    }

    static List<String> readLines(Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }

    static void writeLines(Path file, List<String> lines) throws IOException {
        ensureConfigDir();
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    static boolean isSensitiveKey(String key) {
        if (key == null) {
            return false;
        }
        String k = key.toLowerCase();
        return k.contains("token") || k.contains("secret") || k.contains("password")
                || k.contains("appkey") || k.contains("app-key") || k.contains("authorization")
                || k.equals("cookie");
    }
}
