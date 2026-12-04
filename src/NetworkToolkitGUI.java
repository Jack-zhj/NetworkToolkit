import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Vector;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.TitledBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;

/** 万能网络小工具：Swing 单窗口 + 统一网络层，无第三方依赖。 */
public class NetworkToolkitGUI extends JFrame {
    private static final Color PRIMARY = new Color(173, 216, 230);
    private static final Color SECONDARY = new Color(135, 206, 250);
    private static final Color SUCCESS = new Color(34, 139, 34);
    private static final Color WARNING = new Color(191, 149, 0);
    private static final Color DANGER = new Color(198, 40, 40);
    private static final Color BACKGROUND = new Color(240, 248, 255);
    private static final Color CARD = Color.WHITE;
    private static final String[] MENU = {
            "Ping测试", "Telnet端口测试", "Tracert路由追踪", "域名解析", "CURL HTTP测试",
            "URL拨测监控", "API接口测试", "IP地址计算器", "IP地址分配规划"
    };
    private static final int MAX_OUTPUT_CHARS = 200_000;
    private static final Pattern SECRET_JSON = Pattern.compile(
            "(?i)\"(token|access[_-]?token|secret|app[_-]?key|app[_-]?secret|password|authorization)\"\\s*:\\s*\"[^\"]*\"");
    private static final long serialVersionUID = 1L;

    private JPanel contentPanel;
    private JTextArea outputArea;
    private final transient ExecutorService executor = Executors.newFixedThreadPool(10, daemonFactory("nt-worker"));
    private transient ScheduledExecutorService monitorService;
    private transient ScheduledFuture<?> monitorTask;
    private transient ExecutorService batchExecutor;
    private transient Thread monitorThread;
    private volatile boolean monitoring;
    private String charset = StandardCharsets.UTF_8.name();

