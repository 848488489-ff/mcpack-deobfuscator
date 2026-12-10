package com.github._848488489_ff.mcpack_deobfuscator;

import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JList;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * mcpack-deobfuscator - GUI and command-line front end.
 *
 * Deobfuscates Minecraft resource packs (Bedrock .mcpack and Java Edition
 * .zip) protected or obfuscated by PackSquash and similar obfuscators; it
 * also provides a full integrity check and a tunable obfuscate mode.
 *
 * The GUI has two areas: Deobfuscate and Obfuscate (Encrypt). The Obfuscate area offers
 * a set of tunable parameters (name rewrite mode, percentage, forged EOCD,
 * CRC perturbation, RNG seed) on top of named presets.
 *
 * Without arguments the Swing GUI is shown. Command-line modes:
 *   java -jar mcpack-deobfuscator.jar --deobfuscate <in.zip|mcpack> <out.zip|mcpack>
 *   java -jar mcpack-deobfuscator.jar --detect <in.zip|mcpack>
 *   java -jar mcpack-deobfuscator.jar --obfuscate <in.zip|mcpack> <out.zip|mcpack> <preset>
 *       [--name <none|upper|digit|random>] [--percent <0-100>]
 *       [--eocd] [--crc] [--seed <n>]
 *
 * All user-visible strings are localized (EN / ZH, AUTO follows the system
 * locale); source comments stay in English.
 */
public class McpackDeobfuscator extends JFrame {

    private static final long serialVersionUID = 1L;

    /** Tool version, read from the bundled version.json resource. */
    public static final String VERSION = loadMeta("version", "0.0.0");

    /** Project repository URL (shown in the About dialog and CLI). */
    public static final String GITHUB_URL = loadMeta("repo", "https://github.com/848488489-ff/mcpack-deobfuscator");


    /**
     * Read a string value from the bundled {@code /version.json} resource.
     * This keeps the version and repository URL in one place: edit version.json
     * and rebuild. The fallback is used only if the resource is missing or
     * malformed.
     */
    private static String loadMeta(String key, String fallback) {
        try (InputStream in = McpackDeobfuscator.class.getResourceAsStream("/version.json")) {
            if (in == null) {
                return fallback;
            }
            String json = readAll(in);
            return readJsonString(json, key, fallback);
        } catch (Exception e) {
            return fallback;
        }
    }

    /**
     * Read a localized value from {@code /version.json}. For Chinese the
     * {@code <key>_Chinese} field is preferred and falls back to the plain
     * {@code <key>} (English) field. {@code zh=false} always uses {@code <key>}.
     */
    private static String loadMetaLang(String key, boolean zh, String fallback) {
        try (InputStream in = McpackDeobfuscator.class.getResourceAsStream("/version.json")) {
            if (in == null) {
                return fallback;
            }
            String json = readAll(in);
            if (zh) {
                String localized = readJsonString(json, key + "_Chinese", null);
                if (localized != null) {
                    return localized;
                }
            }
            return readJsonString(json, key, fallback);
        } catch (Exception e) {
            return fallback;
        }
    }

