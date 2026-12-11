package com.github._848488489_ff.mcpack_deobfuscator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Root Compose UI shared by the desktop and Android front ends. Mirrors the
 * desktop tool layout: a language selector, the same three tabs
 * (check / deobfuscate / obfuscate), per-tab logs, and a progress/status row.
 * All text is localized through [Lang]; the engine classes are shared.
 */
@Composable
fun App(platform: Platform) {
    MaterialTheme {
        var lang by remember { mutableStateOf(Lang.AUTO) }
        var tab by remember { mutableIntStateOf(0) }
        var aboutOpen by remember { mutableStateOf(false) }

        fun tr(key: String): String = Lang.tr(lang, key)
        fun trf(key: String, vararg args: Any): String =
            String.format(Lang.tr(lang, key), *args)

        // State lives at the root so tab switches keep the inputs and logs.
        val checkIn = remember { mutableStateOf<FileRef?>(null) }
        val checkLog = remember { mutableStateListOf<String>() }
        val deobIn = remember { mutableStateOf<FileRef?>(null) }
        val deobOut = remember { mutableStateOf<FileRef?>(null) }
        val deobLog = remember { mutableStateListOf<String>() }
        val obfIn = remember { mutableStateOf<FileRef?>(null) }
        val obfOut = remember { mutableStateOf<FileRef?>(null) }
        val obfLog = remember { mutableStateListOf<String>() }

        // Obfuscate options.
        val nameMode = remember { mutableIntStateOf(1) } // UPPER
        val percent = remember { mutableIntStateOf(100) }
        val fakeDir = remember { mutableIntStateOf(0) }
        val fakeEocd = remember { mutableStateOf(false) }
        val perturbCrc = remember { mutableStateOf(false) }
        val perturbSizes = remember { mutableStateOf(true) }
        val obfPng = remember { mutableStateOf(false) }
        val obfOgg = remember { mutableStateOf(false) }
        val obfJson = remember { mutableStateOf(false) }
        val seedText = remember { mutableStateOf("24237") }
        val whitelistText = remember { mutableStateOf("") }

        val progress = remember { mutableIntStateOf(0) }
        val status = remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()

        fun busy(b: Boolean) {
            if (!b) progress.intValue = 0
        }

        Scaffold(
            topBar = {
                Column(
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        .statusBarsPadding(),
                ) {
                    // Title on its own line so long/localized titles never get
                    // truncated or squeezed by the language/About controls;
                    // the same layout is used on desktop and Android.
                    Text(
                        tr("app.title"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("lang.label"), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(6.dp))
                        LangSelector(lang) { lang = it }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { aboutOpen = true }) { Text(tr("menu.about")) }
                    }
                    TabRow(selectedTabIndex = tab) {
                        Tab(selected = tab == 0, onClick = { tab = 0 },
                            text = { Text(tr("tab.check")) })
                        Tab(selected = tab == 1, onClick = { tab = 1 },
                            text = { Text(tr("tab.deobfuscate")) })
                        Tab(selected = tab == 2, onClick = { tab = 2 },
                            text = { Text(tr("tab.obfuscate")) })
                    }
                }
            },
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                when (tab) {
                    0 -> CheckPanel(
                        tr = ::tr, trf = ::trf, platform = platform,
                        scope = scope, input = checkIn, log = checkLog,
                        lang = { lang }, busy = ::busy, progress = progress,
                        status = status,
                    )
                    1 -> DeobfuscatePanel(
                        tr = ::tr, trf = ::trf, platform = platform,
                        scope = scope, input = deobIn, output = deobOut,
                        log = deobLog, lang = { lang }, busy = ::busy,
                        progress = progress, status = status,
                    )
                    2 -> ObfuscatePanel(
                        tr = ::tr, trf = ::trf, platform = platform,
                        scope = scope, input = obfIn, output = obfOut,
                        log = obfLog, lang = { lang }, busy = ::busy,
                        progress = progress, status = status,
                        nameMode = nameMode, percent = percent,
                        fakeDir = fakeDir, fakeEocd = fakeEocd,
                        perturbCrc = perturbCrc, perturbSizes = perturbSizes,
                        obfPng = obfPng, obfOgg = obfOgg, obfJson = obfJson,
                        seedText = seedText, whitelistText = whitelistText,
                    )
                }
                StatusBar(progress.intValue, status.value)
            }
        }

        if (aboutOpen) {
            val version = remember { platform.version() }
            val about = remember(lang) { platform.aboutText(lang) }
            AboutDialog(
                lang = lang,
                version = version,
                about = about,
                onDismiss = { aboutOpen = false },
            )
        }
    }
}

