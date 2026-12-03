import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.HashSet;
import java.util.Set;

/**
 * 字体适配：自动挑选系统里"能显示中文"的字体，彻底杜绝小方框/乱码。
 * 精简 JRE 下 Swing 的字体 fallback 可能失效，因此显式指定含中文字形的字体。
 */
public final class Fonts {
    /** 界面字体：优先微软雅黑，逐级回退到任意含中文字形的系统字体。 */
    public static final String UI = pick(new String[]{
            "Microsoft YaHei UI", "Microsoft YaHei", "微软雅黑",
            "SimHei", "黑体", "SimSun", "宋体",
            "Noto Sans CJK SC", "Source Han Sans SC", "WenQuanYi Micro Hei"
    });

    /**
     * 等宽字体：优先中文等宽字体；宋体本身中英文等宽且含中文字形，是 Win10+ 上的理想选择。
     * 避免用 Consolas——它不含中文字形，精简 JRE 下 fallback 失效会显示小方框。
     */
    public static final String MONO = pick(new String[]{
            "Sarasa Mono SC", "Sarasa Fixed SC", "等距更纱黑体 SC",
            "SimSun", "宋体", "NSimSun", "新宋体",
            "Microsoft YaHei UI", "Microsoft YaHei", "微软雅黑",
            "SimHei", "黑体"
    });

    private Fonts() {
    }

    private static String pick(String[] candidates) {
        Set<String> installed = new HashSet<>();
        try {
            for (String name : GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getAvailableFontFamilyNames()) {
                installed.add(name.toLowerCase());
            }
        } catch (Exception ignored) {
            // 极端环境下取不到字体列表，退回候选中的第一个能显示中文的
        }
        for (String name : candidates) {
            if ((installed.isEmpty() || installed.contains(name.toLowerCase()))
                    && new Font(name, Font.PLAIN, 12).canDisplay('中')) {
                return name;
            }
        }
        // 兜底：遍历全部已安装字体，找第一个能显示中文的
        for (String name : installed) {
            if (new Font(name, Font.PLAIN, 12).canDisplay('中')) {
                return name;
            }
        }
        return "Dialog";
    }

    public static Font ui(int style, int size) {
        return new Font(UI, style, size);
    }

    public static Font mono(int style, int size) {
        return new Font(MONO, style, size);
    }
}
