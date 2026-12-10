package com.github._848488489_ff.mcpack_deobfuscator;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TabHost;
import android.widget.TextView;

import com.github.mcpackdeobfuscator.R;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Android port. Mirrors the desktop Swing GUI: a language selector on top, the
 * same three tabs (check / deobfuscate / obfuscate), the same controls, a log
 * area, and a progress/status row. Files are picked through the Storage Access
 * Framework; the engine classes are shared with the desktop build.
 */
public class MainActivity extends Activity {

    private static final int REQ_CHECK_IN = 1;
    private static final int REQ_DEOB_IN = 2;
    private static final int REQ_DEOB_OUT = 3;
    private static final int REQ_OBF_IN = 4;
    private static final int REQ_OBF_OUT = 5;

    private Lang lang = Lang.AUTO;
    private TabHost tabHost;
    private TextView statusLabel;
    private ProgressBar progressBar;
    private String version = "1.3.0";

    // Check tab.
    private TextView checkPath;
    private TextView checkLog;
    private Uri checkInputUri;
    // Deobfuscate tab.
    private TextView deobPath;
    private TextView deobOutPath;
    private TextView deobLog;
    private Uri deobInputUri;
    private Uri deobOutputUri;
    private String deobFinalName;
    private boolean deobTmpRenamed;
    // Obfuscate tab.
    private TextView obfPath;
    private TextView obfOutPath;
    private Spinner obfNameMode;
    private SeekBar obfPercent;
    private TextView obfPercentVal;
    private SeekBar obfFakeDir;
    private TextView obfFakeDirVal;
    private CheckBox obfFakeEocd;
    private CheckBox obfCrc;
    private CheckBox obfSizes;
    private CheckBox obfPng;
    private CheckBox obfOgg;
    private CheckBox obfJson;
    private EditText obfSeed;
    private EditText obfWhitelist;
    private TextView obfLog;
    private Uri obfInputUri;
    private Uri obfOutputUri;
    private String obfFinalName;
    private boolean obfTmpRenamed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Lang.override("English", loadProps("messages_English.properties"));
        Lang.override("Chinese", loadProps("messages_Chinese.properties"));
        version = readVersion();
        render();
        handleIntent(getIntent());
    }

    /**
     * Receive a file delivered by "open with" (ACTION_VIEW / ACTION_SEND):
     * put it into the deobfuscate tab as the input archive.
     */
    private void handleIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        Uri uri = intent.getData();
        if (uri == null && intent.hasExtra(Intent.EXTRA_STREAM)) {
            Object s = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (s instanceof Uri) {
                uri = (Uri) s;
            }
        }
        if (uri != null) {
            deobInputUri = uri;
            deobPath.setText(displayName(uri));
            if (tabHost != null) {
                tabHost.setCurrentTab(1);
            }
            append(deobLog, tr("input.label") + ": " + displayName(uri));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private String tr(String key) {
        return Lang.tr(lang, key);
    }

    private String tr(String key, Object... args) {
        return Lang.tr(lang, key, args);
    }

    /** (Re)build the whole screen and re-apply localized strings. */
    private void render() {
        setTitle(tr("app.title"));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (10 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        // Top: language selector (same as the desktop GUI).
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(0, 0, 0, pad / 2);
        top.addView(label("lang.label"));
        Spinner langSpinner = new Spinner(this);
        final ArrayAdapter<String> langAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"Auto", "English", "Chinese"});
        langAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        langSpinner.setAdapter(langAdapter);
        langSpinner.setSelection(lang == Lang.ZH ? 2 : (lang == Lang.EN ? 1 : 0));
        langSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) {
                Lang next = pos == 2 ? Lang.ZH : (pos == 1 ? Lang.EN : Lang.AUTO);
                if (next != lang) {
                    lang = next;
                    render();
                }
            }
            public void onNothingSelected(android.widget.AdapterView<?> p) {
            }
        });
        top.addView(langSpinner);
        root.addView(top);

        // Tabs (same three as the desktop GUI). The TabHost needs a real
        // TabWidget + tabcontent FrameLayout, so inflate the layout instead of
        // constructing a bare TabHost (setup() would throw without them).
        tabHost = (TabHost) getLayoutInflater().inflate(R.layout.activity_main, null);
        tabHost.setup();
        tabHost.addTab(tabHost.newTabSpec("check").setIndicator(tr("tab.check"))
                .setContent(tabFactory(0)));
        tabHost.addTab(tabHost.newTabSpec("deob").setIndicator(tr("tab.deobfuscate"))
                .setContent(tabFactory(1)));
        tabHost.addTab(tabHost.newTabSpec("obf").setIndicator(tr("tab.obfuscate"))
                .setContent(tabFactory(2)));
        root.addView(tabHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom: progress + status.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, pad / 2, 0, 0);
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        bottom.addView(progressBar, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statusLabel = label("status.ready");
        bottom.addView(statusLabel);
        root.addView(bottom);

        setContentView(root);
    }

    private TabHost.TabContentFactory tabFactory(final int which) {
        return new TabHost.TabContentFactory() {
            public View createTabContent(String tag) {
                if (which == 0) {
                    return buildCheckTab();
                } else if (which == 1) {
                    return buildDeobTab();
                }
                return buildObfTab();
            }
        };
    }

    // ------------------------------------------------------------ helpers

    private TextView label(String key) {
        TextView t = new TextView(this);
        t.setText(tr(key));
        t.setTextSize(14);
        return t;
    }

    private Button button(String key, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(tr(key));
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        return b;
    }

    private TextView pathView() {
        TextView t = new TextView(this);
        t.setTextSize(13);
        t.setSingleLine(true);
        return t;
    }

    private LinearLayout row(View... views) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        int gap = (int) (6 * getResources().getDisplayMetrics().density);
        for (View v : views) {
            r.addView(v, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (v instanceof Button) {
                r.getChildAt(r.getChildCount() - 1).getLayoutParams().width =
                        ViewGroup.LayoutParams.WRAP_CONTENT;
            }
        }
        r.setPadding(0, gap / 2, 0, gap / 2);
        return r;
    }

    private ScrollView logBox(final TextView log) {
        log.setTextSize(12);
        log.setTypeface(android.graphics.Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        ScrollView sv = new ScrollView(this);
        sv.addView(log);
        return sv;
    }

    private void append(final TextView log, final String line) {
        runOnUiThread(new Runnable() {
            public void run() {
                log.append(line + "\n");
                if (log.getParent() instanceof ScrollView) {
                    ((ScrollView) log.getParent()).fullScroll(View.FOCUS_DOWN);
                }
            }
        });
    }

    private void setStatus(final String text) {
        runOnUiThread(new Runnable() {
            public void run() {
                statusLabel.setText(text);
            }
        });
    }

    private void setProgressVal(final int p) {
        runOnUiThread(new Runnable() {
            public void run() {
                progressBar.setProgress(p);
            }
        });
    }

    // ------------------------------------------------------------ tabs

    private View buildCheckTab() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        checkPath = pathView();
        checkLog = new TextView(this);
        root.addView(row(label("input.label"), checkPath, button("browse",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        openDoc(REQ_CHECK_IN);
                    }
                })));
        root.addView(logBox(checkLog), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(button("check.btn", new View.OnClickListener() {
            public void onClick(View v) {
                startCheck();
            }
        }));
        return root;
    }

    private View buildDeobTab() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        deobPath = pathView();
        deobOutPath = pathView();
        deobLog = new TextView(this);
        root.addView(row(label("input.label"), deobPath, button("browse",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        openDoc(REQ_DEOB_IN);
                    }
                })));
        root.addView(row(label("output.label"), deobOutPath, button("browse",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        createDoc(REQ_DEOB_OUT, "deobfuscated.zip");
                    }
                })));
        root.addView(logBox(deobLog), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(button("deobfuscate", new View.OnClickListener() {
            public void onClick(View v) {
                startDeobfuscate();
            }
        }));
        return root;
    }

    private View buildObfTab() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        obfPath = pathView();
        obfOutPath = pathView();
        obfLog = new TextView(this);

        root.addView(row(label("input.label"), obfPath, button("browse",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        openDoc(REQ_OBF_IN);
                    }
                })));
        root.addView(row(label("output.label"), obfOutPath, button("browse",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        createDoc(REQ_OBF_OUT, "obfuscated.zip");
                    }
                })));

        // Name mode.
        obfNameMode = new Spinner(this);
        final ArrayAdapter<String> nameAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, new String[]{"none", "upper", "digit", "random"});
        nameAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        obfNameMode.setAdapter(nameAdapter);
        obfNameMode.setSelection(1); // upper
        root.addView(row(label("namemode.label"), obfNameMode));

        // Percent.
        obfPercent = new SeekBar(this);
        obfPercent.setMax(100);
        obfPercent.setProgress(100);
        obfPercentVal = new TextView(this);
        obfPercentVal.setText("100%");
        obfPercent.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean f) {
                obfPercentVal.setText(v + "%");
            }
            public void onStartTrackingTouch(SeekBar s) {
            }
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        root.addView(row(label("percent.label"), obfPercent, obfPercentVal));

        // Options.
        LinearLayout opts = new LinearLayout(this);
        opts.setOrientation(LinearLayout.VERTICAL);
        obfFakeEocd = chk("fakeeocd");
        obfCrc = chk("crc");
        obfSizes = chk("sizes");
        obfSizes.setChecked(true);
        obfPng = chk("content.png");
        obfOgg = chk("content.ogg");
        obfJson = chk("content.json");
        opts.addView(obfFakeEocd);
        opts.addView(obfCrc);
        opts.addView(obfSizes);
        opts.addView(obfPng);
        opts.addView(obfOgg);
        opts.addView(obfJson);
        root.addView(opts);

        // Seed.
        obfSeed = new EditText(this);
        obfSeed.setText("24237");
        root.addView(row(label("seed.label"), obfSeed));

        // Fake directory percentage.
        obfFakeDir = new SeekBar(this);
        obfFakeDir.setMax(100);
        obfFakeDir.setProgress(0);
        obfFakeDirVal = new TextView(this);
        obfFakeDirVal.setText("0%");
        obfFakeDir.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean f) {
                obfFakeDirVal.setText(v + "%");
            }
            public void onStartTrackingTouch(SeekBar s) {
            }
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        root.addView(row(label("fakedir.label"), obfFakeDir, obfFakeDirVal));

        // Whitelist (comma / newline separated entry names or path prefixes).
        obfWhitelist = new EditText(this);
        root.addView(row(label("whitelist.label"), obfWhitelist));

        root.addView(logBox(obfLog), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(button("obfuscate", new View.OnClickListener() {
            public void onClick(View v) {
                startObfuscate();
            }
        }));
        return root;
    }

    private CheckBox chk(String key) {
        CheckBox c = new CheckBox(this);
        c.setText(tr(key));
        c.setAllCaps(false);
        return c;
    }

    // ------------------------------------------------------------ actions

    private void openDoc(int requestCode) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, requestCode);
    }

    private void createDoc(int requestCode, String name) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        i.putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        switch (requestCode) {
            case REQ_CHECK_IN:
                checkInputUri = uri;
                checkPath.setText(displayName(uri));
                break;
            case REQ_DEOB_IN:
                deobInputUri = uri;
                deobPath.setText(displayName(uri));
                break;
            case REQ_DEOB_OUT:
                deobFinalName = displayName(uri);
                Uri deobTmp = renameToTmp(uri, deobFinalName);
                if (deobTmp != null) {
                    deobOutputUri = deobTmp;
                    deobTmpRenamed = true;
                    deobOutPath.setText(deobFinalName + ".tmp");
                } else {
                    deobOutputUri = uri;
                    deobTmpRenamed = false;
                    deobOutPath.setText(deobFinalName);
                }
                break;
            case REQ_OBF_IN:
                obfInputUri = uri;
                obfPath.setText(displayName(uri));
                break;
            case REQ_OBF_OUT:
                obfFinalName = displayName(uri);
                Uri obfTmp = renameToTmp(uri, obfFinalName);
                if (obfTmp != null) {
                    obfOutputUri = obfTmp;
                    obfTmpRenamed = true;
                    obfOutPath.setText(obfFinalName + ".tmp");
                } else {
                    obfOutputUri = uri;
                    obfTmpRenamed = false;
                    obfOutPath.setText(obfFinalName);
                }
                break;
        }
    }

    private String displayName(Uri uri) {
        String name = uri.getLastPathSegment();
        return name == null ? uri.toString() : name;
    }

    /** Rename the freshly created output document to "&lt;name&gt;.tmp" (in-progress marker). */
    private Uri renameToTmp(Uri uri, String name) {
        return renameDocument(uri, name + ".tmp");
    }

    /** Rename a SAF document; returns null when the provider does not support it. */
    private Uri renameDocument(Uri uri, String newName) {
        try {
            return DocumentsContract.renameDocument(getContentResolver(), uri, newName);
        } catch (Exception e) {
            return null;
        }
    }

    private void startCheck() {
        if (checkInputUri == null) {
            append(checkLog, tr("error.paths"));
            return;
        }
        final Uri uri = checkInputUri;
        new Thread(new Runnable() {
            public void run() {
                try {
                    Path in = copyToCache(uri, "check");
                    CheckEngine.CheckResult r = CheckEngine.check(in, lang,
                            CheckOptions.defaults());
                    append(checkLog, tr("check.header"));
                    append(checkLog, tr("check.done", r.entryCount));
                    if (r.details.isEmpty()) {
                        append(checkLog, "  " + tr("detect.none"));
                    } else {
                        for (String d : r.details) {
                            append(checkLog, "  " + d);
                        }
                    }
                    append(checkLog, tr("check.verdict.header") + " " + tr(r.verdictKey));
                    setStatus(tr(r.verdictKey));
                } catch (Exception e) {
                    append(checkLog, tr("error.open") + ": " + e.getMessage());
                    setStatus(tr("status.error"));
                }
            }
        }).start();
    }

    private void startDeobfuscate() {
        if (deobInputUri == null || deobOutputUri == null) {
            append(deobLog, tr("error.paths"));
            return;
        }
        final Uri inUri = deobInputUri;
        final Uri outUri = deobOutputUri;
        final String finalName = deobFinalName;
        final boolean tmpRenamed = deobTmpRenamed;
        new Thread(new Runnable() {
            public void run() {
                try {
                    Path in = copyToCache(inUri, "deob_in");
                    String ext = displayName(inUri).toLowerCase().endsWith(".mcpack")
                            ? ".mcpack" : ".zip";
                    Path out = Paths.get(getCacheDir().getAbsolutePath(),
                            "deob_out" + System.nanoTime() + ext);
                    append(deobLog, tr("detect.header"));
                    try {
                        List<String> findings = DeobfuscateEngine.detect(in, lang);
                        if (findings.isEmpty()) {
                            append(deobLog, "  " + tr("detect.none"));
                        } else {
                            for (String f : findings) {
                                append(deobLog, "  [!] " + f);
                            }
                        }
                    } catch (Exception ex) {
                        append(deobLog, "  " + tr("error.open") + ": " + ex.getMessage());
                    }
                    append(deobLog, tr("deobfuscate.header"));
                    DeobfuscateEngine.Result r = DeobfuscateEngine.deobfuscate(in, out,
                            new DeobfuscateEngine.Progress() {
                                public void update(int done, int total) {
                                    setProgressVal(total > 0 ? (int) (done * 100L / total) : 0);
                                }
                            });
                    try (OutputStream os = getContentResolver().openOutputStream(outUri);
                         InputStream is = Files.newInputStream(out)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = is.read(buf)) != -1) {
                            os.write(buf, 0, n);
                        }
                    }
                    // Finalize the atomic output: rename ".tmp" back to the
                    // chosen name now that the content is complete.
                    if (tmpRenamed) {
                        Uri fin = renameDocument(outUri, finalName);
                        if (fin != null) {
                            deobOutputUri = fin;
                            deobTmpRenamed = false;
                        }
                    }
                    append(deobLog, tr("deobfuscate.done", r.ok, r.skipped, r.fakeDirs, r.bytes));
                    append(deobLog, tr("deobfuscate.content",
                            r.pngFixed, r.oggFixed, r.jsonPrettified, r.nbtChecked, r.nbtBad));
                    if (!r.warnings.isEmpty()) {
                        append(deobLog, tr("warnings.header"));
                        for (String w : r.warnings) {
                            append(deobLog, "  ! " + w);
                        }
                    }
                    append(deobLog, tr("status.done", outUri));
                    setStatus(tr("status.done.short"));
                    setProgressVal(100);
                } catch (Exception e) {
                    append(deobLog, tr("error.open") + ": " + e.getMessage());
                    setStatus(tr("status.error"));
                }
            }
        }).start();
    }

    private void startObfuscate() {
        if (obfInputUri == null || obfOutputUri == null) {
            append(obfLog, tr("error.paths"));
            return;
        }
        final Uri inUri = obfInputUri;
        final Uri outUri = obfOutputUri;
        final String finalName = obfFinalName;
        final boolean tmpRenamed = obfTmpRenamed;
        new Thread(new Runnable() {
            public void run() {
                try {
                    Path in = copyToCache(inUri, "obf_in");
                    String ext = displayName(inUri).toLowerCase().endsWith(".mcpack")
                            ? ".mcpack" : ".zip";
                    Path out = Paths.get(getCacheDir().getAbsolutePath(),
                            "obf_out" + System.nanoTime() + ext);
                    ObfuscateEngine.ObfuscateOptions o = readObfOptions();
                    ObfuscateEngine.ObfuscateResult r = ObfuscateEngine.obfuscate(in, out, o);
                    try (OutputStream os = getContentResolver().openOutputStream(outUri);
                         InputStream is = Files.newInputStream(out)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = is.read(buf)) != -1) {
                            os.write(buf, 0, n);
                        }
                    }
                    // Finalize the atomic output: rename ".tmp" back to the
                    // chosen name now that the content is complete.
                    if (tmpRenamed) {
                        Uri fin = renameDocument(outUri, finalName);
                        if (fin != null) {
                            obfOutputUri = fin;
                            obfTmpRenamed = false;
                        }
                    }
                    append(obfLog, tr("obfuscate.done", r.entries, r.modified, r.bytes));
                    if (o.anyContent()) {
                        append(obfLog, tr("obfuscate.content",
                                r.pngObfuscated, r.oggObfuscated, r.jsonMinified));
                    }
                    if (!r.missingWhitelist.isEmpty()) {
                        append(obfLog, tr("warnings.header"));
                        for (String w : r.missingWhitelist) {
                            append(obfLog, "  ! " + w);
                        }
                    }
                    setStatus(tr("status.done.short"));
                } catch (Exception e) {
                    append(obfLog, tr("error.open") + ": " + e.getMessage());
                    setStatus(tr("status.error"));
                }
            }
        }).start();
    }

    private ObfuscateEngine.ObfuscateOptions readObfOptions() {
        ObfuscateEngine.ObfuscateOptions o = new ObfuscateEngine.ObfuscateOptions();
        int mode = obfNameMode.getSelectedItemPosition();
        o.nameMode = mode == 0 ? ObfuscateEngine.ObfuscateOptions.NameMode.NONE
                : mode == 2 ? ObfuscateEngine.ObfuscateOptions.NameMode.DIGIT
                : mode == 3 ? ObfuscateEngine.ObfuscateOptions.NameMode.RANDOM
                : ObfuscateEngine.ObfuscateOptions.NameMode.UPPER;
        o.namePercent = obfPercent.getProgress();
        o.fakeDirPercent = obfFakeDir.getProgress();
        o.fakeEocd = obfFakeEocd.isChecked();
        o.perturbCrc = obfCrc.isChecked();
        o.perturbSizes = obfSizes.isChecked();
        o.obfuscatePng = obfPng.isChecked();
        o.obfuscateOgg = obfOgg.isChecked();
        o.obfuscateJson = obfJson.isChecked();
        try {
            o.seed = parseSeed(obfSeed.getText().toString());
        } catch (NumberFormatException ex) {
            o.seed = 0x5EEDL;
        }
        o.whitelist.clear();
        for (String item : obfWhitelist.getText().toString().split("[,;\\n]")) {
            String t = item.trim();
            if (!t.isEmpty()) {
                o.whitelist.add(t);
            }
        }
        return o;
    }

    private static long parseSeed(String s) {
        String t = s.trim();
        if (t.isEmpty()) {
            throw new NumberFormatException("empty");
        }
        boolean hex = false;
        if (t.startsWith("0x") || t.startsWith("0X")) {
            hex = true;
            t = t.substring(2);
        }
        return Long.parseUnsignedLong(t, hex ? 16 : 10);
    }

    // ------------------------------------------------------------ about menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, 1, 0, tr("menu.about"));
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == 1) {
            showAbout();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showAbout() {
        String name = tr("app.title");
        String desc = readDesc();
        String msg = name + " v" + version + "\n\n"
                + (desc.isEmpty() ? "" : desc + "\n\n")
                + tr("menu.about") + "\n"
                + "https://github.com/848488489-ff/mcpack-deobfuscator";
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setMessage(msg)
                .setPositiveButton(tr("about.checkUpdate"),
                        new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int w) {
                                checkUpdateAbout();
                            }
                        })
                .setNegativeButton(tr("about.close"), null)
                .show();
    }

    private void checkUpdateAbout() {
        new Thread(new Runnable() {
            public void run() {
                String msg;
                try {
                    URL url = new URL("https://api.github.com/repos/848488489-ff/mcpack-deobfuscator/releases/latest");
                    HttpURLConnection c = (HttpURLConnection) url.openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setRequestProperty("User-Agent", "mcpack-deobfuscator/" + version);
                    String body = c.getResponseCode() == 200 ? readString(c.getInputStream()) : null;
                    String latest = body == null ? null : jsonField(body, "tag_name");
                    if (latest == null) {
                        msg = tr("about.update.failed");
                    } else if (compareVersions(latest, version) > 0) {
                        msg = tr("about.update.new", latest, "https://github.com/848488489-ff/mcpack-deobfuscator/releases/latest");
                    } else {
                        msg = tr("about.update.latest", version);
                    }
                } catch (Exception e) {
                    msg = tr("about.update.failed");
                }
                final String fmsg = msg;
                runOnUiThread(new Runnable() {
                    public void run() {
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(tr("about.update.title"))
                                .setMessage(fmsg)
                                .setPositiveButton(tr("about.close"), null)
                                .show();
                    }
                });
            }
        }).start();
    }

    // ------------------------------------------------------------ helpers

    private Path copyToCache(Uri uri, String tag) throws Exception {
        Path target = Paths.get(getCacheDir().getAbsolutePath(),
                "mcpack_" + tag + "_" + System.nanoTime());
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    private Properties loadProps(String asset) {
        Properties p = new Properties();
        try (InputStream in = getAssets().open(asset)) {
            p.load(in);
        } catch (Exception e) {
            // keep empty; Lang falls back to the key itself
        }
        return p;
    }

    private String readVersion() {
        String json = readAsset("version.json");
        String v = jsonField(json, "version");
        return v == null ? version : v;
    }

    private String readDesc() {
        boolean zh = Lang.resolve(lang) == Lang.ZH;
        String json = readAsset("version.json");
        String v = jsonField(json, zh ? "description_Chinese" : "description");
        return v == null ? "" : v;
    }

    private String readAsset(String asset) {
        try (InputStream in = getAssets().open(asset)) {
            return new String(readAll(in), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static String jsonField(String json, String field) {
        String key = "\"" + field + "\":\"";
        int i = json == null ? -1 : json.indexOf(key);
        if (i < 0) {
            return null;
        }
        int s = i + key.length();
        int e = json.indexOf('"', s);
        return (e < 0) ? null : json.substring(s, e);
    }

    private static String readString(InputStream in) throws Exception {
        return new String(readAll(in), StandardCharsets.UTF_8);
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static int compareVersions(String a, String b) {
        String[] as = stripV(a).split("\\.");
        String[] bs = stripV(b).split("\\.");
        int n = Math.max(as.length, bs.length);
        for (int i = 0; i < n; i++) {
            int ai = num(as, i);
            int bi = num(bs, i);
            if (ai != bi) {
                return ai < bi ? -1 : 1;
            }
        }
        return 0;
    }

    private static String stripV(String s) {
        String t = s.trim();
        return (!t.isEmpty() && (t.charAt(0) == 'v' || t.charAt(0) == 'V')) ? t.substring(1) : t;
    }

    private static int num(String[] parts, int i) {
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
}