@Composable
private fun LangSelector(lang: Lang, onSelect: (Lang) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(nativeName(lang)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (l in listOf(Lang.AUTO, Lang.EN, Lang.ZH)) {
                DropdownMenuItem(
                    text = { Text(nativeName(l)) },
                    onClick = { onSelect(l); open = false },
                )
            }
        }
    }
}

private fun nativeName(lang: Lang): String = when (lang) {
    Lang.AUTO -> "Auto"
    Lang.EN -> "English"
    Lang.ZH -> "Chinese"
    else -> lang.name
}

// ------------------------------------------------------------------ Check

@Composable
private fun CheckPanel(
    tr: (String) -> String,
    trf: (String, Array<out Any>) -> String,
    platform: Platform,
    scope: kotlinx.coroutines.CoroutineScope,
    input: androidx.compose.runtime.MutableState<FileRef?>,
    log: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    lang: () -> Lang,
    busy: (Boolean) -> Unit,
    progress: androidx.compose.runtime.MutableIntState,
    status: androidx.compose.runtime.MutableState<String>,
) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("input.label"))
            Spacer(Modifier.width(6.dp))
            Text(
                input.value?.let { platform.displayName(it) } ?: "",
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            OutlinedButton(onClick = {
                scope.launch {
                    val f = platform.pickInput()
                    if (f != null) input.value = f
                }
            }) { Text(tr("browse")) }
        }
        Spacer(Modifier.height(8.dp))
        LogArea(log, Modifier.weight(1f))
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val f = input.value ?: run { log.add(tr("error.paths")); return@Button }
                scope.launch {
                    busy(true)
                    try {
                        val res = withContext(Dispatchers.IO) {
                            CheckEngine.check(platform.toInputPath(f), lang(), CheckOptions.defaults())
                        }
                        log.add(tr("check.header"))
                        log.add(trf("check.done", arrayOf<Any>(res.entryCount)))
                        if (res.details.isEmpty()) {
                            log.add("  " + tr("detect.none"))
                        } else {
                            for (d in res.details) log.add("  " + d)
                        }
                        log.add(tr("check.verdict.header") + " " + tr(res.verdictKey))
                        status.value = tr(res.verdictKey)
                    } catch (e: Exception) {
                        log.add(tr("error.open") + ": " + e.message)
                        status.value = tr("status.error")
                    } finally {
                        busy(false)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("check.btn")) }
    }
}

// ---------------------------------------------------------- Deobfuscate