    /** Extract a JSON string value, or {@code fallback} if absent/malformed. */
    private static String readJsonString(String json, String key, String fallback) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\"" + java.util.regex.Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"")
                .matcher(json);
        if (m.find()) {
            return unescapeJson(m.group(1));
        }
        return fallback;
    }

    /** Decode JSON {@code \\uXXXX} escapes into the actual characters. */
    private static String unescapeJson(String s) {
        if (s.indexOf('\\') < 0) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 5 < s.length() && s.charAt(i + 1) == 'u') {
                try {
                    sb.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                    i += 5;
                    continue;
                } catch (NumberFormatException ignore) {
                    // fall through and keep the literal
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** Interface for panels that need re-localizing on language change. */
    private interface Refreshable {
        void refresh();
    }

    private final JComboBox<Lang> langBox = new JComboBox<Lang>(new Lang[]{Lang.AUTO, Lang.EN, Lang.ZH});
    private final JTabbedPane tabs = new JTabbedPane();
    private final CheckPanel checkPanel = new CheckPanel();
    private final DeobfuscatePanel deobfuscatePanel = new DeobfuscatePanel();
    private final ObfuscatePanel obfuscatePanel = new ObfuscatePanel();
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JLabel statusLabel = new JLabel();
    private final JMenu helpMenu = new JMenu();
    private final JMenuItem aboutItem = new JMenuItem();

    /** Currently selected language mode. */
    private Lang mode = Lang.AUTO;

    public McpackDeobfuscator() {
        super();
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(760, 620));
        setLocationByPlatform(true);

        buildUi();
        setupLanguageBox();
        langBox.setSelectedItem(Lang.AUTO);
        refreshTexts();
    }

    private void buildUi() {
        // Top: language selector.
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        JLabel langLabel = new JLabel("lang.label");
        langLabel.setName("lang.label");
        top.add(langLabel);
        top.add(langBox);
        top.setBorder(BorderFactory.createEmptyBorder(6, 12, 0, 12));

        tabs.addTab("", checkPanel);
        tabs.addTab("", deobfuscatePanel);
        tabs.addTab("", obfuscatePanel);

        // Bottom: progress + status.
        JPanel bottom = new JPanel(new BorderLayout(8, 4));
        bottom.setBorder(BorderFactory.createEmptyBorder(4, 12, 12, 12));
        bottom.add(progressBar, BorderLayout.CENTER);
        bottom.add(statusLabel, BorderLayout.EAST);

        // Help menu with About (version + GitHub link).
        aboutItem.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                showAbout();
            }
        });
        helpMenu.add(aboutItem);
        JMenuBar menuBar = new JMenuBar();
        menuBar.add(helpMenu);
        setJMenuBar(menuBar);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(top, BorderLayout.NORTH);
        getContentPane().add(tabs, BorderLayout.CENTER);
        getContentPane().add(bottom, BorderLayout.SOUTH);
    }

    /** About dialog: version, repository link and update check, localized. */
    private void showAbout() {
        boolean zh = Lang.resolve(mode) == Lang.ZH;
        String name = loadMetaLang("name", zh, tr("app.title"));
        String desc = loadMetaLang("description", zh, "");
        Object[] options = {tr("about.checkUpdate"), tr("about.open"), tr("about.close")};
        String msg = name + " v" + VERSION + "\n\n"
                + (desc.isEmpty() ? "" : desc + "\n\n")
                + (zh ? "\u4ed3\u5e93\u5730\u5740\uff1a\n" : "Repository:\n")
                + GITHUB_URL;
        int r = JOptionPane.showOptionDialog(this,
                msg,
                name, JOptionPane.DEFAULT_OPTION,
                JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
        if (r == 0) {
            checkUpdateGui(zh);
        } else if (r == 1) {
            try {
                Desktop.getDesktop().browse(new URI(GITHUB_URL));
            } catch (Exception ex) {
                // Desktop browsing unavailable; the URL is still shown.
            }
        }
    }

    /** Check for a newer release on a background thread, then report. */
    private void checkUpdateGui(final boolean zh) {
        setBusy(true);
        SwingWorker<String, Void> w = new SwingWorker<String, Void>() {
            protected String doInBackground() throws Exception {
                URL url = new URL("https://api.github.com/repos/848488489-ff/mcpack-deobfuscator/releases/latest");
                HttpURLConnection conn = openConn(url);
                int code = conn.getResponseCode();
                return code == 200 ? parseTagName(readAll(conn.getInputStream())) : null;
            }
            protected void done() {
                String title = tr("about.update.title");
                try {
                    String latest = get();
                    String msg;
                    int type;
                    if (latest == null) {
                        msg = tr("about.update.failed");
                        type = JOptionPane.ERROR_MESSAGE;
                    } else if (compareVersions(latest, VERSION) > 0) {
                        msg = trf("about.update.new", latest, GITHUB_URL + "/releases/latest");
                        type = JOptionPane.INFORMATION_MESSAGE;
                    } else {
                        msg = trf("about.update.latest", VERSION);
                        type = JOptionPane.INFORMATION_MESSAGE;
                    }
                    JOptionPane.showMessageDialog(McpackDeobfuscator.this, msg, title, type);
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(McpackDeobfuscator.this,
                            tr("about.update.failed"), title, JOptionPane.ERROR_MESSAGE);
                } finally {
                    setBusy(false);
                }
            }
        };
        w.execute();
    }


    private void setupLanguageBox() {
        langBox.setRenderer(new javax.swing.DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            public java.awt.Component getListCellRendererComponent(
                    javax.swing.JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Lang) {
                    setText(nativeName((Lang) value));
                }
                return this;
            }
        });
        langBox.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Lang sel = (Lang) langBox.getSelectedItem();
                if (sel != null) {
                    mode = sel;
                    refreshTexts();
                }
            }
        });
    }

    private String nativeName(Lang l) {
        switch (l) {
            case ZH:
                return "Chinese";
            case EN:
                return "English";
            default:
                return "Auto";
        }
    }

    /** Re-apply all localized strings after a language change. */
    private void refreshTexts() {
        boolean zh = Lang.resolve(mode) == Lang.ZH;
        setTitle(loadMetaLang("name", zh, tr("app.title")));
        ((JLabel) ((JPanel) getContentPane().getComponent(0)).getComponent(0)).setText(tr("lang.label"));
        tabs.setTitleAt(0, tr("tab.check"));
        tabs.setTitleAt(1, tr("tab.deobfuscate"));
        tabs.setTitleAt(2, tr("tab.obfuscate"));
        helpMenu.setText(tr("menu.help"));
        aboutItem.setText(tr("menu.about"));
        checkPanel.refresh();
        deobfuscatePanel.refresh();
        obfuscatePanel.refresh();
        statusLabel.setText(tr("status.ready"));
    }

    private String tr(String key) {
        return Lang.tr(mode, key);
    }

    private String trf(String key, Object... args) {
        return String.format(Lang.tr(mode, key), args);
    }

    private void setBusy(boolean busy) {
        checkPanel.setEnabledAll(!busy);
        deobfuscatePanel.setEnabledAll(!busy);
        obfuscatePanel.setEnabledAll(!busy);
        setCursor(busy ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR)
                : Cursor.getDefaultCursor());
    }

    // --
    // Shared helpers for file chooser and drag & drop.
    // --

    private static void installDrop(JPanel panel, final JTextField field) {
        panel.setDropTarget(new DropTarget(panel, new DropTargetAdapter() {
            public void drop(DropTargetDropEvent evt) {
                try {
                    evt.acceptDrop(DnDConstants.ACTION_COPY);
                    Object data = evt.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (data instanceof List) {
                        List<?> files = (List<?>) data;
                        if (!files.isEmpty() && files.get(0) instanceof File) {
                            field.setText(((File) files.get(0)).getAbsolutePath());
                        }
                    }
                    evt.dropComplete(true);
                } catch (Exception ex) {
                    evt.dropComplete(false);
                }
            }
        }));
    }

    private void choose(JTextField field, boolean save) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("ZIP / mcpack", "zip", "mcpack"));
        if (!field.getText().trim().isEmpty()) {
            chooser.setSelectedFile(new File(field.getText().trim()));
        }
        int r = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
        if (r == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            field.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    /** Suggested output: keep the input extension (.zip stays .zip, .mcpack stays .mcpack). */
    private static Path defaultOutput(Path input, String suffix) {
        String name = input.getFileName().toString();
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        String ext = ".zip";
        if (lower.endsWith(".mcpack")) {
            name = name.substring(0, name.length() - ".mcpack".length());
            ext = ".mcpack";
        } else if (lower.endsWith(".zip")) {
            name = name.substring(0, name.length() - ".zip".length());
        }
        return input.resolveSibling(name + suffix + ext);
    }

    /** Whether two paths point at the same file (normalized; case-insensitive on Windows). */
    private static boolean samePath(Path a, Path b) {
        if (a == null || b == null) {
            return false;
        }
        String sa = a.toAbsolutePath().normalize().toString();
        String sb = b.toAbsolutePath().normalize().toString();
        if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) {
            return sa.equalsIgnoreCase(sb);
        }
        return sa.equals(sb);
    }

    // --
    // Check (inspect) area.
    // --

    private class CheckPanel extends JPanel implements Refreshable {
        private static final long serialVersionUID = 1L;

        private final JTextField inputField = new JTextField(44);
        private final JButton browseIn = new JButton();
        private final JButton checkBtn = new JButton();
        private final JTextArea logArea = new JTextArea();

        CheckPanel() {
            setLayout(new BorderLayout());

            JPanel form = new JPanel(new GridBagLayout());
            form.setBorder(BorderFactory.createEmptyBorder(12, 12, 6, 12));
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(4, 4, 4, 4);
            c.fill = GridBagConstraints.HORIZONTAL;
            c.anchor = GridBagConstraints.WEST;

            JLabel inLabel = new JLabel("input.label");
            inLabel.setName("input.label");
            c.gridx = 0; c.gridy = 0; c.weightx = 0;
            form.add(inLabel, c);
            c.gridx = 1; c.weightx = 1;
            form.add(inputField, c);
            c.gridx = 2; c.weightx = 0;
            form.add(browseIn, c);

            add(form, BorderLayout.NORTH);

            logArea.setEditable(false);
            logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            JScrollPane scroll = new JScrollPane(logArea);
            scroll.setBorder(BorderFactory.createTitledBorder(""));
            add(scroll, BorderLayout.CENTER);

            JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
            south.add(checkBtn);
            add(south, BorderLayout.SOUTH);

            installDrop(this, inputField);
            browseIn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    choose(inputField, false);
                }
            });
            checkBtn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    startCheck();
                }
            });
        }

        public void refresh() {
            setLabelText("input.label", tr("input.label"));
            browseIn.setText(tr("browse"));
            checkBtn.setText(tr("check.btn"));
            ((javax.swing.border.TitledBorder) findScrollBorder()).setTitle(tr("log.header"));
        }

        private javax.swing.border.TitledBorder findScrollBorder() {
            for (java.awt.Component comp : getComponents()) {
                if (comp instanceof JScrollPane && ((JScrollPane) comp).getBorder() instanceof javax.swing.border.TitledBorder) {
                    return (javax.swing.border.TitledBorder) ((JScrollPane) comp).getBorder();
                }
            }
            return BorderFactory.createTitledBorder("");
        }

        private void setLabelText(String name, String text) {
            for (java.awt.Component comp : getComponents()) {
                if (comp instanceof JPanel) {
                    for (java.awt.Component sub : ((JPanel) comp).getComponents()) {
                        if (name.equals(sub.getName()) && sub instanceof JLabel) {
                            ((JLabel) sub).setText(text);
                        }
                    }
                }
            }
        }

        void setEnabledAll(boolean b) {
            inputField.setEnabled(b);
            browseIn.setEnabled(b);
            checkBtn.setEnabled(b);
        }

        void appendLog(String line) {
            logArea.append(line + System.lineSeparator());
            logArea.setCaretPosition(logArea.getDocument().getLength());
        }

        private void startCheck() {
            final String in = inputField.getText().trim();
            if (in.isEmpty()) {
                JOptionPane.showMessageDialog(McpackDeobfuscator.this, tr("error.paths"),
                        tr("app.title"), JOptionPane.WARNING_MESSAGE);
                return;
            }
            final Path input = Paths.get(in);
            final Lang langAtStart = mode;

            setBusy(true);
            logArea.setText("");
            appendLog(tr("check.header"));

            final long startNanos = System.nanoTime();
            SwingWorker<CheckEngine.CheckResult, String> worker =
                    new SwingWorker<CheckEngine.CheckResult, String>() {
                @Override
                protected CheckEngine.CheckResult doInBackground() throws Exception {
                    return CheckEngine.check(input, langAtStart, CheckOptions.defaults());
                }

                @Override
                protected void done() {
                    setBusy(false);
                    try {
                        CheckEngine.CheckResult r = get();
                        appendLog("");
                        appendLog(trf("check.done", r.entryCount));
                        if (r.details.isEmpty()) {
                            appendLog("  " + tr("detect.none"));
                        } else {
                            for (String d : r.details) {
                                appendLog("  " + d);
                            }
                        }
                        appendLog("");
                        appendLog(tr("check.verdict.header") + " " + tr(r.verdictKey));
                        appendLog(trf("check.elapsed", (System.nanoTime() - startNanos) / 1e9));
                        statusLabel.setText(tr(r.verdictKey));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException ee) {
                        appendLog(tr("error.open") + ": " + ee.getCause());
                        statusLabel.setText(tr("status.error"));
                    }
                }
            };
            worker.execute();
        }
    }

    // --
    // Deobfuscate area.
    // --

    private class DeobfuscatePanel extends JPanel implements Refreshable {
        private static final long serialVersionUID = 1L;

        private final JTextField inputField = new JTextField(38);
        private final JTextField outputField = new JTextField(38);
        private final JButton browseIn = new JButton();
        private final JButton browseOut = new JButton();
        private final JButton deobfuscateBtn = new JButton();
        private final JTextArea logArea = new JTextArea();

        DeobfuscatePanel() {
            setLayout(new BorderLayout());

            JPanel form = new JPanel(new GridBagLayout());
            form.setBorder(BorderFactory.createEmptyBorder(12, 12, 6, 12));
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(4, 4, 4, 4);
            c.fill = GridBagConstraints.HORIZONTAL;
            c.anchor = GridBagConstraints.WEST;

            JLabel inLabel = new JLabel("input.label");
            inLabel.setName("input.label");
            c.gridx = 0; c.gridy = 0; c.weightx = 0;
            form.add(inLabel, c);
            c.gridx = 1; c.weightx = 1;
            form.add(inputField, c);
            c.gridx = 2; c.weightx = 0;
            form.add(browseIn, c);

            JLabel outLabel = new JLabel("output.label");
            outLabel.setName("output.label");
            c.gridx = 0; c.gridy = 1; c.weightx = 0;
            form.add(outLabel, c);
            c.gridx = 1; c.weightx = 1;
            form.add(outputField, c);
            c.gridx = 2; c.weightx = 0;
            form.add(browseOut, c);

            add(form, BorderLayout.NORTH);

            logArea.setEditable(false);
            logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            JScrollPane scroll = new JScrollPane(logArea);
            scroll.setBorder(BorderFactory.createTitledBorder(""));
            scroll.setName("log.border");
            add(scroll, BorderLayout.CENTER);

            JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
            south.add(deobfuscateBtn);
            add(south, BorderLayout.SOUTH);

            installDrop(this, inputField);
            browseIn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    choose(inputField, false);
                }
            });
            browseOut.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    choose(outputField, true);
                }
            });
            deobfuscateBtn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    startDeobfuscate();
                }
            });
        }

        public void refresh() {
            setLabelText("input.label", tr("input.label"));
            setLabelText("output.label", tr("output.label"));
            browseIn.setText(tr("browse"));
            browseOut.setText(tr("browse"));
            deobfuscateBtn.setText(tr("deobfuscate"));
            ((javax.swing.border.TitledBorder) findScrollBorder()).setTitle(tr("log.header"));
        }

        private javax.swing.border.TitledBorder findScrollBorder() {
            for (java.awt.Component comp : getComponents()) {
                if (comp instanceof JScrollPane && ((JScrollPane) comp).getBorder() instanceof javax.swing.border.TitledBorder) {
                    return (javax.swing.border.TitledBorder) ((JScrollPane) comp).getBorder();
                }
            }
            return BorderFactory.createTitledBorder("");
        }

        private void setLabelText(String name, String text) {
            for (java.awt.Component comp : getComponents()) {
                if (comp instanceof JPanel) {
                    for (java.awt.Component sub : ((JPanel) comp).getComponents()) {
                        if (name.equals(sub.getName()) && sub instanceof JLabel) {
                            ((JLabel) sub).setText(text);
                        }
                    }
                }
            }
        }

        void setEnabledAll(boolean b) {
            inputField.setEnabled(b);
            outputField.setEnabled(b);
            browseIn.setEnabled(b);
            browseOut.setEnabled(b);
            deobfuscateBtn.setEnabled(b);
        }

        void appendLog(String line) {
            logArea.append(line + System.lineSeparator());
            logArea.setCaretPosition(logArea.getDocument().getLength());
        }

        private void startDeobfuscate() {
            final String in = inputField.getText().trim();
            final String out = outputField.getText().trim();
            if (in.isEmpty() || out.isEmpty()) {
                JOptionPane.showMessageDialog(McpackDeobfuscator.this, tr("error.paths"),
                        tr("app.title"), JOptionPane.WARNING_MESSAGE);
                return;
            }
            final Path input = Paths.get(in);
            final Path output = Paths.get(out);
            if (samePath(input, output)) {
                int choice = JOptionPane.showConfirmDialog(McpackDeobfuscator.this,
                        tr("deobfuscate.samefile"), tr("deobfuscate.samefile.title"),
                        JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (choice != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            if (outputField.getText().trim().isEmpty()) {
                outputField.setText(defaultOutput(input, "_deobfuscated").toString());
            }

            setBusy(true);
            logArea.setText("");
            appendLog(tr("detect.header"));
            try {
                List<String> findings = DeobfuscateEngine.detect(input, mode);
                if (findings.isEmpty()) {
                    appendLog("  " + tr("detect.none"));
                } else {
                    for (String f : findings) {
                        appendLog("  [!] " + f);
                    }
                }
            } catch (Exception ex) {
                appendLog("  " + tr("error.open") + ": " + ex.getMessage());
            }
            appendLog(tr("deobfuscate.header"));

            final long startNanos = System.nanoTime();
            SwingWorker<DeobfuscateEngine.Result, String> worker = new SwingWorker<DeobfuscateEngine.Result, String>() {
                @Override
                protected DeobfuscateEngine.Result doInBackground() throws Exception {
                    return DeobfuscateEngine.deobfuscate(input, output, new DeobfuscateEngine.Progress() {
                        public void update(int done, int total) {
                            setProgress(total > 0 ? (int) (done * 100L / total) : 0);
                        }
                    });
                }

                @Override
                protected void done() {
                    setBusy(false);
                    try {
                        DeobfuscateEngine.Result r = get();
                        appendLog("");
                        appendLog(trf("deobfuscate.done", r.ok, r.skipped, r.fakeDirs, r.bytes));
                        appendLog(trf("deobfuscate.content",
                                r.pngFixed, r.oggFixed, r.jsonPrettified, r.nbtChecked, r.nbtBad));
                        appendLog(trf("deobfuscate.elapsed", (System.nanoTime() - startNanos) / 1e9));
                        if (!r.warnings.isEmpty()) {
                            appendLog(tr("warnings.header"));
                            for (String w : r.warnings) {
                                appendLog("  ! " + w);
                            }
                        }
                        appendLog("");
                        appendLog(trf("status.done", output.toString()));
                        statusLabel.setText(tr("status.done.short"));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException ee) {
                        appendLog(tr("error.open") + ": " + ee.getCause());
                        statusLabel.setText(tr("status.error"));
                    }
                }
            };
            worker.addPropertyChangeListener(new PropertyChangeListener() {
                public void propertyChange(PropertyChangeEvent evt) {
                    if ("progress".equals(evt.getPropertyName())) {
                        progressBar.setValue((Integer) evt.getNewValue());
                    }
                }
            });
            worker.execute();
        }
    }

    // --
    // Obfuscate area.
    // --

    private class ObfuscatePanel extends JPanel implements Refreshable {
        private static final long serialVersionUID = 1L;

        private final JTextField inputField = new JTextField(38);
        private final JTextField outputField = new JTextField(38);
        private final JButton browseIn = new JButton();
        private final JButton browseOut = new JButton();
        private final JButton obfuscateBtn = new JButton();
        private final JTextArea logArea = new JTextArea();

        private final JComboBox<ObfuscateEngine.ObfuscateOptions.NameMode> nameModeBox =
                new JComboBox<ObfuscateEngine.ObfuscateOptions.NameMode>(
                        ObfuscateEngine.ObfuscateOptions.NameMode.values());
        private final JSlider percentSlider = new JSlider(0, 100, 100);
        private final JLabel percentLabel = new JLabel("100%");
        private final JSlider dirPercentSlider = new JSlider(0, 100, 0);
        private final JLabel dirPercentLabel = new JLabel("0%");
        private final JCheckBox fakeEocdChk = new JCheckBox();
        private final JCheckBox crcChk = new JCheckBox();
        private final JCheckBox sizesChk = new JCheckBox("", true);
        private final JCheckBox contentPngChk = new JCheckBox();
        private final JCheckBox contentOggChk = new JCheckBox();
        private final JCheckBox contentJsonChk = new JCheckBox();
        private final JTextField seedField = new JTextField("24237", 10);
        private final DefaultListModel<String> whitelistModel = new DefaultListModel<String>();
        private final JList<String> whitelistList = new JList<String>(whitelistModel);
        private final JTextField whitelistInput = new JTextField(20);
        private final JButton whitelistAddBtn = new JButton("+");
        private final JButton whitelistRemoveBtn = new JButton("-");

        private final JLabel nameModeLabel = new JLabel("namemode.label");
        private final JLabel percentLabelTitle = new JLabel("percent.label");
        private final JLabel dirPercentLabelTitle = new JLabel("fakedir.label");
        private final JLabel seedLabel = new JLabel("seed.label");
        private final JLabel whitelistLabel = new JLabel("whitelist.label");

        ObfuscatePanel() {
            setLayout(new BorderLayout());

            JPanel form = new JPanel(new GridBagLayout());
            form.setBorder(BorderFactory.createEmptyBorder(12, 12, 6, 12));
            GridBagConstraints c = new GridBagConstraints();
            c.insets = new Insets(4, 4, 4, 4);
            c.fill = GridBagConstraints.HORIZONTAL;
            c.anchor = GridBagConstraints.WEST;

            // Input.
            JLabel inLabel = new JLabel("input.label");
            inLabel.setName("input.label");
            c.gridx = 0; c.gridy = 0; c.weightx = 0;
            form.add(inLabel, c);
            c.gridx = 1; c.weightx = 1;
            form.add(inputField, c);
            c.gridx = 2; c.weightx = 0;
            form.add(browseIn, c);

            // Output.
            JLabel outLabel = new JLabel("output.label");
            outLabel.setName("output.label");
            c.gridx = 0; c.gridy = 1; c.weightx = 0;
            form.add(outLabel, c);
            c.gridx = 1; c.weightx = 1;
            form.add(outputField, c);
            c.gridx = 2; c.weightx = 0;
            form.add(browseOut, c);

            // Name mode.
            c.gridx = 0; c.gridy = 2; c.weightx = 0;
            form.add(nameModeLabel, c);
            c.gridx = 1; c.gridwidth = 2; c.weightx = 1;
            form.add(nameModeBox, c);
            c.gridwidth = 1;

            // Percent.
            c.gridx = 0; c.gridy = 3; c.weightx = 0;
            form.add(percentLabelTitle, c);
            JPanel percentRow = new JPanel(new BorderLayout(6, 0));
            percentRow.add(percentSlider, BorderLayout.CENTER);
            percentRow.add(percentLabel, BorderLayout.EAST);
            c.gridx = 1; c.gridwidth = 2; c.weightx = 1;
            form.add(percentRow, c);
            c.gridwidth = 1;

            // Options.
            JPanel opts = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            opts.add(fakeEocdChk);
            opts.add(crcChk);
            opts.add(sizesChk);
            opts.add(contentPngChk);
            opts.add(contentOggChk);
            opts.add(contentJsonChk);
            c.gridx = 0; c.gridy = 4; c.gridwidth = 3; c.weightx = 1;
            form.add(opts, c);
            c.gridwidth = 1;

            // Seed.
            c.gridx = 0; c.gridy = 5; c.weightx = 0;
            form.add(seedLabel, c);
            c.gridx = 1; c.gridwidth = 2; c.weightx = 1;
            form.add(seedField, c);
            c.gridwidth = 1;

            // Fake directory percentage.
            c.gridx = 0; c.gridy = 6; c.weightx = 0;
            form.add(dirPercentLabelTitle, c);
            JPanel dirRow = new JPanel(new BorderLayout(6, 0));
            dirRow.add(dirPercentSlider, BorderLayout.CENTER);
            dirRow.add(dirPercentLabel, BorderLayout.EAST);
            c.gridx = 1; c.gridwidth = 2; c.weightx = 1;
            form.add(dirRow, c);
            c.gridwidth = 1;

            // Whitelist (editable list: exact entry names or path prefixes).
            c.gridx = 0; c.gridy = 7; c.weightx = 0; c.anchor = GridBagConstraints.NORTHWEST;
            form.add(whitelistLabel, c);
            c.gridx = 1; c.gridwidth = 2; c.weightx = 1;
            JPanel wlPanel = new JPanel(new BorderLayout(6, 4));
            JPanel wlRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            wlRow.add(whitelistInput);
            wlRow.add(whitelistAddBtn);
            wlRow.add(whitelistRemoveBtn);
            wlPanel.add(wlRow, BorderLayout.NORTH);
            JScrollPane wlScroll = new JScrollPane(whitelistList);
            wlScroll.setPreferredSize(new Dimension(420, 70));
            wlPanel.add(wlScroll, BorderLayout.CENTER);
            form.add(wlPanel, c);
            c.gridwidth = 1; c.anchor = GridBagConstraints.WEST;

            whitelistAddBtn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    addWhitelistItem();
                }
            });
            whitelistRemoveBtn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    removeWhitelistItem();
                }
            });
            whitelistInput.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    addWhitelistItem();
                }
            });

            add(form, BorderLayout.NORTH);

            logArea.setEditable(false);
            logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            JScrollPane scroll = new JScrollPane(logArea);
            scroll.setBorder(BorderFactory.createTitledBorder(""));
            add(scroll, BorderLayout.CENTER);

            JPanel south = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
            south.add(obfuscateBtn);
            add(south, BorderLayout.SOUTH);

            installDrop(this, inputField);
            browseIn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    choose(inputField, false);
                }
            });
            browseOut.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    choose(outputField, true);
                }
            });
            obfuscateBtn.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) {
                    startObfuscate();
                }
            });

            percentSlider.addChangeListener(new javax.swing.event.ChangeListener() {
                public void stateChanged(javax.swing.event.ChangeEvent e) {
                    percentLabel.setText(percentSlider.getValue() + "%");
                }
            });
            dirPercentSlider.addChangeListener(new javax.swing.event.ChangeListener() {
                public void stateChanged(javax.swing.event.ChangeEvent e) {
                    dirPercentLabel.setText(dirPercentSlider.getValue() + "%");
                }
            });
        }

        /** Build ObfuscateOptions from the current control state. */
        private ObfuscateEngine.ObfuscateOptions readOptions() {
            ObfuscateEngine.ObfuscateOptions o = new ObfuscateEngine.ObfuscateOptions();
            o.nameMode = (ObfuscateEngine.ObfuscateOptions.NameMode) nameModeBox.getSelectedItem();
            o.namePercent = percentSlider.getValue();
            o.fakeDirPercent = dirPercentSlider.getValue();
            o.fakeEocd = fakeEocdChk.isSelected();
            o.perturbCrc = crcChk.isSelected();
            o.perturbSizes = sizesChk.isSelected();
            o.obfuscatePng = contentPngChk.isSelected();
            o.obfuscateOgg = contentOggChk.isSelected();
            o.obfuscateJson = contentJsonChk.isSelected();
            try {
                o.seed = parseSeed(seedField.getText());
            } catch (NumberFormatException ex) {
                o.seed = 0x5EEDL;
                JOptionPane.showMessageDialog(
                        SwingUtilities.getWindowAncestor(this),
                        tr("seed.invalid"), tr("seed.invalid.title"),
                        JOptionPane.WARNING_MESSAGE);
            }
            // Whitelist: the list model holds exact names or path prefixes.
            o.whitelist.clear();
            for (int i = 0; i < whitelistModel.size(); i++) {
                String item = whitelistModel.get(i).trim();
                if (!item.isEmpty()) {
                    o.whitelist.add(item);
                }
            }
            return o;
        }

        public void refresh() {
            setLabelText("input.label", tr("input.label"));
            setLabelText("output.label", tr("output.label"));
            browseIn.setText(tr("browse"));
            browseOut.setText(tr("browse"));
            obfuscateBtn.setText(tr("obfuscate"));
            nameModeLabel.setText(tr("namemode.label"));
            percentLabelTitle.setText(tr("percent.label"));
            dirPercentLabelTitle.setText(tr("fakedir.label"));
            seedLabel.setText(tr("seed.label"));
            whitelistLabel.setText(tr("whitelist.label"));
            fakeEocdChk.setText(tr("fakeeocd"));
            crcChk.setText(tr("crc"));
            sizesChk.setText(tr("sizes"));
            contentPngChk.setText(tr("content.png"));
            contentOggChk.setText(tr("content.ogg"));
            contentJsonChk.setText(tr("content.json"));
            whitelistAddBtn.setText(tr("whitelist.add"));
            whitelistRemoveBtn.setText(tr("whitelist.remove"));
            ((javax.swing.border.TitledBorder) findScrollBorder()).setTitle(tr("log.header"));
        }

        private javax.swing.border.TitledBorder findScrollBorder() {
            for (java.awt.Component comp : getComponents()) {
                if (comp instanceof JScrollPane && ((JScrollPane) comp).getBorder() instanceof javax.swing.border.TitledBorder) {
                    return (javax.swing.border.TitledBorder) ((JScrollPane) comp).getBorder();
                }
            }
            return BorderFactory.createTitledBorder("");
        }

        private void setLabelText(String name, String text) {
            for (java.awt.Component comp : getComponents()) {
                if (comp instanceof JPanel) {
                    for (java.awt.Component sub : ((JPanel) comp).getComponents()) {
                        if (name.equals(sub.getName()) && sub instanceof JLabel) {
                            ((JLabel) sub).setText(text);
                        }
                    }
                }
            }
        }

        private void addWhitelistItem() {
            String t = whitelistInput.getText().trim();
            if (t.isEmpty()) {
                return;
            }
            if (!whitelistModel.contains(t)) {
                whitelistModel.addElement(t);
            }
            whitelistInput.setText("");
        }

        private void removeWhitelistItem() {
            int idx = whitelistList.getSelectedIndex();
            if (idx >= 0) {
                whitelistModel.remove(idx);
            }
        }

        void setEnabledAll(boolean b) {
            inputField.setEnabled(b);
            outputField.setEnabled(b);
            browseIn.setEnabled(b);
            browseOut.setEnabled(b);
            obfuscateBtn.setEnabled(b);
        }

        void appendLog(String line) {
            logArea.append(line + System.lineSeparator());
            logArea.setCaretPosition(logArea.getDocument().getLength());
        }

        private void startObfuscate() {
            final String in = inputField.getText().trim();
            final String out = outputField.getText().trim();
            if (in.isEmpty() || out.isEmpty()) {
                JOptionPane.showMessageDialog(McpackDeobfuscator.this, tr("error.paths"),
                        tr("app.title"), JOptionPane.WARNING_MESSAGE);
                return;
            }
            final Path input = Paths.get(in);
            final Path output = out.isEmpty() ? defaultOutput(input, "_obfuscated")
                    : Paths.get(out);
            if (outputField.getText().trim().isEmpty()) {
                outputField.setText(output.toString());
            }
            final ObfuscateEngine.ObfuscateOptions opts = readOptions();

            setBusy(true);
            logArea.setText("");
            appendLog(tr("obfuscate.header"));
            appendLog("  " + trf("obfuscate.params", opts.nameMode, opts.namePercent,
                    opts.fakeDirPercent, opts.fakeEocd, opts.perturbCrc,
                    opts.perturbSizes, opts.seed));

            final long startNanos = System.nanoTime();
            SwingWorker<ObfuscateEngine.ObfuscateResult, String> worker =
                    new SwingWorker<ObfuscateEngine.ObfuscateResult, String>() {
                @Override
                protected ObfuscateEngine.ObfuscateResult doInBackground() throws Exception {
                    return ObfuscateEngine.obfuscate(input, output, opts);
                }

                @Override
                protected void done() {
                    setBusy(false);
                    try {
                        ObfuscateEngine.ObfuscateResult r = get();
                        appendLog("");
                        appendLog(trf("obfuscate.done", r.entries, r.modified, r.bytes));
                        if (opts.anyContent()) {
                            appendLog(trf("obfuscate.content",
                                    r.pngObfuscated, r.oggObfuscated, r.jsonMinified));
                        }
                        appendLog(trf("obfuscate.elapsed", (System.nanoTime() - startNanos) / 1e9));
                        appendLog("");
                        appendLog(trf("status.done", output.toString()));
                        statusLabel.setText(tr("status.done.short"));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException ee) {
                        Throwable c = ee.getCause();
                        appendLog(c instanceof IllegalArgumentException
                                ? c.getMessage()
                                : tr("error.open") + ": " + c);
                        statusLabel.setText(tr("status.error"));
                    }
                }
            };
            worker.execute();
        }
    }

    // --
    // Entry point.
    // --

    public static void main(String[] args) throws Exception {
        // Extract --lang and the standalone --cli flag; everything else
        // keeps its order so CLI commands can appear anywhere (not just args[0]).
        String lang = "english";
        boolean wantCli = false;
        List<String> rest = new ArrayList<String>();
        for (int i = 0; i < args.length; i++) {
            if ("--lang".equals(args[i])) {
                if (i + 1 < args.length) {
                    String v = args[i + 1].toLowerCase(java.util.Locale.ROOT);
                    if (v.startsWith("chinese")) {
                        lang = "chinese";
                    } else if (v.startsWith("english")) {
                        lang = "english";
                    }
                    i++;
                }
            } else if ("--cli".equals(args[i])) {
                wantCli = true;
            } else {
                rest.add(args[i]);
            }
        }
        String[] cargs = rest.toArray(new String[0]);

        // CLI mode: an explicit --cli flag, or any recognized CLI command.
        if (cargs.length > 0 && dispatchCli(cargs, lang)) {
            return;
        }
        if (wantCli) {
            // --cli given but no command: show usage instead of the GUI.
            printHelp(lang);
            return;
        }

        // GUI mode.
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        SwingUtilities.invokeLater(new Runnable() {
            public void run() {
                McpackDeobfuscator app = new McpackDeobfuscator();
                app.setVisible(true);
            }
        });
    }

    /**
     * Handle a CLI command. Returns true if {@code args} matched a command
     * (help / update / version / deobfuscate / detect / check / obfuscate).
     */
    private static boolean dispatchCli(String[] args, String lang) throws Exception {
        final Lang langMode = "chinese".equals(lang) ? Lang.ZH : Lang.EN;
        if (args.length >= 1 && "--help".equals(args[0])) {
            printHelp(lang);
            return true;
        }
        if (args.length >= 1 && "--update".equals(args[0])) {
            updateSelf(lang);
            return true;
        }
        if (args.length >= 1 && "--changelog".equals(args[0])) {
            showChangelog(lang);
            return true;
        }
        if (args.length >= 1 && "--version".equals(args[0])) {
            System.out.println("mcpack-deobfuscator " + VERSION + " (" + GITHUB_URL + ")");
            return true;
        }
        if (args.length >= 1 && "--deobfuscate".equals(args[0])) {
            if (args.length < 3) {
                System.err.println(Lang.tr(langMode, "cli.usage.deobfuscate"));
                System.exit(2);
            }
            requireInput(Paths.get(args[1]), langMode);
            runCliDeobfuscate(Paths.get(args[1]), Paths.get(args[2]), langMode);
            return true;
        }
        if (args.length >= 1 && "--detect".equals(args[0])) {
            if (args.length < 2) {
                System.err.println(Lang.tr(langMode, "cli.usage.detect"));
                System.exit(2);
            }
            requireInput(Paths.get(args[1]), langMode);
            runCliDetect(Paths.get(args[1]), langMode);
            return true;
        }
        if (args.length >= 1 && "--check".equals(args[0])) {
            if (args.length < 2) {
                System.err.println(Lang.tr(langMode, "cli.usage.check"));
                System.exit(2);
            }
            requireInput(Paths.get(args[1]), langMode);
            CheckOptions opts = CheckOptions.defaults();
            for (int i = 2; i < args.length; i++) {
                if ("--config".equals(args[i])) {
                    if (i + 1 >= args.length) {
                        System.err.println(Lang.tr(langMode, "cli.usage.check"));
                        System.exit(2);
                    }
                    try {
                        opts = CheckConfig.load(Paths.get(args[++i]), langMode);
                    } catch (CheckConfig.ConfigException e) {
                        System.err.println(Lang.tr(langMode, "cli.config.invalid", e.getMessage()));
                        System.exit(1);
                    }
                }
            }
            runCliCheck(Paths.get(args[1]), opts, langMode);
            return true;
        }
        if (args.length >= 1 && "--check-config".equals(args[0])) {
            if (args.length < 2) {
                System.err.println(Lang.tr(langMode, "cli.usage.checkconfig"));
                System.exit(2);
            }
            runCliCheckConfig(Paths.get(args[1]), langMode);
            return true;
        }
        if (args.length >= 1 && "--obfuscate".equals(args[0])) {
            if (args.length < 3) {
                System.err.println(Lang.tr(langMode, "cli.usage.obfuscate"));
                System.exit(2);
            }
            runCliObfuscate(args, langMode);
            return true;
        }
        return false;
    }

    private static void runCliDeobfuscate(final Path input, final Path output, Lang lang) throws Exception {
        System.out.println("== mcpack-deobfuscator ==");
        System.out.println("input : " + input.toAbsolutePath());
        System.out.println("output: " + output.toAbsolutePath());

        List<String> findings = DeobfuscateEngine.detect(input, lang);
        System.out.println("findings: " + (findings.isEmpty() ? "none" : findings));

        long t0 = System.nanoTime();
        DeobfuscateEngine.Result r = DeobfuscateEngine.deobfuscate(input, output, null);
        double sec = (System.nanoTime() - t0) / 1e9;
        System.out.println("ok=" + r.ok + " skipped=" + r.skipped
                + " fakeDirs=" + r.fakeDirs + " bytes=" + r.bytes);
        System.out.println("content: pngFixed=" + r.pngFixed + " oggFixed=" + r.oggFixed
                + " jsonPrettified=" + r.jsonPrettified
                + " nbtChecked=" + r.nbtChecked + " nbtBad=" + r.nbtBad
               );
        for (String w : r.warnings) {
            System.out.println("WARN " + w);
        }
        System.out.println(String.format(java.util.Locale.ROOT, "elapsed: %.2f s", sec));
        System.out.println("done: " + output.toAbsolutePath());
    }

    private static void runCliDetect(final Path input, Lang lang) throws Exception {
        List<String> findings = DeobfuscateEngine.detect(input, lang);
        System.out.println("findings: " + (findings.isEmpty() ? "none" : findings));
    }

    /** Check a check-configuration file itself (not an archive). */
    private static void runCliCheckConfig(final Path cfg, Lang lang) {
        java.util.List<String> problems = CheckConfig.validate(cfg, lang);
        if (problems.isEmpty()) {
            CheckOptions opts = null;
            try {
                opts = CheckConfig.load(cfg, lang);
            } catch (CheckConfig.ConfigException e) {
                System.err.println(Lang.tr(lang, "cli.config.invalid", cfg.toAbsolutePath()));
                System.err.println("  - " + e.getMessage());
                System.exit(1);
                return;
            }
            System.out.println(Lang.tr(lang, "cli.config.valid", cfg.toAbsolutePath()));
            System.out.println(CheckConfig.describe(opts));
        } else {
            System.err.println(Lang.tr(lang, "cli.config.invalid", cfg.toAbsolutePath()));
            for (String p : problems) {
                System.err.println("  - " + p);
            }
            System.exit(1);
        }
    }

    /** Command-line check entry point. */
    private static void runCliCheck(final Path input, CheckOptions opts, Lang lang) throws Exception {
        long t0 = System.nanoTime();
        CheckEngine.CheckResult r = CheckEngine.check(input, lang, opts);
        double sec = (System.nanoTime() - t0) / 1e9;
        System.out.println(Lang.tr(lang, "cli.verdict", Lang.tr(lang, r.verdictKey)));
        System.out.println("entries=" + r.entryCount
                + " nameMismatch=" + r.nameMismatch
                + " sizeMismatch=" + r.sizeMismatch
                + " crcFieldMismatch=" + r.crcFieldMismatch
                + " fakeDirs=" + r.fakeDirs
                + " forgedEocd=" + r.forgedEocdAt0
                + " badCrc=" + r.badCrc
                + " unreadable=" + r.unreadable
                + " jvmReadable=" + r.jvmReadable);
        System.out.println("obfuscated=" + r.contentObfuscation
                + " png=" + r.packSquashPng
                + " ogg=" + r.packSquashOgg
                + " json=" + r.packSquashJson
                + " crcFingerprint=" + r.packSquashCrcFingerprint);
        for (String d : r.details) {
            System.out.println("  " + d);
        }
        System.out.println(String.format(java.util.Locale.ROOT, "elapsed: %.2f s", sec));
    }

    /** Command-line protection entry point with tunable parameters. */
    private static void runCliObfuscate(String[] args, Lang lang) throws Exception {
        Path input = Paths.get(args[1]);
        Path output = Paths.get(args[2]);
        requireInput(input, lang);
        ObfuscateEngine.ObfuscateOptions opts = new ObfuscateEngine.ObfuscateOptions();

        for (int i = 3; i < args.length; i++) {
            String a = args[i];
            if ("--name".equals(a) && i + 1 < args.length) {
                opts.nameMode = ObfuscateEngine.ObfuscateOptions.NameMode.valueOf(
                        args[++i].toUpperCase(java.util.Locale.ROOT));
            } else if ("--percent".equals(a) && i + 1 < args.length) {
                opts.namePercent = Integer.parseInt(args[++i]);
            } else if ("--fake-dir".equals(a) && i + 1 < args.length) {
                opts.fakeDirPercent = Integer.parseInt(args[++i]);
            } else if ("--eocd".equals(a)) {
                opts.fakeEocd = true;
            } else if ("--crc".equals(a)) {
                opts.perturbCrc = true;
            } else if ("--no-sizes".equals(a)) {
                opts.perturbSizes = false;
            } else if ("--content".equals(a)) {
                opts.obfuscatePng = true;
                opts.obfuscateOgg = true;
                opts.obfuscateJson = true;
            } else if ("--content-png".equals(a)) {
                opts.obfuscatePng = true;
            } else if ("--content-ogg".equals(a)) {
                opts.obfuscateOgg = true;
            } else if ("--content-json".equals(a)) {
                opts.obfuscateJson = true;
            } else if ("--seed".equals(a) && i + 1 < args.length) {
                opts.seed = parseSeed(args[++i]);
            } else if ("--whitelist".equals(a) && i + 1 < args.length) {
                for (String part : args[++i].split(",")) {
                    if (!part.trim().isEmpty()) {
                        opts.whitelist.add(part.trim());
                    }
                }
            }
        }

        System.out.println("== mcpack-deobfuscator ==");
        System.out.println("input : " + input.toAbsolutePath());
        System.out.println("output: " + output.toAbsolutePath());
        System.out.println("mode=" + opts.nameMode + " percent=" + opts.namePercent
                + " fakeDir=" + opts.fakeDirPercent
                + " eocd=" + opts.fakeEocd + " crc=" + opts.perturbCrc
                + " sizes=" + opts.perturbSizes
                + " contentPng=" + opts.obfuscatePng
                + " contentOgg=" + opts.obfuscateOgg
                + " contentJson=" + opts.obfuscateJson
                + " seed=" + opts.seed + " whitelist=" + opts.whitelist);
        ObfuscateEngine.ObfuscateResult r;
        long t0 = System.nanoTime();
        try {
            r = ObfuscateEngine.obfuscate(input, output, opts);
        } catch (IllegalArgumentException ex) {
            System.err.println("error: " + ex.getMessage());
            System.exit(1);
            return;
        }
        System.out.println("entries=" + r.entries + " modified=" + r.modified
                + " bytes=" + r.bytes);
        System.out.println("content: png=" + r.pngObfuscated + " ogg=" + r.oggObfuscated
                + " json=" + r.jsonMinified);
        double sec = (System.nanoTime() - t0) / 1e9;
        System.out.println(String.format(java.util.Locale.ROOT, "elapsed: %.2f s", sec));
        System.out.println("done: " + output.toAbsolutePath());
    }

    /**
     * Parse a seed from CLI or GUI input. Accepts decimal or {@code 0x}-prefixed
     * hexadecimal and covers the full 64-bit unsigned range (0 .. 2^64-1) by
     * storing the value as the corresponding bit pattern in a {@code long};
     * negative values are still accepted for backwards compatibility. Throws
     * {@link NumberFormatException} if the value is out of range or malformed.
     */
    private static long parseSeed(String s) {
        String t = s.trim();
        boolean hex = t.startsWith("0x") || t.startsWith("0X");
        String num = hex ? t.substring(2) : t;
        if (num.isEmpty()) {
            throw new NumberFormatException("empty seed");
        }
        if (num.charAt(0) == '-') {
            return Long.parseLong(num, hex ? 16 : 10);
        }
        // Unsigned parse keeps the full 64-bit bit pattern (Random accepts any
        // long), so 0xFFFFFFFFFFFFFFFF and 18446744073709551615 are valid.
        return Long.parseUnsignedLong(num, hex ? 16 : 10);
    }

    /** Print the full CLI help (usage, options, about). {@code chinese} selects Chinese. */
    private static void printHelp(String lang) {
        boolean zh = "chinese".equals(lang);
        Lang langMode = zh ? Lang.ZH : Lang.EN;
        System.out.println("== " + loadMetaLang("name", zh, "mcpack-deobfuscator") + " ==");
        System.out.println(loadMetaLang("description", zh, ""));
        System.out.println();
        System.out.println(Lang.tr(langMode, "cli.help")
                .replace("{repo}", GITHUB_URL)
                .replace("{version}", VERSION));
    }

    /**
     * Self-update: check the latest GitHub release; if it is newer than the
     * running tool, download the release JAR and replace this JAR (or save the
     * new JAR next to it when the running JAR is locked, e.g. on Windows).
     * The release notes (update log) are printed in every case.
     */
    private static void updateSelf(String lang) {
        boolean zh = "chinese".equals(lang);
        Lang langMode = zh ? Lang.ZH : Lang.EN;
        String json = fetchLatestReleaseJson();
        if (json == null) {
            System.out.println(Lang.tr(langMode, "cli.update.failed", "no release info"));
            return;
        }
        String latest = parseTagName(json);
        if (latest == null) {
            System.out.println(Lang.tr(langMode, "cli.update.failed", "no release info"));
            return;
        }
        System.out.println(Lang.tr(langMode, "cli.update.current", VERSION));
        System.out.println(Lang.tr(langMode, "cli.update.latest", latest));
        if (compareVersions(latest, VERSION) <= 0) {
            System.out.println(Lang.tr(langMode, "cli.update.uptodate"));
            printChangelog(langMode, json);
            return;
        }
        String jarUrl = findAssetUrl(json, ".jar");
        if (jarUrl == null) {
            System.out.println(Lang.tr(langMode, "cli.update.noasset"));
            return;
        }
        System.out.println(Lang.tr(langMode, "cli.update.downloading", jarUrl));
        try {
            byte[] jar = downloadBytes(new URL(jarUrl));
            Path tmp = Files.createTempFile("mcpack-update-", ".jar");
            Files.write(tmp, jar);
            Path self = locateSelfJar();
            if (self != null && Files.isRegularFile(self)) {
                try {
                    Files.move(tmp, self, StandardCopyOption.REPLACE_EXISTING);
                    System.out.println(Lang.tr(langMode, "cli.update.updated", latest));
                } catch (IOException locked) {
                    // The running JAR is locked (Windows keeps the classpath
                    // jar open); save the new JAR beside it instead.
                    Path alt = self.resolveSibling("mcpack-deobfuscator-" + latest + ".jar");
                    Files.move(tmp, alt, StandardCopyOption.REPLACE_EXISTING);
                    System.out.println(Lang.tr(langMode, "cli.update.replaceFailed",
                            alt.toAbsolutePath()));
                }
            } else {
                Path alt = Paths.get("mcpack-deobfuscator-" + latest + ".jar").toAbsolutePath();
                Files.move(tmp, alt, StandardCopyOption.REPLACE_EXISTING);
                System.out.println(Lang.tr(langMode, "cli.update.replaceFailed", alt));
            }
        } catch (Exception e) {
            System.out.println(Lang.tr(langMode, "cli.update.failed", e.getMessage()));
            return;
        }
        printChangelog(langMode, json);
    }

    /** Print the release notes (update log) of the latest release. */
    private static void printChangelog(Lang langMode, String releaseJson) {
        String body = jsonString(releaseJson, "body");
        System.out.println();
        if (body == null || body.isEmpty()) {
            System.out.println(Lang.tr(langMode, "cli.changelog.empty"));
        } else {
            System.out.println(body);
        }
    }

    /** Show only the update log (release notes) of the latest release. */
    private static void showChangelog(String lang) {
        boolean zh = "chinese".equals(lang);
        Lang langMode = zh ? Lang.ZH : Lang.EN;
        String json = fetchLatestReleaseJson();
        if (json == null) {
            System.out.println(Lang.tr(langMode, "cli.update.failed", "no release info"));
            return;
        }
        String latest = parseTagName(json);
        System.out.println(Lang.tr(langMode, "cli.changelog.title",
                latest == null ? "?" : latest));
        printChangelog(langMode, json);
    }

    /** Fetch the raw JSON of the latest release (anonymous, no credentials). */
    private static String fetchLatestReleaseJson() {
        try {
            URL url = new URL("https://api.github.com/repos/848488489-ff/mcpack-deobfuscator/releases/latest");
            HttpURLConnection conn = openConn(url);
            int code = conn.getResponseCode();
            return code == 200 ? readAll(conn.getInputStream()) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Download a URL into a byte array. */
    private static byte[] downloadBytes(URL url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(120000);
        conn.setRequestProperty("Accept", "application/octet-stream");
        conn.setRequestProperty("User-Agent", "mcpack-deobfuscator/" + VERSION);
        int code = conn.getResponseCode();
        if (code != 200) {
            throw new IOException("HTTP " + code);
        }
        return readAllBytes(conn.getInputStream());
    }

    private static byte[] readAllBytes(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    /** Location of the running JAR, or null when run from classes only. */
    private static Path locateSelfJar() {
        try {
            java.net.URL loc = McpackDeobfuscator.class.getProtectionDomain()
                    .getCodeSource().getLocation();
            if ("file".equals(loc.getProtocol())) {
                Path p = Paths.get(loc.toURI());
                if (Files.isRegularFile(p)) {
                    return p;
                }
            }
        } catch (Exception ignored) {
            // fall through to null
        }
        return null;
    }

    /** Extract a string field (with JSON escape decoding) from a JSON object. */
    private static String jsonString(String json, String field) {
        String key = "\"" + field + "\":\"";
        int i = json == null ? -1 : json.indexOf(key);
        if (i < 0) {
            return null;
        }
        int start = i + key.length();
        StringBuilder sb = new StringBuilder();
        for (int j = start; j < json.length(); j++) {
            char c = json.charAt(j);
            if (c == '\\' && j + 1 < json.length()) {
                char e = json.charAt(j + 1);
                switch (e) {
                    case 'n': sb.append('\n'); j++; break;
                    case 't': sb.append('\t'); j++; break;
                    case 'r': sb.append('\r'); j++; break;
                    case 'b': sb.append('\b'); j++; break;
                    case 'f': sb.append('\f'); j++; break;
                    case 'u':
                        if (j + 5 < json.length()) {
                            try {
                                sb.append((char) Integer.parseInt(
                                        json.substring(j + 2, j + 6), 16));
                                j += 5;
                            } catch (NumberFormatException ex) {
                                sb.append(e);
                                j++;
                            }
                        } else {
                            sb.append(e);
                            j++;
                        }
                        break;
                    default: sb.append(e); j++; break;
                }
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        return null;
    }

    /**
     * Find the browser download URL of the first release asset whose name
     * contains {@code namePart}.
     */
    private static String findAssetUrl(String json, String namePart) {
        if (json == null) {
            return null;
        }
        int p = 0;
        while (true) {
            int nk = json.indexOf("\"name\":\"", p);
            if (nk < 0) {
                return null;
            }
            int ns = nk + "\"name\":\"".length();
            int ne = json.indexOf('"', ns);
            if (ne < 0) {
                return null;
            }
            String assetName = json.substring(ns, ne);
            int uk = json.indexOf("\"browser_download_url\":\"", ne);
            int nextName = json.indexOf("\"name\":\"", ne);
            if (uk >= 0 && (nextName < 0 || uk < nextName)) {
                int us = uk + "\"browser_download_url\":\"".length();
                int ue = json.indexOf('"', us);
                if (ue >= 0 && assetName.contains(namePart)) {
                    return json.substring(us, ue);
                }
            }
            p = ne;
        }
    }

    /** Exit with a clear error if the input path does not exist. */
    private static void requireInput(Path p, Lang lang) {
        if (!Files.exists(p)) {
            System.err.println(Lang.tr(lang, "cli.input.missing", p.toAbsolutePath()));
            System.exit(1);
        }
    }

    /** Open an HTTPS connection to the anonymous update-check endpoint. */
    private static HttpURLConnection openConn(URL url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "mcpack-deobfuscator/" + VERSION);
        return conn;
    }

    /**
     * Compare two semantic versions (optional leading 'v', dot-separated
     * numeric components, missing components treated as 0, non-numeric suffixes
     * on a component ignored). Returns a negative number if {@code a} is older
     * than {@code b}, 0 if equal, positive if {@code a} is newer. So
     * {@code v1.2.1} is newer than {@code v1.2}, and {@code v1.2} is not newer
     * than local {@code 1.2.1}.
     */
    private static int compareVersions(String a, String b) {
        String[] as = stripV(a).split("\\.");
        String[] bs = stripV(b).split("\\.");
        int n = Math.max(as.length, bs.length);
        for (int i = 0; i < n; i++) {
            int ai = numComponent(as, i);
            int bi = numComponent(bs, i);
            if (ai != bi) {
                return ai < bi ? -1 : 1;
            }
        }
        return 0;
    }

    /** Strip an optional leading 'v'/'V'. */
    private static String stripV(String s) {
        String t = s.trim();
        return (!t.isEmpty() && (t.charAt(0) == 'v' || t.charAt(0) == 'V')) ? t.substring(1) : t;
    }

    /** Numeric prefix of component {@code i}, or 0 if absent/non-numeric. */
    private static int numComponent(String[] parts, int i) {
        if (i >= parts.length) {
            return 0;
        }
        String p = parts[i];
        int end = 0;
        while (end < p.length() && Character.isDigit(p.charAt(end))) {
            end++;
        }
        if (end == 0) {
            return 0;
        }
        try {
            return Integer.parseInt(p.substring(0, end));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Extract the {@code tag_name} field from a GitHub API JSON response. */
    private static String parseTagName(String body) {
        if (body == null) {
            return null;
        }
        String key = "\"tag_name\":\"";
        int i = body.indexOf(key);
        if (i < 0) {
            return null;
        }
        int start = i + key.length();
        int end = body.indexOf('"', start);
        return end < 0 ? null : body.substring(start, end);
    }

    /** Read an entire stream as UTF-8 text. */
    private static String readAll(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) != -1) {
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }
}
