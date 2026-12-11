package com.github._848488489_ff.mcpack_deobfuscator

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * About dialog shared by both front ends. Shows the localized title, version
 * and description plus an update check against the GitHub releases API.
 */
@Composable
fun AboutDialog(
    lang: Lang,
    version: String,
    about: String,
    onDismiss: () -> Unit,
) {
    var result by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun tr(key: String): String = Lang.tr(lang, key)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("app.title") + " v" + version) },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(about)
                result?.let {
                    Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("about.close")) }
        },
        dismissButton = {
            TextButton(onClick = {
                scope.launch {
                    result = withContext(Dispatchers.IO) { checkUpdate(version) }
                }
            }) { Text(tr("about.checkUpdate")) }
        },
    )
}

private fun checkUpdate(version: String): String {
    return try {
        val url = URL("https://api.github.com/repos/848488489-ff/mcpack-deobfuscator/releases/latest")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "mcpack-deobfuscator/$version")
        val body = if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null
        val latest = body?.let { jsonField(it, "tag_name") }
        if (latest == null) {
            "update check failed"
        } else if (compareVersions(latest, version) > 0) {
            "new version: $latest"
        } else {
            "up to date ($version)"
        }
    } catch (e: Exception) {
        "update check failed"
    }
}

private fun jsonField(json: String, field: String): String? {
    val key = "\"$field\":\""
    val i = json.indexOf(key)
    if (i < 0) return null
    val s = i + key.length
    val e = json.indexOf('"', s)
    return if (e < 0) null else json.substring(s, e)
}

private fun compareVersions(a: String, b: String): Int {
    val as_ = stripV(a).split(".")
    val bs = stripV(b).split(".")
    val n = maxOf(as_.size, bs.size)
    for (i in 0 until n) {
        val ai = num(as_, i)
        val bi = num(bs, i)
        if (ai != bi) return if (ai < bi) -1 else 1
    }
    return 0
}

private fun stripV(s: String): String {
    val t = s.trim()
    return if (t.isNotEmpty() && (t[0] == 'v' || t[0] == 'V')) t.substring(1) else t
}

private fun num(parts: List<String>, i: Int): Int {
    if (i >= parts.size) return 0
    val p = parts[i]
    var end = 0
    while (end < p.length && p[end].isDigit()) end++
    if (end == 0) return 0
    return p.substring(0, end).toIntOrNull() ?: 0
}