@Composable
private fun DeobfuscatePanel(
    tr: (String) -> String,
    trf: (String, Array<out Any>) -> String,
    platform: Platform,
    scope: kotlinx.coroutines.CoroutineScope,
    input: androidx.compose.runtime.MutableState<FileRef?>,
    output: androidx.compose.runtime.MutableState<FileRef?>,
    log: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    lang: () -> Lang,
    busy: (Boolean) -> Unit,
    progress: androidx.compose.runtime.MutableIntState,
    status: androidx.compose.runtime.MutableState<String>,
) {
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        PathRow(tr("input.label"), input, platform, scope) {
            platform.pickInput()
        }
        Spacer(Modifier.height(4.dp))
        PathRow(tr("output.label"), output, platform, scope) {
            platform.pickOutput("deobfuscated.zip")
        }
        Spacer(Modifier.height(8.dp))
        LogArea(log, Modifier.weight(1f))
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val inF = input.value ?: run { log.add(tr("error.paths")); return@Button }
                val outF = output.value ?: run { log.add(tr("error.paths")); return@Button }
                val p = platform
                scope.launch {
                    busy(true)
                    try {
                        val inPath = p.toInputPath(inF)
                        val ext = if (p.displayName(inF).lowercase().endsWith(".mcpack")) ".mcpack" else ".zip"
                        val outPath = p.toOutputPath(outF, ext)
                        log.add(tr("detect.header"))
                        try {
                            val findings = withContext(Dispatchers.IO) {
                                DeobfuscateEngine.detect(inPath, lang())
                            }
                            if (findings.isEmpty()) {
                                log.add("  " + tr("detect.none"))
                            } else {
                                for (f in findings) log.add("  [!] " + f)
                            }
                        } catch (ex: Exception) {
                            log.add("  " + tr("error.open") + ": " + ex.message)
                        }
                        log.add(tr("deobfuscate.header"))
                        val r = withContext(Dispatchers.IO) {
                            DeobfuscateEngine.deobfuscate(inPath, outPath,
                                object : DeobfuscateEngine.Progress {
                                    override fun update(done: Int, total: Int) {
                                        progress.intValue = if (total > 0) done * 100 / total else 0
                                    }
                                })
                        }
                        p.publishOutput(outF, outPath)
                        log.add(trf("deobfuscate.done", arrayOf<Any>(r.ok, r.skipped, r.fakeDirs, r.bytes)))
                        log.add(trf("deobfuscate.content", arrayOf<Any>(
                            r.pngFixed, r.oggFixed, r.jsonPrettified, r.nbtChecked, r.nbtBad)))
                        if (!r.warnings.isEmpty()) {
                            log.add(tr("warnings.header"))
                            for (w in r.warnings) log.add("  ! " + w)
                        }
                        log.add(trf("status.done", arrayOf<Any>(p.displayName(outF))))
                        status.value = tr("status.done.short")
                        progress.intValue = 100
                    } catch (e: Exception) {
                        log.add(tr("error.open") + ": " + e.message)
                        status.value = tr("status.error")
                    } finally {
                        busy(false)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("deobfuscate")) }
    }
}

// ------------------------------------------------------------ Obfuscate