    public static void main(String[] args) {
        System.setProperty("sun.java2d.d3d", "false");
        // HttpClient 在类初始化时读取该开关；提前设置，由 Net 按请求显式控制是否校验主机名。
        System.setProperty("jdk.internal.httpclient.disableHostnameVerification", "true");
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // 使用默认外观
        }
        installGlobalFonts();
        SwingUtilities.invokeLater(() -> {
            try {
                new NetworkToolkitGUI().setVisible(true);
            } catch (Exception e) {
                JOptionPane.showMessageDialog(null, "程序启动失败：" + e.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    /** 全局替换 Swing 默认字体为含中文字形的字体，避免精简 JRE 下出现小方框。 */
    private static void installGlobalFonts() {
        java.util.Enumeration<Object> keys = UIManager.getDefaults().keys();
        while (keys.hasMoreElements()) {
            Object key = keys.nextElement();
            Object value = UIManager.get(key);
            if (value instanceof javax.swing.plaf.FontUIResource font) {
                UIManager.put(key, new javax.swing.plaf.FontUIResource(
                        Fonts.UI, font.getStyle(), font.getSize()));
            }
        }
    }

    private static ThreadFactory daemonFactory(String prefix) {
        return runnable -> {
            Thread thread = new Thread(runnable, prefix);
            thread.setDaemon(true);
            return thread;
        };
    }

    @SuppressWarnings("this-escape")
    public NetworkToolkitGUI() {
        setTitle("万能网络小工具 v" + Version.NUMBER);
        setSize(1200, 800);
        setMinimumSize(new Dimension(1000, 700));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        try {
            URL iconUrl = NetworkToolkitGUI.class.getResource("/app_icon.png");
            if (iconUrl != null) {
                setIconImage(Toolkit.getDefaultToolkit().createImage(iconUrl));
            }
        } catch (Exception ignored) {
            // 图标缺失不影响运行
        }
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }
        });

        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(BACKGROUND);
        root.setBorder(new EmptyBorder(10, 10, 10, 10));
        root.add(createTopBar(), BorderLayout.NORTH);

        JPanel menu = new JPanel();
        menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
        menu.setBackground(CARD);
        menu.setPreferredSize(new Dimension(250, 0));
        menu.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(189, 195, 199)), new EmptyBorder(10, 10, 10, 10)));
        for (int i = 0; i < MENU.length; i++) {
            JButton button = menuButton(MENU[i]);
            int index = i;
            button.addActionListener(e -> showPanel(index));
            menu.add(button);
            menu.add(Box.createRigidArea(new Dimension(0, 10)));
        }
        root.add(menu, BorderLayout.WEST);

        contentPanel = new JPanel(new BorderLayout());
        contentPanel.setBackground(CARD);
        contentPanel.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(189, 195, 199)), new EmptyBorder(10, 10, 10, 10)));
        showWelcome();
        root.add(contentPanel, BorderLayout.CENTER);
        setContentPane(root);
    }

    private JPanel createTopBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(PRIMARY);
        bar.setBorder(new EmptyBorder(15, 20, 15, 20));
        JPanel titles = new JPanel();
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        titles.setOpaque(false);
        JLabel title = new JLabel("万能网络小工具 v" + Version.NUMBER);
        title.setFont(Fonts.ui(Font.BOLD, 24));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel author = new JLabel("作者：夸父逐日小分队");
        author.setFont(Fonts.ui(Font.BOLD, 14));
        titles.add(title);
        titles.add(Box.createVerticalStrut(8));

        JPanel authorLine = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        authorLine.setOpaque(false);
        authorLine.setAlignmentX(Component.LEFT_ALIGNMENT);
        authorLine.add(author);
        authorLine.add(Box.createHorizontalStrut(14));
        JLabel support = new JLabel("技术支持");
        support.setFont(Fonts.ui(Font.BOLD, 14));
        support.setForeground(new Color(0, 90, 190));
        support.setCursor(new Cursor(Cursor.HAND_CURSOR));
        support.setToolTipText("点击查看技术支持联系方式");
        support.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                JOptionPane.showMessageDialog(NetworkToolkitGUI.this,
                        "联系QQ:1577038926", "技术支持", JOptionPane.INFORMATION_MESSAGE);
            }
        });
        authorLine.add(support);
        titles.add(authorLine);
        bar.add(titles, BorderLayout.WEST);
        return bar;
    }

    private JButton menuButton(String text) {
        JButton button = new JButton(text);
        button.setFont(Fonts.ui(Font.PLAIN, 14));
        button.setFocusPainted(false);
        button.setMaximumSize(new Dimension(230, 45));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setBackground(BACKGROUND);
        button.setBorder(BorderFactory.createCompoundBorder(
                new LineBorder(new Color(189, 195, 199)), new EmptyBorder(10, 15, 10, 15)));
        button.setHorizontalAlignment(JButton.LEFT);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                button.setBackground(SECONDARY);
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setBackground(BACKGROUND);
            }
        });
        return button;
    }

    private void showPanel(int index) {
        contentPanel.removeAll();
        switch (index) {
            case 0 -> pingPanel();
            case 1 -> telnetPanel();
            case 2 -> tracertPanel();
            case 3 -> dnsPanel();
            case 4 -> curlPanel();
            case 5 -> monitorPanel();
            case 6 -> SwingUtilities.invokeLater(() -> new ApiTester().setVisible(true));
            case 7 -> ipCalculatorPanel();
            case 8 -> ipAllocationPanel();
            default -> showWelcome();
        }
        contentPanel.revalidate();
        contentPanel.repaint();
    }

    private void showWelcome() {
        contentPanel.setLayout(new BorderLayout());
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(50, 50, 50, 50));
        JLabel title = new JLabel("欢迎使用万能网络小工具");
        title.setFont(Fonts.ui(Font.BOLD, 32));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel desc = new JLabel("<html><div style='text-align:center'>"
                + "Ping、Telnet、Tracert、DNS、HTTP、URL监控、API测试、IP规划<br><br>从左侧菜单选择功能开始使用"
                + "</div></html>");
        desc.setFont(Fonts.ui(Font.PLAIN, 14));
        desc.setAlignmentX(Component.CENTER_ALIGNMENT);
        panel.add(Box.createVerticalGlue());
        panel.add(title);
        panel.add(Box.createVerticalStrut(20));
        panel.add(desc);
        panel.add(Box.createVerticalGlue());
        contentPanel.add(panel, BorderLayout.CENTER);
    }

    private JPanel toolPanel(String title, String description) {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(CARD);
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel h1 = new JLabel(title);
        h1.setFont(Fonts.ui(Font.BOLD, 20));
        h1.setForeground(PRIMARY);
        JLabel h2 = new JLabel(description);
        h2.setFont(Fonts.ui(Font.PLAIN, 12));
        h2.setForeground(new Color(127, 140, 141));
        header.add(h1, BorderLayout.NORTH);
        header.add(h2, BorderLayout.SOUTH);
        panel.add(header, BorderLayout.NORTH);
        return panel;
    }

    /** 灰色样例提示：光标进入即清空；未输入时 getText() 始终返回空串，避免样例被当成真实输入。 */
    private static class HintTextField extends JTextField {
        private static final long serialVersionUID = 1L;
        private final String hint;
        private final Color normalForeground;
        private boolean showingHint;

        HintTextField(String hint) {
            super();
            this.hint = hint == null ? "" : hint;
            this.normalForeground = getForeground();
            setFont(Fonts.ui(Font.PLAIN, 14));
            applyHint();
        }

        private void applyHint() {
            showingHint = true;
            super.setText(hint);
            setForeground(Color.GRAY);
        }

        private void applyNormal(String value) {
            showingHint = false;
            super.setText(value == null ? "" : value);
            setForeground(normalForeground);
        }

        @Override
        public void setText(String t) {
            if (isFocusOwner()) {
                applyNormal(t);
            } else if (t == null || t.isEmpty() || hint.equals(t)) {
                applyHint();
            } else {
                applyNormal(t);
            }
        }

        @Override
        public String getText() {
            return showingHint ? "" : super.getText();
        }

        @Override
        protected void processFocusEvent(FocusEvent e) {
            super.processFocusEvent(e);
            if (e.getID() == FocusEvent.FOCUS_GAINED && showingHint) {
                applyNormal("");
            } else if (e.getID() == FocusEvent.FOCUS_LOST && super.getText().isEmpty()) {
                applyHint();
            }
        }
    }

    /** 与 HintTextField 行为一致的多行版本，用于 API 的 Headers / Body 样例。 */
    private static class HintTextArea extends JTextArea {
        private static final long serialVersionUID = 1L;
        private final String hint;
        private final Color normalForeground;
        private boolean showingHint;

        HintTextArea(String hint) {
            super();
            this.hint = hint == null ? "" : hint;
            this.normalForeground = getForeground();
            applyHint();
        }

        private void applyHint() {
            showingHint = true;
            super.setText(hint);
            setForeground(Color.GRAY);
        }

        private void applyNormal(String value) {
            showingHint = false;
            super.setText(value == null ? "" : value);
            setForeground(normalForeground);
        }

        @Override
        public void setText(String t) {
            if (isFocusOwner()) {
                applyNormal(t);
            } else if (t == null || t.isEmpty() || hint.equals(t)) {
                applyHint();
            } else {
                applyNormal(t);
            }
        }

        @Override
        public String getText() {
            return showingHint ? "" : super.getText();
        }

        @Override
        protected void processFocusEvent(FocusEvent e) {
            super.processFocusEvent(e);
            if (e.getID() == FocusEvent.FOCUS_GAINED && showingHint) {
                applyNormal("");
            } else if (e.getID() == FocusEvent.FOCUS_LOST && super.getText().isEmpty()) {
                applyHint();
            }
        }
    }

    private static JTextField placeholder(String text) {
        return new HintTextField(text);
    }

    /** 为日志区安装右键菜单：复制所选 / 复制全部 / 全选 / 清空。 */
    private static void installTextActions(JTextArea area) {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem copySelected = new JMenuItem("复制所选");
        JMenuItem copyAll = new JMenuItem("复制全部");
        JMenuItem selectAll = new JMenuItem("全选");
        JMenuItem clear = new JMenuItem("清空");
        copySelected.addActionListener(e -> area.copy());
        copyAll.addActionListener(e -> {
            area.selectAll();
            area.copy();
        });
        selectAll.addActionListener(e -> area.selectAll());
        clear.addActionListener(e -> area.setText(""));
        menu.add(copySelected);
        menu.add(copyAll);
        menu.add(selectAll);
        menu.addSeparator();
        menu.add(clear);
        area.setComponentPopupMenu(menu);
    }

    /** 在日志区上方加一个一键清空按钮，同时保留右键菜单。 */
    private static JPanel logPanel(JTextArea area, String buttonText) {
        JPanel wrapper = new JPanel(new BorderLayout());
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        JButton clear = new JButton(buttonText);
        clear.setFont(Fonts.ui(Font.PLAIN, 12));
        clear.setCursor(new Cursor(Cursor.HAND_CURSOR));
        clear.addActionListener(e -> area.setText(""));
        bar.add(clear);
        wrapper.add(bar, BorderLayout.NORTH);
        wrapper.add(new JScrollPane(area), BorderLayout.CENTER);
        installTextActions(area);
        return wrapper;
    }

    private static JButton runButton() {
        JButton button = new JButton("执行 Execute");
        button.setFont(Fonts.ui(Font.BOLD, 14));
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
        return button;
    }

    private JTextArea attachOutput(JPanel panel, JPanel form) {
        outputArea = new JTextArea();
        outputArea.setEditable(false);
        outputArea.setFont(Fonts.mono(Font.PLAIN, 13));
        outputArea.setLineWrap(true);
        outputArea.setWrapStyleWord(true);
        outputArea.setBackground(new Color(250, 250, 250));
        outputArea.setBorder(new EmptyBorder(10, 10, 10, 10));
        panel.add(form, BorderLayout.NORTH);
        panel.add(logPanel(outputArea, "清空日志"), BorderLayout.CENTER);
        contentPanel.add(panel);
        return outputArea;
    }

    private static void addRow(JPanel form, GridBagConstraints c, String label, JComponent field,
                               int row, double weight) {
        c.gridy = row;
        c.gridx = 0;
        c.weightx = 0;
        c.gridwidth = 1;
        c.insets = new Insets(5, 5, 5, 5);
        form.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = weight;
        form.add(field, c);
    }

    private void appendOutput(String text, Color color) {
        SwingUtilities.invokeLater(() -> {
            if (outputArea == null) {
                return;
            }
            outputArea.append(text);
            Document doc = outputArea.getDocument();
            if (doc.getLength() > MAX_OUTPUT_CHARS) {
                try {
                    doc.remove(0, doc.getLength() / 5);
                } catch (BadLocationException ignored) {
                    // 忽略并发裁剪异常
                }
            }
            outputArea.setCaretPosition(doc.getLength());
        });
    }

    private void clearOutput() {
        SwingUtilities.invokeLater(() -> {
            if (outputArea != null) {
                outputArea.setText("");
            }
        });
    }

    private void shutdown() {
        monitoring = false;
        if (monitorTask != null) {
            monitorTask.cancel(false);
        }
        if (monitorService != null) {
            monitorService.shutdownNow();
        }
        if (batchExecutor != null) {
            batchExecutor.shutdownNow();
        }
        if (monitorThread != null) {
            monitorThread.interrupt();
        }
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(2, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        dispose();
        System.exit(0);
    }

    // ---------------- Ping / Telnet / Tracert / DNS ----------------

    private void pingPanel() {
        JPanel panel = toolPanel("Ping测试", "测试与目标主机的连通性");
        JTextField hostField = placeholder("输入IP、域名或URL（如 8.8.8.8 或 https://example.com）");
        JSpinner count = new JSpinner(new SpinnerNumberModel(4, 1, 100, 1));
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, "目标地址:", hostField, 0, 1.0);
        addRow(form, c, "Ping次数:", count, 1, 0.3);
        JButton button = runButton();
        c.gridx = 2;
        c.gridy = 0;
        c.gridheight = 2;
        c.insets = new Insets(5, 15, 5, 5);
        form.add(button, c);
        button.addActionListener(e -> {
            String host = normalizeHost(hostField.getText());
            if (host.isEmpty()) {
                JOptionPane.showMessageDialog(this, "请输入目标地址！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (!CommandRunner.isValidHost(host)) {
                JOptionPane.showMessageDialog(this, "目标地址不合法，仅允许IP或域名！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            runPing(host, (Integer) count.getValue());
        });
        attachOutput(panel, form);
    }

    /** 从域名、IP、URL、host:port 中提取真正用于 DNS 解析的主机名。 */
    private static String extractHost(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            return "";
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            try {
                URI uri = URI.create(value);
                if (uri.getHost() != null) {
                    return uri.getHost().replace("[", "").replace("]", "");
                }
                if (uri.getRawAuthority() != null) {
                    return authorityHost(uri.getRawAuthority());
                }
            } catch (Exception ignored) {
                // 继续按普通文本处理
            }
        }
        return authorityHost(value);
    }

    private static String authorityHost(String authority) {
        String value = authority == null ? "" : authority.trim();
        int at = value.lastIndexOf('@');
        if (at >= 0) {
            value = value.substring(at + 1);
        }
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            return end > 0 ? value.substring(1, end) : value;
        }
        int slash = value.indexOf('/');
        if (slash > 0) {
            value = value.substring(0, slash);
        }
        int question = value.indexOf('?');
        if (question > 0) {
            value = value.substring(0, question);
        }
        int hash = value.indexOf('#');
        if (hash > 0) {
            value = value.substring(0, hash);
        }
        int colon = value.lastIndexOf(':');
        if (colon > 0 && value.substring(colon + 1).matches("\\d+")) {
            return value.substring(0, colon);
        }
        return value;
    }

    private static String normalizeHost(String raw) {
        return extractHost(raw);
    }

    private void runPing(String host, int count) {
        clearOutput();
        appendOutput("开始Ping测试...\n目标: " + host + "\n次数: " + count + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        executor.submit(() -> {
            int code = CommandRunner.run(CommandRunner.pingCommand(host, count),
                    line -> appendOutput(line + "\n", Color.BLACK), 60);
            appendOutput("\n" + "=".repeat(50) + (code == 0 ? "\n✓ Ping测试成功完成\n" : "\n✗ Ping测试失败\n"),
                    code == 0 ? SUCCESS : DANGER);
        });
    }

    private void telnetPanel() {
        JPanel panel = toolPanel("Telnet端口测试", "测试目标端口是否开放");
        JTextField hostField = placeholder("输入IP地址或域名");
        JTextField portField = placeholder("输入端口号 (1-65535)");
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, "主机地址:", hostField, 0, 1.0);
        addRow(form, c, "端口号:", portField, 1, 0.3);
        JButton button = runButton();
        c.gridx = 2;
        c.gridy = 0;
        c.gridheight = 2;
        c.insets = new Insets(5, 15, 5, 5);
        form.add(button, c);
        button.addActionListener(e -> {
            String host = hostField.getText().trim();
            try {
                int port = Integer.parseInt(portField.getText().trim());
                if (!CommandRunner.isValidHost(host) || port < 1 || port > 65535) {
                    JOptionPane.showMessageDialog(this, "主机或端口不合法！", "错误", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                runTelnet(host, port);
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "端口号必须是数字！", "错误", JOptionPane.ERROR_MESSAGE);
            }
        });
        attachOutput(panel, form);
    }

    private void runTelnet(String host, int port) {
        clearOutput();
        appendOutput("开始Telnet端口测试...\n主机: " + host + "\n端口: " + port + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        executor.submit(() -> {
            long start = System.currentTimeMillis();
            try (Socket socket = new Socket()) {
                socket.connect(new java.net.InetSocketAddress(host, port), 5000);
                socket.setSoTimeout(2000);
                appendOutput("连接成功！\n", SUCCESS);
                appendOutput("响应时间: " + (System.currentTimeMillis() - start) + " ms\n", Color.BLACK);
                appendOutput("远程地址: " + socket.getRemoteSocketAddress() + "\n", Color.BLACK);
                appendOutput("本地地址: " + socket.getLocalSocketAddress() + "\n", Color.BLACK);
                appendOutput("\n" + "=".repeat(50) + "\n✓ 端口 " + port + " 开放\n", SUCCESS);
            } catch (Exception ex) {
                appendOutput("连接失败！\n原因: " + ex.getMessage() + "\n", DANGER);
                appendOutput("\n" + "=".repeat(50) + "\n✗ 端口关闭或不可达\n", DANGER);
            }
        });
    }

    private void tracertPanel() {
        JPanel panel = toolPanel("Tracert路由追踪", "追踪数据包到达目标的路径");
        JTextField hostField = placeholder("输入IP地址或域名");
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, "目标地址:", hostField, 0, 1.0);
        JButton button = runButton();
        c.gridx = 2;
        c.gridy = 0;
        c.gridheight = 1;
        c.insets = new Insets(5, 15, 5, 5);
        form.add(button, c);
        button.addActionListener(e -> {
            String host = normalizeHost(hostField.getText());
            if (!CommandRunner.isValidHost(host)) {
                JOptionPane.showMessageDialog(this, "请输入合法的IP或域名！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            runTracert(host);
        });
        attachOutput(panel, form);
    }

    private void runTracert(String host) {
        clearOutput();
        appendOutput("开始Tracert路由追踪...\n目标: " + host + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        executor.submit(() -> {
            int code = CommandRunner.run(CommandRunner.tracertCommand(host),
                    line -> appendOutput(line + "\n", Color.BLACK), 120);
            appendOutput("\n" + "=".repeat(50) + (code == 0 ? "\n✓ 路由追踪完成\n" : "\n✗ 路由追踪未完成\n"),
                    code == 0 ? SUCCESS : WARNING);
        });
    }

    private void dnsPanel() {
        JPanel panel = toolPanel("域名解析", "DNS正向/反向解析");
        JTextField input = placeholder("输入域名、IP或URL（如 https://4a.qhdx.com/index）");
        JRadioButton forward = new JRadioButton("正向解析 (域名→IP)", true);
        JRadioButton reverse = new JRadioButton("反向解析 (IP→域名)");
        ButtonGroup group = new ButtonGroup();
        group.add(forward);
        group.add(reverse);
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, "输入内容:", input, 0, 1.0);
        c.gridx = 0;
        c.gridy = 1;
        c.gridwidth = 2;
        JPanel radios = new JPanel(new FlowLayout(FlowLayout.LEFT));
        radios.add(forward);
        radios.add(reverse);
        form.add(radios, c);
        JButton button = runButton();
        c.gridx = 2;
        c.gridy = 0;
        c.gridwidth = 1;
        c.gridheight = 2;
        c.insets = new Insets(5, 15, 5, 5);
        form.add(button, c);
        button.addActionListener(e -> {
            String value = input.getText().trim();
            if (value.isEmpty()) {
                JOptionPane.showMessageDialog(this, "请输入域名或IP！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            runDns(value, forward.isSelected());
        });
        attachOutput(panel, form);
    }

    private void runDns(String input, boolean forward) {
        clearOutput();
        String target = extractHost(input);
        appendOutput("开始DNS解析...\n输入: " + input + "\n类型: " + (forward ? "正向解析" : "反向解析")
                + "\n解析目标: " + target + (target.equals(input) ? "" : "（已从输入中提取主机名）")
                + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        executor.submit(() -> {
            try {
                if (forward) {
                    InetAddress[] addresses = InetAddress.getAllByName(target);
                    appendOutput("解析结果:\n", Color.BLACK);
                    for (int i = 0; i < addresses.length; i++) {
                        appendOutput((i + 1) + ". IP地址: " + addresses[i].getHostAddress() + "\n", SUCCESS);
                        appendOutput("   主机名: " + addresses[i].getHostName() + "\n", Color.BLACK);
                    }
                    appendOutput("\n共解析到 " + addresses.length + " 个IP地址\n", Color.BLACK);
                } else {
                    String host = InetAddress.getByName(target).getCanonicalHostName();
                    appendOutput("解析结果:\nIP地址: " + target + "\n", Color.BLACK);
                    appendOutput(host.equals(target) ? "域名: 无（可能没有PTR记录）\n" : "域名: " + host + "\n",
                            host.equals(target) ? WARNING : SUCCESS);
                }
                appendOutput("\n" + "=".repeat(50) + "\n✓ DNS解析完成\n", SUCCESS);
            } catch (Exception ex) {
                appendOutput("\n解析失败: " + ex.getMessage() + "\n", DANGER);
            }
        });
    }

    private void curlPanel() {
        JPanel panel = toolPanel("CURL HTTP测试", "测试HTTP/HTTPS请求");
        JTextField urlField = placeholder("输入URL（如 https://www.example.com）");
        JComboBox<String> method = new JComboBox<>(new String[]{"GET", "POST", "PUT", "DELETE", "HEAD"});
        JCheckBox bypass = new JCheckBox("跳过SSL证书验证", false);
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, "URL:", urlField, 0, 1.0);
        addRow(form, c, "请求方法:", method, 1, 0.3);
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 2;
        form.add(bypass, c);
        JButton button = runButton();
        c.gridx = 2;
        c.gridy = 0;
        c.gridwidth = 1;
        c.gridheight = 3;
        c.insets = new Insets(5, 15, 5, 5);
        form.add(button, c);
        button.addActionListener(e -> {
            String url = urlField.getText().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                JOptionPane.showMessageDialog(this, "URL必须以http://或https://开头！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (bypass.isSelected()) {
                warnSslBypass();
            }
            runCurl(url, String.valueOf(method.getSelectedItem()), !bypass.isSelected());
        });
        attachOutput(panel, form);
    }

    private void warnSslBypass() {
        JOptionPane.showMessageDialog(this,
                "跳过证书验证会使HTTPS连接失去防中间人保护，仅建议在内网自签名环境临时使用。",
                "安全提示", JOptionPane.WARNING_MESSAGE);
    }

    private void runCurl(String url, String method, boolean sslVerify) {
        clearOutput();
        appendOutput("开始CURL测试...\nURL: " + url + "\n方法: " + method + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        executor.submit(() -> {
            try {
                Net.Result result = Net.request(method, url, null, null, null, charset, sslVerify);
                appendOutput("响应信息:\n", Color.BLACK);
                appendOutput("状态码: " + result.status() + " " + result.message() + "\n",
                        result.ok() ? SUCCESS : DANGER);
                appendOutput("响应时间: " + result.elapsedMs() + " ms\n\n", Color.BLACK);
                appendOutput("响应头:\n", Color.BLACK);
                result.headers().forEach((k, v) -> appendOutput(k + ": " + v + "\n", Color.BLACK));
                appendOutput("\n响应内容（前2000字符）:\n" + "-".repeat(50) + "\n", Color.BLACK);
                String body = result.body();
                appendOutput(body.length() > 2000 ? body.substring(0, 2000) + "\n...(内容已截断)" : body, Color.BLACK);
                appendOutput("\n" + "=".repeat(50) + "\n✓ CURL测试完成\n", SUCCESS);
            } catch (Exception ex) {
                appendOutput("\n错误: " + ex.getMessage() + "\n", DANGER);
            }
        });
    }

    // ---------------- URL 监控 ----------------

    private void monitorPanel() {
        JPanel panel = toolPanel("URL拨测监控", "监控URL的可用性和响应时间");
        JTextField urlField = placeholder("https://www.example.com");
        JComboBox<String> method = new JComboBox<>(new String[]{"GET", "POST", "PUT", "DELETE", "HEAD"});
        JComboBox<String> mode = new JComboBox<>(new String[]{"单次", "并发"});
        JSpinner total = new JSpinner(new SpinnerNumberModel(100, 1, 100000, 1));
        JSpinner batch = new JSpinner(new SpinnerNumberModel(10, 1, 500, 1));
        JSpinner interval = new JSpinner(new SpinnerNumberModel(1, 1, 3600, 1));
        JCheckBox bypass = new JCheckBox("跳过SSL证书验证", false);

        JPanel params = new JPanel(new GridBagLayout());
        params.setBorder(new TitledBorder("请求参数"));
        JButton plus = new JButton("+");
        JButton minus = new JButton("-");
        plus.addActionListener(e -> addParamRow(params));
        minus.addActionListener(e -> {
            if (params.getComponentCount() >= 2) {
                params.remove(params.getComponentCount() - 1);
                params.remove(params.getComponentCount() - 1);
                params.revalidate();
                params.repaint();
            }
        });
        addParamRow(params);

        JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(new EmptyBorder(10, 10, 10, 10));
        JPanel line1 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        line1.add(new JLabel("URL:"));
        urlField.setPreferredSize(new Dimension(450, 25));
        line1.add(urlField);
        line1.add(new JLabel("模式:"));
        line1.add(mode);
        line1.add(new JLabel("总请求数:"));
        line1.add(total);
        form.add(line1);
        JPanel line2 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        line2.add(new JLabel("单次提交:"));
        line2.add(batch);
        line2.add(new JLabel("请求方法:"));
        line2.add(method);
        line2.add(new JLabel("间隔(秒):"));
        line2.add(interval);
        line2.add(bypass);
        form.add(line2);
        JPanel line3 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        line3.add(new JLabel("参数:"));
        line3.add(plus);
        line3.add(minus);
        form.add(line3);
        form.add(params);
        JPanel line4 = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton start = new JButton("执行 Execute");
        JButton stop = new JButton("停止");
        stop.setEnabled(false);
        line4.add(start);
        line4.add(stop);
        form.add(line4);

        start.addActionListener(e -> {
            String url = urlField.getText().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                JOptionPane.showMessageDialog(this, "URL必须以http://或https://开头！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (bypass.isSelected()) {
                warnSslBypass();
            }
            List<String[]> pairs = collectParams(params);
            start.setEnabled(false);
            stop.setEnabled(true);
            String m = String.valueOf(method.getSelectedItem());
            boolean verify = !bypass.isSelected();
            if ("单次".equals(mode.getSelectedItem())) {
                startSingleMonitor(url, m, (Integer) total.getValue(), (Integer) interval.getValue(),
                        verify, pairs, start, stop);
            } else {
                startBatchMonitor(url, m, (Integer) total.getValue(), (Integer) batch.getValue(),
                        (Integer) interval.getValue(), verify, pairs, start, stop);
            }
        });
        stop.addActionListener(e -> {
            stopMonitor(true);
            start.setEnabled(true);
            stop.setEnabled(false);
        });
        attachOutput(panel, form);
    }

    private static void addParamRow(JPanel params) {
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(3, 3, 3, 3);
        c.gridx = 0;
        c.gridy = params.getComponentCount() / 2;
        JTextField key = new JTextField(12);
        JTextField value = new JTextField(12);
        params.add(key, c);
        c.gridx = 1;
        params.add(value, c);
        params.revalidate();
        params.repaint();
    }

    private static List<String[]> collectParams(JPanel params) {
        List<String[]> result = new ArrayList<>();
        for (int i = 0; i + 1 < params.getComponentCount(); i += 2) {
            Component a = params.getComponent(i);
            Component b = params.getComponent(i + 1);
            if (a instanceof JTextField key && b instanceof JTextField value) {
                if (!key.getText().isBlank() || !value.getText().isBlank()) {
                    result.add(new String[]{key.getText().trim(), value.getText().trim()});
                }
            }
        }
        return result;
    }

    private Map<String, String> toMap(List<String[]> pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String[] pair : pairs) {
            map.put(pair[0], pair[1]);
        }
        return map;
    }

    private void startSingleMonitor(String url, String method, int total, int seconds, boolean verify,
                                    List<String[]> pairs, JButton start, JButton stop) {
        clearOutput();
        appendOutput("开始URL监控...\nURL: " + url + "\n方法: " + method + "\n间隔: " + seconds
                + "秒\n次数: " + total + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        stopMonitor(false);
        monitoring = true;
        if (monitorService == null || monitorService.isShutdown()) {
            monitorService = Executors.newSingleThreadScheduledExecutor(daemonFactory("nt-monitor"));
        }
        AtomicInteger done = new AtomicInteger();
        AtomicInteger success = new AtomicInteger();
        Runnable task = () -> {
            if (!monitoring || done.get() >= total) {
                return;
            }
            int seq = done.incrementAndGet();
            appendOutput("[" + new java.util.Date() + "] 第" + seq + "/" + total + "次 | URL: " + url + "\n", Color.BLACK);
            try {
                Net.Result result = Net.request(method, url, null, null, toMap(pairs), charset, verify);
                if (result.ok()) {
                    success.incrementAndGet();
                }
                appendOutput("  状态: " + (result.ok() ? "正常" : "异常") + " | 状态码: " + result.status()
                        + " | 响应时间: " + result.elapsedMs() + "ms\n", result.ok() ? SUCCESS : DANGER);
            } catch (Exception ex) {
                appendOutput("  状态: 异常 | 错误: " + ex.getMessage() + "\n", DANGER);
            }
            if (done.get() >= total) {
                SwingUtilities.invokeLater(() -> finishMonitor("URL拨测", total, success.get(), start, stop));
            }
        };
        task.run();
        if (total > 1) {
            monitorTask = monitorService.scheduleAtFixedRate(task, seconds, seconds, TimeUnit.SECONDS);
        } else {
            SwingUtilities.invokeLater(() -> finishMonitor("URL拨测", total, success.get(), start, stop));
        }
    }

    private void startBatchMonitor(String url, String method, int total, int concurrency, int seconds,
                                   boolean verify, List<String[]> pairs, JButton start, JButton stop) {
        clearOutput();
        appendOutput("开始并发URL监控...\nURL: " + url + "\n方法: " + method + "\n总请求数: " + total
                + "\n并发数: " + concurrency + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        stopMonitor(false);
        monitoring = true;
        batchExecutor = Executors.newFixedThreadPool(concurrency, daemonFactory("nt-batch"));
        AtomicInteger done = new AtomicInteger();
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failure = new AtomicInteger();
        CountDownLatch latch = new CountDownLatch(total);
        int batches = (int) Math.ceil((double) total / concurrency);

        monitorThread = new Thread(() -> {
            for (int batch = 0; batch < batches && monitoring; batch++) {
                int count = Math.min(concurrency, total - batch * concurrency);
                for (int i = 0; i < count && monitoring; i++) {
                    batchExecutor.execute(() -> {
                        try {
                            if (!monitoring) {
                                return;
                            }
                            int seq = done.incrementAndGet();
                            appendOutput("[" + new java.util.Date() + "] 第" + seq + "/" + total + "次 | URL: " + url + "\n", Color.BLACK);
                            Net.Result result = Net.request(method, url, null, null, toMap(pairs), charset, verify);
                            if (result.ok()) {
                                success.incrementAndGet();
                            } else {
                                failure.incrementAndGet();
                            }
                            appendOutput("  状态: " + (result.ok() ? "正常" : "异常") + " | 状态码: " + result.status()
                                    + " | 响应时间: " + result.elapsedMs() + "ms\n", result.ok() ? SUCCESS : DANGER);
                        } catch (Exception ex) {
                            failure.incrementAndGet();
                            appendOutput("  状态: 异常 | 错误: " + ex.getMessage() + "\n", DANGER);
                        } finally {
                            latch.countDown();
                        }
                    });
                }
                appendOutput("批次 " + (batch + 1) + " 已提交\n", Color.BLUE);
                if (batch < batches - 1) {
                    try {
                        Thread.sleep(seconds * 1000L);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            try {
                latch.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            SwingUtilities.invokeLater(() -> {
                finishMonitor("并发URL拨测", total, success.get(), start, stop);
                appendOutput("成功: " + success.get() + " | 失败: " + failure.get() + "\n", Color.BLACK);
            });
        }, "nt-monitor-batch");
        monitorThread.setDaemon(true);
        monitorThread.start();
    }

    private void finishMonitor(String name, int total, int success, JButton start, JButton stop) {
        monitoring = false;
        appendOutput("\n" + "=".repeat(50) + "\n✓ " + name + "完成！总请求数: " + total
                + ", 成功: " + success + ", 失败: " + (total - success) + "\n", SUCCESS);
        stopMonitor(false);
        start.setEnabled(true);
        stop.setEnabled(false);
    }

    private void stopMonitor(boolean announce) {
        monitoring = false;
        if (monitorTask != null && !monitorTask.isCancelled()) {
            monitorTask.cancel(false);
        }
        monitorTask = null;
        if (monitorService != null && !monitorService.isShutdown()) {
            monitorService.shutdownNow();
        }
        monitorService = null;
        if (batchExecutor != null && !batchExecutor.isShutdown()) {
            batchExecutor.shutdownNow();
        }
        batchExecutor = null;
        if (monitorThread != null && monitorThread.isAlive()) {
            monitorThread.interrupt();
        }
        monitorThread = null;
        if (announce) {
            appendOutput("\n" + "=".repeat(50) + "\n✓ URL监控已停止\n", SUCCESS);
        }
    }

    // ---------------- IP 工具 ----------------

    private void ipCalculatorPanel() {
        JPanel panel = toolPanel("IP地址计算器", "计算子网掩码、网络地址、网关与可用IP");
        JTextField ipField = placeholder("输入IP地址或 IP/CIDR（如 192.168.1.100 或 135.202.43.252/24）");
        JTextField maskField = placeholder("输入掩码或CIDR（如 255.255.255.0 或 24；填 IP/CIDR 时可留空）");
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, "IP地址:", ipField, 0, 1.0);
        addRow(form, c, "子网掩码:", maskField, 1, 1.0);
        JButton button = runButton();
        c.gridx = 2;
        c.gridy = 0;
        c.gridheight = 2;
        c.insets = new Insets(5, 15, 5, 5);
        form.add(button, c);
        button.addActionListener(e -> {
            String ip = ipField.getText().trim();
            String mask = maskField.getText().trim();
            if (ip.isEmpty() || (mask.isEmpty() && !ip.contains("/"))) {
                JOptionPane.showMessageDialog(this, "请输入IP地址及子网掩码，或直接使用 IP/CIDR！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            runIpCalculator(ip, mask);
        });
        attachOutput(panel, form);
    }

    private void runIpCalculator(String ipInput, String maskInput) {
        String ip = ipInput == null ? "" : ipInput.trim();
        String maskText = maskInput == null ? "" : maskInput.trim();
        if (ip.contains("/")) {
            String[] parts = ip.split("/", 2);
            ip = parts[0].trim();
            if (maskText.isEmpty()) {
                maskText = parts[1].trim();
            }
        }
        final String finalIp = ip;
        final String finalMask = maskText;
        clearOutput();
        appendOutput("开始IP地址计算...\n输入IP: " + finalIp + "\n输入掩码: " + finalMask
                + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        executor.submit(() -> {
            try {
                if (!isValidIp(finalIp)) {
                    appendOutput("✗ IP地址格式错误！\n", DANGER);
                    return;
                }
                int prefix = parsePrefix(finalMask);
                if (prefix < 0) {
                    appendOutput("✗ 子网掩码或CIDR无效，前缀须为 0-32！\n", DANGER);
                    return;
                }
                IpNetwork net = analyzeIp(finalIp, prefix);
                appendOutput("计算结果:\n", SUCCESS);
                appendOutput("输入地址:      " + finalIp + "\n", Color.BLACK);
                appendOutput("地址类型:      " + net.type() + "\n", net.type().equals("主机地址") ? SUCCESS : WARNING);
                appendOutput("所属网段:      " + longToIp(net.network()) + "/" + prefix + "\n", PRIMARY);
                appendOutput("子网掩码:      " + longToIp(net.mask()) + " (CIDR: /" + prefix + ")\n", Color.BLACK);
                appendOutput("反掩码:        " + longToIp(~net.mask() & 0xFFFFFFFFL) + "\n", Color.BLACK);
                appendOutput("网络地址:      " + longToIp(net.network()) + "\n", Color.BLACK);
                appendOutput("广播地址:      " + longToIp(net.broadcast()) + "\n", Color.BLACK);
                appendOutput("网关(推荐):    " + longToIp(net.first()) + "\n", PRIMARY);
                appendOutput("可用IP范围:    " + longToIp(net.first()) + " ~ " + longToIp(net.last()) + "\n", Color.BLACK);
                appendOutput("可用IP数量:    " + net.usable() + "\n", Color.BLACK);
                appendOutput("主机号(偏移):  " + net.hostNumber() + "\n", Color.BLACK);
                if (net.type().equals("主机地址") || net.type().equals("点对点链路地址")) {
                    appendOutput("子网内位置:    第 " + net.hostNumber() + " / " + net.usable() + " 个可用地址\n", SUCCESS);
                } else {
                    appendOutput("子网内位置:    该地址不可作为普通主机地址\n", WARNING);
                }
                appendOutput("\n" + "=".repeat(50) + "\n✓ 计算完成\n", SUCCESS);
            } catch (Exception ex) {
                appendOutput("\n错误: " + ex.getMessage() + "\n", DANGER);
            }
        });
    }

    private void ipAllocationPanel() {
        JPanel panel = toolPanel("IP地址分配规划", "规划网段的IP地址分配");
        JTextField cidrField = placeholder("输入IP/CIDR（如 135.202.43.252/24）");
        JSpinner devices = new JSpinner(new SpinnerNumberModel(10, 1, 1000, 1));
        JCheckBox fromInput = new JCheckBox("从输入地址开始分配", false);
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL;
        addRow(form, c, "IP/CIDR:", cidrField, 0, 1.0);
        addRow(form, c, "设备数量:", devices, 1, 0.3);
        addRow(form, c, "分配起点:", fromInput, 2, 1.0);
        JButton button = runButton();
        c.gridx = 2;
        c.gridy = 0;
        c.gridheight = 3;
        c.insets = new Insets(5, 15, 5, 5);
        form.add(button, c);
        button.addActionListener(e -> {
            String cidr = cidrField.getText().trim();
            if (!cidr.contains("/")) {
                JOptionPane.showMessageDialog(this, "请输入 CIDR 格式（IP/位数）！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            runIpAllocation(cidr, (Integer) devices.getValue(), fromInput.isSelected());
        });
        attachOutput(panel, form);
    }

    private void runIpAllocation(String cidr, int devices, boolean fromInput) {
        clearOutput();
        appendOutput("开始IP地址分配规划...\n输入: " + cidr + "\n设备数量: " + devices
                + "\n分配起点: " + (fromInput ? "输入地址" : "网段首个可用地址")
                + "\n" + "=".repeat(50) + "\n\n", Color.BLACK);
        executor.submit(() -> {
            try {
                String[] parts = cidr.split("/", 2);
                if (parts.length != 2) {
                    appendOutput("✗ 请输入 IP/前缀 格式！\n", DANGER);
                    return;
                }
                String ip = parts[0].trim();
                int prefix = parsePrefix(parts[1]);
                if (!isValidIp(ip) || prefix < 0) {
                    appendOutput("✗ IP地址或CIDR前缀格式错误！\n", DANGER);
                    return;
                }
                IpNetwork net = analyzeIp(ip, prefix);
                appendOutput("地址分析:\n", SUCCESS);
                appendOutput("输入地址:      " + ip + "\n", Color.BLACK);
                appendOutput("地址类型:      " + net.type() + "\n", net.type().equals("主机地址") ? SUCCESS : WARNING);
                appendOutput("所属网段:      " + longToIp(net.network()) + "/" + prefix + "\n", PRIMARY);
                appendOutput("子网掩码:      " + longToIp(net.mask()) + "\n", Color.BLACK);
                appendOutput("广播地址:      " + longToIp(net.broadcast()) + "\n", Color.BLACK);
                appendOutput("可用IP范围:    " + longToIp(net.first()) + " ~ " + longToIp(net.last()) + "\n", Color.BLACK);
                appendOutput("可用IP数量:    " + net.usable() + "\n", Color.BLACK);
                appendOutput("主机号(偏移):  " + net.hostNumber() + "\n", Color.BLACK);
                if (net.type().equals("主机地址") || net.type().equals("点对点链路地址")) {
                    appendOutput("子网内位置:    第 " + net.hostNumber() + " / " + net.usable() + " 个可用地址\n", SUCCESS);
                } else {
                    appendOutput("子网内位置:    该地址不可作为普通主机地址\n", WARNING);
                }
                appendOutput("\n", Color.BLACK);

                boolean startAtInput = fromInput
                        && (net.type().equals("主机地址") || net.type().equals("点对点链路地址"));
                if (fromInput && !startAtInput) {
                    appendOutput("⚠ 输入地址不可作为起点，已从网段首个可用地址开始。\n", WARNING);
                }
                long start = startAtInput ? net.address() : net.first();
                long remaining = Math.max(0, net.last() - start + 1);
                if (devices > remaining) {
                    appendOutput("✗ 设备数量(" + devices + ")超过从起点开始的可用IP数量(" + remaining + ")！\n", DANGER);
                    return;
                }
                appendOutput("IP分配表:\n", SUCCESS);
                appendOutput(String.format("%-6s %-20s %-20s\n", "序号", "IP地址", "用途建议"), Color.BLACK);
                appendOutput("-".repeat(50) + "\n", Color.BLACK);
                for (int i = 0; i < devices; i++) {
                    long assigned = start + i;
                    String usage;
                    if (startAtInput && i == 0) {
                        usage = "输入地址/起点";
                    } else if (assigned == net.first()) {
                        usage = "网关/Gateway";
                    } else if (assigned == net.first() + 1) {
                        usage = "DNS服务1";
                    } else if (assigned == net.first() + 2) {
                        usage = "DNS服务2";
                    } else {
                        usage = "终端设备" + (assigned - net.first() - 2);
                    }
                    appendOutput(String.format(Locale.ROOT, "%-6d %-20s %-20s\n", i + 1, longToIp(assigned), usage), Color.BLACK);
                }
                appendOutput("\n" + "=".repeat(50) + "\n✓ IP分配规划完成\n", SUCCESS);
            } catch (Exception ex) {
                appendOutput("\n错误: " + ex.getMessage() + "\n", DANGER);
            }
        });
    }

    /** IP 子网计算结果：同时保留原始地址与所在网段，避免只给出“大网段”。 */
    private record IpNetwork(long address, long mask, int prefix, long network, long broadcast,
                             long first, long last, long usable, long hostNumber, String type) {
    }

    private static int parsePrefix(String maskText) {
        String value = maskText == null ? "" : maskText.trim();
        if (value.isEmpty()) {
            return -1;
        }
        try {
            if (value.contains(".")) {
                return isValidIp(value) ? maskToCidr(value) : -1;
            }
            int prefix = Integer.parseInt(value);
            return prefix >= 0 && prefix <= 32 ? prefix : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static IpNetwork analyzeIp(String ip, int prefix) {
        long address = ipToLong(ip);
        long mask = prefix == 0 ? 0 : (0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL;
        long network = address & mask;
        long broadcast = network | (~mask & 0xFFFFFFFFL);
        long first = prefix >= 31 ? network : network + 1;
        long last = prefix >= 32 ? network : broadcast;
        long usable = prefix >= 32 ? 1 : last - first + 1;
        long hostNumber = address - network;
        String type;
        if (prefix >= 32) {
            type = "单主机网段";
        } else if (prefix == 31) {
            type = "点对点链路地址";
        } else if (address == network) {
            type = "网络地址";
        } else if (address == broadcast) {
            type = "广播地址";
        } else {
            type = "主机地址";
        }
        return new IpNetwork(address, mask, prefix, network, broadcast,
                first, last, usable, hostNumber, type);
    }

    private static boolean isValidIp(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            try {
                int n = Integer.parseInt(part);
                if (n < 0 || n > 255) {
                    return false;
                }
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return true;
    }

    private static int maskToCidr(String mask) {
        long value = ipToLong(mask);
        int bits = Long.bitCount(value);
        long expected = bits == 0 ? 0 : (0xFFFFFFFFL << (32 - bits)) & 0xFFFFFFFFL;
        return expected == value ? bits : -1;
    }

    private static long ipToLong(String ip) {
        String[] parts = ip.split("\\.");
        long result = 0;
        for (String part : parts) {
            result = (result << 8) | (Integer.parseInt(part) & 0xFFL);
        }
        return result & 0xFFFFFFFFL;
    }

    private static String longToIp(long value) {
        return ((value >>> 24) & 0xFF) + "." + ((value >>> 16) & 0xFF) + "."
                + ((value >>> 8) & 0xFF) + "." + (value & 0xFF);
    }

    // ---------------- API 测试器 ----------------

    /** API 接口测试器：全 HTTP 方法 + 多接口类型 + 参数分类 + 样例库 + 报文预览。 */
    private final class ApiTester extends JFrame {
        private static final long serialVersionUID = 1L;
        private static final String[] METHODS = {
                "GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE"
        };
        private static final String[] BODY_TYPES = {"NONE", "JSON", "FORM", "MULTIPART", "TEXT", "XML"};

        private final JTextField urlField = placeholder("http://");
        private final JComboBox<String> methodBox = new JComboBox<>(METHODS);
        private final JComboBox<String> bodyTypeBox = new JComboBox<>(BODY_TYPES);
        private final JTextArea headersArea = new HintTextArea("Content-Type: application/json; charset=UTF-8");
        private final JTextArea bodyArea = new HintTextArea("{}");
        private final JTextArea responseArea = new JTextArea();
        private final JTextArea requestPreviewArea = new JTextArea();
        private final JCheckBox sslBypass = new JCheckBox("跳过SSL证书验证", false);
        private final JCheckBox saveSecrets = new JCheckBox("保存凭据到配置（不推荐）", false);
        private final JSpinner timeoutSpinner = new JSpinner(new SpinnerNumberModel(10, 1, 300, 1));
        private final JComboBox<String> sampleBox = new JComboBox<>(ApiSamples.names());
        private final DefaultListModel<String> historyModel = new DefaultListModel<>();
        private final JList<String> historyList = new JList<>(historyModel);
        private final JButton sendButton = new JButton("Send Request");

        private final JPanel queryPanel = new JPanel();
        private final JPanel pathPanel = new JPanel();
        private final JPanel cookiePanel = new JPanel();
        private final JPanel paramsPanel = new JPanel();

        ApiTester() {
            setTitle("API接口测试工具 v" + Version.NUMBER);
            setSize(1180, 820);
            setLocationRelativeTo(null);
            setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            buildUi();
        }

        private void buildUi() {
            JPanel root = new JPanel(new BorderLayout(10, 10));
            root.setBorder(new EmptyBorder(10, 10, 10, 10));
            root.add(requestBar(), BorderLayout.NORTH);

            JSplitPane main = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
            JSplitPane upper = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
            upper.setDividerLocation(0.42);
            upper.setLeftComponent(inputSide());
            upper.setRightComponent(payloadSide());
            main.setTopComponent(upper);
            main.setBottomComponent(responsePane());
            main.setDividerLocation(470);
            root.add(main, BorderLayout.CENTER);
            setContentPane(root);
        }

        private JPanel requestBar() {
            JPanel panel = new JPanel(new GridBagLayout());
            panel.setBorder(new TitledBorder("Request Configuration"));
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(5, 5, 5, 5);
            c.anchor = GridBagConstraints.WEST;
            c.gridx = 0;
            c.gridy = 0;
            panel.add(new JLabel("URL:"), c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            urlField.setFont(Fonts.ui(Font.PLAIN, 12));
            panel.add(urlField, c);
            c.gridx = 2;
            c.weightx = 0;
            c.fill = GridBagConstraints.NONE;
            panel.add(new JLabel("Method:"), c);
            c.gridx = 3;
            methodBox.setSelectedItem("POST");
            panel.add(methodBox, c);
            c.gridx = 4;
            panel.add(new JLabel("Body:"), c);
            c.gridx = 5;
            bodyTypeBox.setSelectedItem("JSON");
            bodyTypeBox.addActionListener(e -> onBodyTypeChanged());
            panel.add(bodyTypeBox, c);

            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
            sendButton.addActionListener(e -> send());
            buttons.add(sendButton);
            JButton clear = new JButton("Clear All");
            clear.addActionListener(e -> resetFields());
            buttons.add(clear);
            JButton loadFile = new JButton("Load File");
            loadFile.addActionListener(e -> loadFromFile());
            buttons.add(loadFile);
            JButton save = new JButton("Save");
            save.addActionListener(e -> saveConfig());
            buttons.add(save);
            JButton help = new JButton("接口样例说明");
            help.addActionListener(e -> showHelp());
            buttons.add(help);
            buttons.add(new JLabel("超时(秒):"));
            buttons.add(timeoutSpinner);
            buttons.add(sslBypass);

            c.gridx = 0;
            c.gridy = 1;
            c.gridwidth = 6;
            c.fill = GridBagConstraints.HORIZONTAL;
            panel.add(buttons, c);

            // 样例快速加载
            JPanel sampleBar = new JPanel(new FlowLayout(FlowLayout.LEFT));
            sampleBar.add(new JLabel("快速样例:"));
            sampleBox.setPrototypeDisplayValue("XXXXXXXXXXXXXXXXXXXXXXXXXXXX");
            sampleBar.add(sampleBox);
            JButton applySample = new JButton("加载样例");
            applySample.addActionListener(e -> applySample((String) sampleBox.getSelectedItem()));
            sampleBar.add(applySample);
            c.gridy = 2;
            panel.add(sampleBar, c);
            return panel;
        }

        private JPanel inputSide() {
            JSplitPane side = new JSplitPane(JSplitPane.VERTICAL_SPLIT);

            JTabbedPane inputTabs = new JTabbedPane();
            JPanel headerPanel = new JPanel(new BorderLayout());
            headersArea.setLineWrap(true);
            headersArea.setFont(Fonts.mono(Font.PLAIN, 12));
            headerPanel.add(new JScrollPane(headersArea));
            inputTabs.addTab("Headers", headerPanel);

            inputTabs.addTab("Query 参数", paramTab(queryPanel, "URL 查询参数（?a=1&b=2）"));
            inputTabs.addTab("Path 参数", paramTab(pathPanel, "路径参数（URL 中的 {id} 占位符）"));
            inputTabs.addTab("Cookie", paramTab(cookiePanel, "Cookie 键值对"));

            JPanel historyPanel = new JPanel(new BorderLayout());
            historyPanel.setBorder(new TitledBorder("Call History"));
            historyModel.addElement("点击 Refresh 加载本地配置");
            historyPanel.add(new JScrollPane(historyList), BorderLayout.CENTER);

            // 右键菜单：打开 / 重命名 / 复制副本 / 删除
            JPopupMenu historyMenu = new JPopupMenu();
            JMenuItem openItem = new JMenuItem("打开 (Load)");
            openItem.addActionListener(e -> loadSelectedConfig());
            JMenuItem renameItem = new JMenuItem("重命名 (Rename)");
            renameItem.addActionListener(e -> renameConfig());
            JMenuItem copyItem = new JMenuItem("复制副本 (Duplicate)");
            copyItem.addActionListener(e -> duplicateConfig());
            JMenuItem removeItem = new JMenuItem("删除 (Delete)");
            removeItem.addActionListener(e -> deleteSelectedConfig());
            historyMenu.add(openItem);
            historyMenu.add(renameItem);
            historyMenu.add(copyItem);
            historyMenu.addSeparator();
            historyMenu.add(removeItem);
            historyList.setComponentPopupMenu(historyMenu);
            historyList.addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    if (e.isPopupTrigger()) {
                        selectRow(e);
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.isPopupTrigger()) {
                        selectRow(e);
                    }
                }

                private void selectRow(MouseEvent e) {
                    int index = historyList.locationToIndex(e.getPoint());
                    if (index >= 0 && !historyList.isSelectedIndex(index)) {
                        historyList.setSelectedIndex(index);
                    }
                }
            });

            JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
            JButton refresh = new JButton("Refresh");
            refresh.addActionListener(e -> refreshHistory());
            bar.add(refresh);
            JButton load = new JButton("Load");
            load.addActionListener(e -> loadSelectedConfig());
            bar.add(load);
            JButton rename = new JButton("Rename");
            rename.addActionListener(e -> renameConfig());
            bar.add(rename);
            JButton copy = new JButton("Duplicate");
            copy.addActionListener(e -> duplicateConfig());
            bar.add(copy);
            JButton delete = new JButton("Delete");
            delete.addActionListener(e -> deleteSelectedConfig());
            bar.add(delete);
            historyPanel.add(bar, BorderLayout.SOUTH);

            side.setTopComponent(inputTabs);
            side.setBottomComponent(historyPanel);
            side.setDividerLocation(0.55);
            JPanel wrapper = new JPanel(new BorderLayout());
            wrapper.add(side);
            return wrapper;
        }

        private JPanel paramTab(JPanel target, String description) {
            target.setLayout(new BoxLayout(target, BoxLayout.Y_AXIS));
            JPanel tab = new JPanel(new BorderLayout());
            JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
            bar.add(new JLabel(description));
            JButton add = new JButton("+ 添加");
            add.addActionListener(e -> addKvRow(target, "", ""));
            bar.add(add);
            tab.add(bar, BorderLayout.NORTH);
            tab.add(new JScrollPane(target), BorderLayout.CENTER);
            addKvRow(target, "", "");
            return tab;
        }

        private JComponent payloadSide() {
            JTabbedPane tabs = new JTabbedPane();
            JPanel bodyPanel = new JPanel(new BorderLayout());
            bodyPanel.setBorder(new TitledBorder("Request Body"));
            bodyArea.setFont(Fonts.mono(Font.PLAIN, 12));
            bodyPanel.add(new JScrollPane(bodyArea));
            tabs.addTab("Body", bodyPanel);

            JPanel previewPanel = new JPanel(new BorderLayout());
            previewPanel.setBorder(new TitledBorder("实际请求报文（预览）"));
            requestPreviewArea.setEditable(false);
            requestPreviewArea.setFont(Fonts.mono(Font.PLAIN, 12));
            previewPanel.add(logPanel(requestPreviewArea, "清空预览"));
            tabs.addTab("请求报文", previewPanel);

            paramsPanel.setLayout(new BoxLayout(paramsPanel, BoxLayout.Y_AXIS));
            JPanel paramTab = new JPanel(new BorderLayout());
            paramTab.setBorder(new TitledBorder("Body 表单字段（FORM / MULTIPART 时使用）"));
            JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT));
            JButton add = new JButton("Add Field");
            add.addActionListener(e -> addKvRow(paramsPanel, "", ""));
            bar.add(add);
            bar.add(saveSecrets);
            paramTab.add(bar, BorderLayout.NORTH);
            paramTab.add(new JScrollPane(paramsPanel), BorderLayout.CENTER);
            tabs.addTab("表单字段", paramTab);
            return tabs;
        }

        private JPanel responsePane() {
            JPanel panel = new JPanel(new BorderLayout());
            panel.setBorder(new TitledBorder("Response（状态行 / 响应头 / 响应体）"));
            responseArea.setEditable(false);
            responseArea.setFont(Fonts.mono(Font.PLAIN, 12));
            panel.add(logPanel(responseArea, "清空响应"));
            return panel;
        }

        private void addKvRow(JPanel target, String key, String value) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
            JTextField keyField = new JTextField(14);
            JTextField valueField = new JTextField(20);
            keyField.setText(key == null ? "" : key);
            valueField.setText(value == null ? "" : value);
            row.add(new JLabel("Key:"));
            row.add(keyField);
            row.add(new JLabel("Value:"));
            row.add(valueField);
            JButton remove = new JButton("Remove");
            remove.addActionListener(e -> {
                target.remove(row);
                target.revalidate();
                target.repaint();
            });
            row.add(remove);
            target.add(row);
            target.revalidate();
            target.repaint();
        }

        private Map<String, String> parseKv(JPanel target) {
            Map<String, String> result = new LinkedHashMap<>();
            for (Component component : target.getComponents()) {
                if (!(component instanceof JPanel row)) {
                    continue;
                }
                List<JTextField> fields = new ArrayList<>();
                for (Component child : row.getComponents()) {
                    if (child instanceof JTextField field) {
                        fields.add(field);
                    }
                }
                if (fields.size() == 2 && !fields.get(0).getText().isBlank()) {
                    result.put(fields.get(0).getText().trim(), fields.get(1).getText().trim());
                }
            }
            return result;
        }

        private void onBodyTypeChanged() {
            String type = String.valueOf(bodyTypeBox.getSelectedItem());
            if ("NONE".equals(type) || "FORM".equals(type) || "MULTIPART".equals(type)) {
                // 保持原有 Body 文本，用户可自行切换
            }
        }

        private void resetFields() {
            urlField.setText("http://");
            methodBox.setSelectedItem("POST");
            bodyTypeBox.setSelectedItem("JSON");
            headersArea.setText("Content-Type: application/json; charset=UTF-8");
            bodyArea.setText("{}");
            for (JPanel panel : List.of(queryPanel, pathPanel, cookiePanel, paramsPanel)) {
                panel.removeAll();
                addKvRow(panel, "", "");
            }
            responseArea.setText("");
            requestPreviewArea.setText("");
            sslBypass.setSelected(false);
        }

        private Map<String, String> parseHeaders() {
            Map<String, String> headers = new LinkedHashMap<>();
            for (String line : headersArea.getText().split("\\R")) {
                int index = line.indexOf(':');
                if (index > 0) {
                    headers.put(line.substring(0, index).trim(), line.substring(index + 1).trim());
                }
            }
            return headers;
        }

        private void send() {
            String url = urlField.getText().trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                JOptionPane.showMessageDialog(this, "请输入以 http:// 或 https:// 开头的 URL！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (sslBypass.isSelected()) {
                warnSslBypass();
            }
            sendButton.setEnabled(false);
            responseArea.setText("Requesting...\n");

            Net.RequestSpec spec = new Net.RequestSpec(
                    String.valueOf(methodBox.getSelectedItem()),
                    url,
                    parseHeaders(),
                    parseKv(pathPanel),
                    parseKv(queryPanel),
                    parseKv(cookiePanel),
                    Net.BodyType.of(String.valueOf(bodyTypeBox.getSelectedItem())),
                    bodyArea.getText(),
                    parseKv(paramsPanel),
                    charset,
                    !sslBypass.isSelected(),
                    ((Number) timeoutSpinner.getValue()).intValue() * 1000
            );

            new SwingWorker<Net.Result, Void>() {
                @Override
                protected Net.Result doInBackground() throws Exception {
                    return Net.requestEx(spec);
                }

                @Override
                protected void done() {
                    sendButton.setEnabled(true);
                    try {
                        Net.Result result = get();
                        requestPreviewArea.setText(result.requestText());
                        StringBuilder sb = new StringBuilder();
                        sb.append("Status: ").append(result.status()).append(' ').append(result.message()).append('\n');
                        sb.append("Time: ").append(result.elapsedMs()).append(" ms\n\n");
                        sb.append("Response Headers:\n");
                        result.headers().forEach((k, v) -> sb.append("  ").append(k).append(": ").append(v).append('\n'));
                        sb.append("\nResponse Body:\n");
                        sb.append(prettyPrint(result.body()));
                        responseArea.setText(sb.toString());
                    } catch (Exception ex) {
                        String message = ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage();
                        responseArea.setText("Error: " + message);
                    }
                }
            }.execute();
        }

        private String prettyPrint(String body) {
            if (body == null || body.isBlank()) {
                return "";
            }
            String text = body.trim();
            if (!text.startsWith("{") && !text.startsWith("[")) {
                return text;
            }
            StringBuilder out = new StringBuilder();
            int indent = 0;
            boolean inString = false;
            boolean escaped = false;
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (escaped) {
                    out.append(ch);
                    escaped = false;
                    continue;
                }
                if (ch == '\\' && inString) {
                    out.append(ch);
                    escaped = true;
                    continue;
                }
                if (ch == '"') {
                    inString = !inString;
                    out.append(ch);
                    continue;
                }
                if (inString) {
                    out.append(ch);
                    continue;
                }
                switch (ch) {
                    case '{', '[' -> {
                        out.append(ch);
                        if (i + 1 < text.length() && text.charAt(i + 1) != '}' && text.charAt(i + 1) != ']') {
                            out.append('\n').append("  ".repeat(++indent));
                        }
                    }
                    case '}', ']' -> {
                        if (i > 0 && text.charAt(i - 1) != '{' && text.charAt(i - 1) != '[') {
                            indent = Math.max(0, indent - 1);
                            out.append('\n').append("  ".repeat(indent));
                        }
                        out.append(ch);
                    }
                    case ',' -> out.append(',').append('\n').append("  ".repeat(indent));
                    case ':' -> out.append(": ");
                    case ' ', '\t', '\r', '\n' -> {
                    }
                    default -> out.append(ch);
                }
            }
            return out.toString();
        }

        // ---------------- 样例与帮助 ----------------

        private void applySample(String name) {
            ApiSamples.Sample sample = ApiSamples.get(name);
            if (sample == null) {
                return;
            }
            resetFields();
            urlField.setText(sample.url());
            methodBox.setSelectedItem(sample.method());
            bodyTypeBox.setSelectedItem(sample.bodyType());
            headersArea.setText(sample.headers());
            bodyArea.setText(sample.body());
            fillKv(queryPanel, sample.query());
            fillKv(pathPanel, sample.path());
            fillKv(cookiePanel, sample.cookie());
            fillKv(paramsPanel, sample.form());
            JOptionPane.showMessageDialog(this, sample.description(),
                    "样例：" + sample.name(), JOptionPane.INFORMATION_MESSAGE);
        }

        private void fillKv(JPanel target, Map<String, String> values) {
            target.removeAll();
            if (values.isEmpty()) {
                addKvRow(target, "", "");
                return;
            }
            values.forEach((k, v) -> addKvRow(target, k, v));
            target.revalidate();
            target.repaint();
        }

        private void showHelp() {
            JTextArea area = new JTextArea(ApiSamples.fullHelp());
            area.setEditable(false);
            area.setLineWrap(false);
            area.setFont(Fonts.mono(Font.PLAIN, 12));
            JScrollPane pane = new JScrollPane(area);
            pane.setPreferredSize(new Dimension(1000, 640));
            JOptionPane.showMessageDialog(this, pane, "接口类型配置说明与报文样例",
                    JOptionPane.INFORMATION_MESSAGE);
        }

        // ---------------- 配置管理 ----------------

        private void refreshHistory() {
            historyModel.clear();
            try {
                java.nio.file.Files.createDirectories(AppPaths.configDir());
                List<String> names = new ArrayList<>();
                try (var stream = java.nio.file.Files.list(AppPaths.configDir())) {
                    stream.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".cfg"))
                            .forEach(p -> names.add(p.getFileName().toString()));
                }
                names.sort(String.CASE_INSENSITIVE_ORDER);
                if (names.isEmpty()) {
                    historyModel.addElement("暂无本地配置");
                } else {
                    names.forEach(name -> historyModel.addElement(name.substring(0, name.length() - 4)));
                }
            } catch (Exception ex) {
                historyModel.addElement("读取失败: " + ex.getMessage());
            }
        }

        private void loadConfig(String displayName) {
            java.nio.file.Path file = AppPaths.configFile(displayName);
            if (file == null) {
                return;
            }
            try {
                applyConfig(AppPaths.readLines(file));
                JOptionPane.showMessageDialog(this, "配置已加载: " + file.getFileName());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "加载失败: " + ex.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            }
        }

        private void loadFromFile() {
            JFileChooser chooser = new JFileChooser(AppPaths.configDir().toFile());
            chooser.setFileFilter(new FileNameExtensionFilter("配置文件", "cfg"));
            if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            try {
                applyConfig(AppPaths.readLines(chooser.getSelectedFile().toPath()));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "加载失败: " + ex.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            }
        }

        private void applyConfig(List<String> lines) {
            StringBuilder headers = new StringBuilder();
            StringBuilder body = new StringBuilder();
            StringBuilder paramKeys = new StringBuilder();
            StringBuilder paramValues = new StringBuilder();
            boolean inParams = false;
            for (String line : lines) {
                if (line.startsWith("URL=")) {
                    urlField.setText(line.substring(4));
                } else if (line.startsWith("METHOD=")) {
                    methodBox.setSelectedItem(line.substring(7));
                } else if (line.startsWith("BODY_TYPE=")) {
                    bodyTypeBox.setSelectedItem(line.substring(10));
                } else if (line.startsWith("TIMEOUT=")) {
                    try {
                        timeoutSpinner.setValue(Integer.parseInt(line.substring(8)));
                    } catch (NumberFormatException ignored) {
                        // 忽略非法超时值
                    }
                } else if (line.startsWith("HEADERS=")) {
                    headers.append(line.substring(8)).append('\n');
                } else if (line.startsWith("HEADER_LINE:")) {
                    headers.append(line.substring(12)).append('\n');
                } else if (line.startsWith("JSONDATA=")) {
                    body.append(line.substring(9)).append('\n');
                } else if (line.startsWith("JSON_LINE:")) {
                    body.append(line.substring(10)).append('\n');
                } else if (line.startsWith("SSL_BYPASS=")) {
                    boolean bypass = Boolean.parseBoolean(line.substring(11));
                    if (bypass) {
                        warnSslBypass();
                    }
                    sslBypass.setSelected(bypass);
                } else if (line.equals("PARAMS_BEGIN")) {
                    inParams = true;
                } else if (line.equals("PARAMS_END")) {
                    inParams = false;
                } else if (inParams && line.startsWith("PARAM_KEY=")) {
                    paramKeys.append(line.substring(10)).append('\n');
                } else if (inParams && line.startsWith("PARAM_VALUE=")) {
                    paramValues.append(line.substring(12)).append('\n');
                }
            }
            headersArea.setText(trimNewline(headers.toString()));
            bodyArea.setText(trimNewline(body.toString()));
            paramsPanel.removeAll();
            String[] keys = paramKeys.toString().split("\\R");
            String[] values = paramValues.toString().split("\\R");
            for (int i = 0; i < keys.length && !keys[i].isEmpty(); i++) {
                addKvRow(paramsPanel, keys[i], i < values.length ? values[i] : "");
            }
            paramsPanel.revalidate();
            paramsPanel.repaint();
        }

        private static String trimNewline(String text) {
            return text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
        }

        private void saveConfig() {
            String name = JOptionPane.showInputDialog(this, "输入配置名称:", "保存配置", JOptionPane.QUESTION_MESSAGE);
            if (name == null) {
                return;
            }
            String safeName = AppPaths.safeConfigName(name);
            if (safeName.isEmpty()) {
                JOptionPane.showMessageDialog(this, "配置名称不合法！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            java.nio.file.Path file = AppPaths.configDir().resolve(safeName);
            List<String> lines = new ArrayList<>();
            lines.add("URL=" + urlField.getText().trim());
            lines.add("METHOD=" + methodBox.getSelectedItem());
            lines.add("BODY_TYPE=" + bodyTypeBox.getSelectedItem());
            lines.add("TIMEOUT=" + timeoutSpinner.getValue());
            boolean redact = !saveSecrets.isSelected();
            String[] headerLines = headersArea.getText().split("\\R");
            lines.add("HEADERS=" + maskHeader(headerLines[0], redact));
            for (int i = 1; i < headerLines.length; i++) {
                lines.add("HEADER_LINE:" + maskHeader(headerLines[i], redact));
            }
            String body = bodyArea.getText().trim();
            String maskedBody = redact ? SECRET_JSON.matcher(body).replaceAll("\"$1\":\"<redacted>\"") : body;
            String[] bodyLines = maskedBody.split("\\R");
            lines.add("JSONDATA=" + bodyLines[0]);
            for (int i = 1; i < bodyLines.length; i++) {
                lines.add("JSON_LINE:" + bodyLines[i]);
            }
            lines.add("SSL_BYPASS=" + sslBypass.isSelected());
            lines.add("PARAMS_BEGIN");
            for (Map.Entry<String, String> entry : parseKv(paramsPanel).entrySet()) {
                String value = redact && AppPaths.isSensitiveKey(entry.getKey()) ? "<redacted>" : entry.getValue();
                lines.add("PARAM_KEY=" + entry.getKey());
                lines.add("PARAM_VALUE=" + value);
            }
            lines.add("PARAMS_END");
            try {
                AppPaths.writeLines(file, lines);
                JOptionPane.showMessageDialog(this, "配置已保存:\n" + file);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "保存失败: " + ex.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
            }
        }

        private String maskHeader(String line, boolean redact) {
            if (!redact) {
                return line;
            }
            int index = line.indexOf(':');
            if (index <= 0) {
                return line;
            }
            String key = line.substring(0, index).trim();
            return AppPaths.isSensitiveKey(key)
                    ? key + ": <redacted>"
                    : key + ":" + line.substring(index + 1);
        }

        private static boolean isRealConfig(String name) {
            return name != null && !name.startsWith("点击") && !name.startsWith("暂无")
                    && !name.startsWith("读取失败");
        }

        private String requireSelectedConfig() {
            String selected = historyList.getSelectedValue();
            if (!isRealConfig(selected)) {
                JOptionPane.showMessageDialog(this, "请先选择一个有效的配置！", "提示",
                        JOptionPane.INFORMATION_MESSAGE);
                return null;
            }
            return selected;
        }

        private void loadSelectedConfig() {
            String selected = requireSelectedConfig();
            if (selected != null) {
                loadConfig(selected);
            }
        }

        /** 重命名：底层 .cfg 文件改名，配置内容原样保留。 */
        private void renameConfig() {
            String selected = requireSelectedConfig();
            if (selected == null) {
                return;
            }
            java.nio.file.Path source = AppPaths.configFile(selected);
            if (source == null || !java.nio.file.Files.exists(source)) {
                JOptionPane.showMessageDialog(this, "配置文件不存在！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            String input = (String) JOptionPane.showInputDialog(this, "输入新名称:", "重命名配置",
                    JOptionPane.QUESTION_MESSAGE, null, null, selected);
            if (input == null) {
                return;
            }
            String safeName = AppPaths.safeConfigName(input);
            if (safeName.isEmpty()) {
                JOptionPane.showMessageDialog(this, "配置名称不合法！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            java.nio.file.Path target = AppPaths.configDir().resolve(safeName);
            if (target.equals(source)) {
                return;
            }
            if (java.nio.file.Files.exists(target)) {
                int answer = JOptionPane.showConfirmDialog(this, safeName + " 已存在，是否覆盖？",
                        "确认覆盖", JOptionPane.YES_NO_OPTION);
                if (answer != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            try {
                java.nio.file.Files.move(source, target,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                refreshHistory();
                historyList.setSelectedValue(safeName.substring(0, safeName.length() - 4), true);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "重命名失败: " + ex.getMessage(), "错误",
                        JOptionPane.ERROR_MESSAGE);
            }
        }

        /** 复制副本：默认名为「原名_copy」，原配置不变。 */
        private void duplicateConfig() {
            String selected = requireSelectedConfig();
            if (selected == null) {
                return;
            }
            java.nio.file.Path source = AppPaths.configFile(selected);
            if (source == null || !java.nio.file.Files.exists(source)) {
                JOptionPane.showMessageDialog(this, "配置文件不存在！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            String input = (String) JOptionPane.showInputDialog(this, "输入副本名称:", "复制配置",
                    JOptionPane.QUESTION_MESSAGE, null, null, selected + "_copy");
            if (input == null) {
                return;
            }
            String safeName = AppPaths.safeConfigName(input);
            if (safeName.isEmpty()) {
                JOptionPane.showMessageDialog(this, "配置名称不合法！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            java.nio.file.Path target = AppPaths.configDir().resolve(safeName);
            if (target.equals(source)) {
                JOptionPane.showMessageDialog(this, "副本名称不能与原配置相同！", "错误",
                        JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (java.nio.file.Files.exists(target)) {
                int answer = JOptionPane.showConfirmDialog(this, safeName + " 已存在，是否覆盖？",
                        "确认覆盖", JOptionPane.YES_NO_OPTION);
                if (answer != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            try {
                java.nio.file.Files.copy(source, target,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                refreshHistory();
                historyList.setSelectedValue(safeName.substring(0, safeName.length() - 4), true);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "复制失败: " + ex.getMessage(), "错误",
                        JOptionPane.ERROR_MESSAGE);
            }
        }

        private void deleteSelectedConfig() {
            String selected = requireSelectedConfig();
            if (selected != null) {
                deleteConfig(selected);
            }
        }

        private void deleteConfig(String selected) {
            java.nio.file.Path file = AppPaths.configFile(selected);
            if (file == null || !java.nio.file.Files.exists(file)) {
                JOptionPane.showMessageDialog(this, "配置文件不存在！", "错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            int answer = JOptionPane.showConfirmDialog(this, "确定删除 " + file.getFileName() + " ?", "确认删除",
                    JOptionPane.YES_NO_OPTION);
            if (answer == JOptionPane.YES_OPTION) {
                try {
                    java.nio.file.Files.delete(file);
                    refreshHistory();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(this, "删除失败: " + ex.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
                }
            }
        }
    }
}
