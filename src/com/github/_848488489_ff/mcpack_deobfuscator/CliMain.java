package com.github._848488489_ff.mcpack_deobfuscator;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Command-line front end for mcpack-deobfuscator.
 *
 * <p>Deobfuscates Minecraft resource packs (Bedrock .mcpack and Java Edition
 * .zip) protected or obfuscated by PackSquash and similar obfuscators; it also
 * provides a full integrity check and a tunable obfuscate mode, plus
 * {@code --update} / {@code --changelog} for the self-update flow.
 *
 * <p>The desktop GUI is provided by the Compose front end
 * (see {@code desktop/} and {@code ui-shared/}); the CLI is the non-interactive
 * counterpart and shares the same engine classes.
 *
 * <p>Command-line modes:
 * <pre>
 *   java -jar mcpack-deobfuscator.jar --deobfuscate &lt;in.zip|mcpack&gt; &lt;out.zip|mcpack&gt;
 *   java -jar mcpack-deobfuscator.jar --detect &lt;in.zip|mcpack&gt;
 *   java -jar mcpack-deobfuscator.jar --check &lt;in.zip|mcpack&gt; [--config &lt;cfg.json&gt;]
 *   java -jar mcpack-deobfuscator.jar --obfuscate &lt;in.zip|mcpack&gt; &lt;out.zip|mcpack&gt; [options]
 *   java -jar mcpack-deobfuscator.jar --update | --changelog | --help | --version
 * </pre>
 *
 * <p>All user-visible strings are localized (EN / ZH); source comments stay in
 * English.
 */
public final class CliMain {

    private CliMain() {
    }

    /** Tool version, read from the bundled version.json resource. */
    public static final String VERSION = loadMeta("version", "0.0.0");

    /** Project repository URL (shown in the CLI help and update flow). */
    public static final String GITHUB_URL = loadMeta("repo",
            "https://github.com/848488489-ff/mcpack-deobfuscator");

    /**
     * Read a string value from the bundled {@code /version.json} resource.
     * This keeps the version and repository URL in one place: edit version.json
     * and rebuild. The fallback is used only if the resource is missing or
     * malformed.
     */
    private static String loadMeta(String key, String fallback) {
        try (InputStream in = CliMain.class.getResourceAsStream("/version.json")) {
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
        try (InputStream in = CliMain.class.getResourceAsStream("/version.json")) {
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

    /**
     * Handle a CLI invocation. Extracts {@code --lang} and the standalone
     * {@code --cli} flag, then dispatches the remaining arguments. Returns true
     * when the invocation was a CLI command (already handled); false when the
     * caller should launch the GUI instead.
     */
    public static boolean tryCli(String[] args) throws Exception {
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
            return true;
        }
        if (wantCli) {
            // --cli given but no command: show usage instead of the GUI.
            printHelp(lang);
            return true;
        }
        return false;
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
            java.net.URL loc = CliMain.class.getProtectionDomain()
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