@Composable
private fun ObfuscatePanel(
    tr: (String) -> String,
    trf: (String, Array<out Any>) -> String,
    platform: Platform,
    scope: kotlinx.coroutines.CoroutineScope,
    input: androidx.compose.runtime.MutableState<FileRef?>,
    output: androidx.compose.runtime.MutableState<FileRef?>,
    log: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    lang: () -> Lang,
    busy: (Boolean) -> Unit,
    progress: androidx.compose.runtime.MutableIntState,
    status: androidx.compose.runtime.MutableState<String>,
    nameMode: androidx.compose.runtime.MutableIntState,
    percent: androidx.compose.runtime.MutableIntState,
    fakeDir: androidx.compose.runtime.MutableIntState,
    fakeEocd: androidx.compose.runtime.MutableState<Boolean>,
    perturbCrc: androidx.compose.runtime.MutableState<Boolean>,
    perturbSizes: androidx.compose.runtime.MutableState<Boolean>,
    obfPng: androidx.compose.runtime.MutableState<Boolean>,
    obfOgg: androidx.compose.runtime.MutableState<Boolean>,
    obfJson: androidx.compose.runtime.MutableState<Boolean>,
    seedText: androidx.compose.runtime.MutableState<String>,
    whitelistText: androidx.compose.runtime.MutableState<String>,
) {
    Column(
        Modifier.fillMaxSize().padding(12.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        PathRow(tr("input.label"), input, platform, scope) { platform.pickInput() }
        Spacer(Modifier.height(4.dp))
        PathRow(tr("output.label"), output, platform, scope) { platform.pickOutput("obfuscated.zip") }
        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("namemode.label"))
            Spacer(Modifier.width(8.dp))
            NameModeSelector(nameMode.intValue) { nameMode.intValue = it }
        }
        Spacer(Modifier.height(8.dp))
        LabeledSlider(tr("percent.label"), percent.intValue, { percent.intValue = it })
        Spacer(Modifier.height(8.dp))

        CheckRow(tr("fakeeocd"), fakeEocd.value) { fakeEocd.value = it }
        CheckRow(tr("crc"), perturbCrc.value) { perturbCrc.value = it }
        CheckRow(tr("sizes"), perturbSizes.value) { perturbSizes.value = it }
        CheckRow(tr("content.png"), obfPng.value) { obfPng.value = it }
        CheckRow(tr("content.ogg"), obfOgg.value) { obfOgg.value = it }
        CheckRow(tr("content.json"), obfJson.value) { obfJson.value = it }

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = seedText.value,
            onValueChange = { seedText.value = it },
            label = { Text(tr("seed.label")) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        LabeledSlider(tr("fakedir.label"), fakeDir.intValue, { fakeDir.intValue = it })
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = whitelistText.value,
            onValueChange = { whitelistText.value = it },
            label = { Text(tr("whitelist.label")) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))

        LogArea(log, Modifier.height(200.dp))
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val inF = input.value ?: run { log.add(tr("error.paths")); return@Button }
                val outF = output.value ?: run { log.add(tr("error.paths")); return@Button }
                val p = platform
                scope.launch {
                    busy(true)
                    try {
                        val inPath = p.toInputPath(inF)
                        val ext = if (p.displayName(inF).lowercase().endsWith(".mcpack")) ".mcpack" else ".zip"
                        val outPath = p.toOutputPath(outF, ext)
                        val opts = buildOptions(
                            nameMode.intValue, percent.intValue, fakeDir.intValue,
                            fakeEocd.value, perturbCrc.value, perturbSizes.value,
                            obfPng.value, obfOgg.value, obfJson.value,
                            seedText.value, whitelistText.value, log, tr,
                        )
                        log.add(tr("obfuscate.header"))
                        log.add("  " + trf("obfuscate.params", arrayOf<Any>(
                            opts.nameMode, opts.namePercent, opts.fakeDirPercent,
                            opts.fakeEocd, opts.perturbCrc, opts.perturbSizes, opts.seed)))
                        val r = withContext(Dispatchers.IO) {
                            ObfuscateEngine.obfuscate(inPath, outPath, opts)
                        }
                        p.publishOutput(outF, outPath)
                        log.add(trf("obfuscate.done", arrayOf<Any>(r.entries, r.modified, r.bytes)))
                        if (opts.anyContent()) {
                            log.add(trf("obfuscate.content", arrayOf<Any>(
                                r.pngObfuscated, r.oggObfuscated, r.jsonMinified)))
                        }
                        if (!r.missingWhitelist.isEmpty()) {
                            log.add(tr("warnings.header"))
                            for (w in r.missingWhitelist) log.add("  ! " + w)
                        }
                        status.value = tr("status.done.short")
                    } catch (e: Exception) {
                        log.add(tr("error.open") + ": " + e.message)
                        status.value = tr("status.error")
                    } finally {
                        busy(false)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("obfuscate")) }
    }
}

private fun buildOptions(
    nameMode: Int, percent: Int, fakeDir: Int,
    fakeEocd: Boolean, perturbCrc: Boolean, perturbSizes: Boolean,
    obfPng: Boolean, obfOgg: Boolean, obfJson: Boolean,
    seedText: String, whitelistText: String,
    log: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    tr: (String) -> String,
): ObfuscateEngine.ObfuscateOptions {
    val o = ObfuscateEngine.ObfuscateOptions()
    o.nameMode = when (nameMode) {
        0 -> ObfuscateEngine.ObfuscateOptions.NameMode.NONE
        2 -> ObfuscateEngine.ObfuscateOptions.NameMode.DIGIT
        3 -> ObfuscateEngine.ObfuscateOptions.NameMode.RANDOM
        else -> ObfuscateEngine.ObfuscateOptions.NameMode.UPPER
    }
    o.namePercent = percent
    o.fakeDirPercent = fakeDir
    o.fakeEocd = fakeEocd
    o.perturbCrc = perturbCrc
    o.perturbSizes = perturbSizes
    o.obfuscatePng = obfPng
    o.obfuscateOgg = obfOgg
    o.obfuscateJson = obfJson
    try {
        o.seed = parseSeed(seedText)
    } catch (e: NumberFormatException) {
        o.seed = 0x5EEDL
    }
    o.whitelist.clear()
    for (item in whitelistText.split(",", ";", "\n")) {
        val t = item.trim()
        if (t.isNotEmpty()) o.whitelist.add(t)
    }
    return o
}

private fun parseSeed(s: String): Long {
    var t = s.trim()
    if (t.isEmpty()) throw NumberFormatException("empty")
    val hex = t.startsWith("0x") || t.startsWith("0X")
    if (hex) t = t.substring(2)
    return java.lang.Long.parseUnsignedLong(t, if (hex) 16 else 10)
}

// ------------------------------------------------------------ Components

@Composable
private fun PathRow(
    label: String,
    value: androidx.compose.runtime.MutableState<FileRef?>,
    platform: Platform,
    scope: kotlinx.coroutines.CoroutineScope,
    pick: suspend () -> FileRef?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val editable = platform.editablePaths
        var text by remember {
            mutableStateOf(value.value?.let { platform.displayName(it) } ?: "")
        }
        Text(label)
        Spacer(Modifier.width(6.dp))
        if (editable) {
            OutlinedTextField(
                value = text,
                onValueChange = { t ->
                    text = t
                    value.value = if (t.isBlank()) null else platform.fileRef(t)
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
            )
        } else {
            Text(
                value.value?.let { platform.displayName(it) } ?: "",
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.width(6.dp))
        OutlinedButton(onClick = {
            scope.launch {
                val f = pick()
                if (f != null) {
                    value.value = f
                    text = platform.displayName(f)
                }
            }
        }) { Text("...") }
    }
}

@Composable
private fun LogArea(
    log: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    modifier: Modifier = Modifier,
) {
    val state = rememberLazyListState()
    LaunchedEffect(log.size) {
        if (log.isNotEmpty()) state.animateScrollToItem(log.size - 1)
    }
    Box(
        modifier.fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        LazyColumn(state = state) {
            items(log.size) { i ->
                Text(
                    log[i],
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = { onChange(it) })
        Text(label)
    }
}

@Composable
private fun LabeledSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label)
        Spacer(Modifier.width(8.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 0f..100f,
            modifier = Modifier.weight(1f),
        )
        Text("$value%", modifier = Modifier.width(48.dp))
    }
}

@Composable
private fun NameModeSelector(mode: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(when (mode) {
                0 -> "none"
                2 -> "digit"
                3 -> "random"
                else -> "upper"
            })
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (m in listOf(0, 1, 2, 3)) {
                DropdownMenuItem(
                    text = { Text(when (m) {
                        0 -> "none"
                        2 -> "digit"
                        3 -> "random"
                        else -> "upper"
                    }) },
                    onClick = { onChange(m); open = false },
                )
            }
        }
    }
}

@Composable
private fun StatusBar(progress: Int, status: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        LinearProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.weight(1f),
        )
        Text(status, style = MaterialTheme.typography.bodySmall)
    }
}
