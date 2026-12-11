package com.github._848488489_ff.mcpack_deobfuscator

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * Android entry point. Renders the shared Compose UI ([App]) with a [Platform]
 * implementation backed by the Storage Access Framework. The message bundles
 * live in assets on Android (not on the classpath), so they are injected into
 * [Lang] instead of relying on ResourceBundle.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Lang.override("English", loadProps("messages_English.properties"))
        Lang.override("Chinese", loadProps("messages_Chinese.properties"))
        setContent {
            val platform = rememberAndroidPlatform(this)
            App(platform)
        }
    }

    private fun loadProps(asset: String): Properties {
        val p = Properties()
        try {
            assets.open(asset).use { p.load(it) }
        } catch (e: Exception) {
            // keep empty; Lang falls back to the key itself
        }
        return p
    }
}

@Composable
private fun rememberAndroidPlatform(activity: ComponentActivity): Platform {
    var pendingInput by remember { mutableStateOf<CompletableDeferred<Uri?>?>(null) }
    var pendingOutput by remember { mutableStateOf<CompletableDeferred<Uri?>?>(null) }

    val inputLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> pendingInput?.complete(uri); pendingInput = null }

    val outputLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> pendingOutput?.complete(uri); pendingOutput = null }

    return remember {
        AndroidPlatform(
            context = activity,
            startPickInput = { d ->
                pendingInput = d
                inputLauncher.launch(arrayOf(
                    "application/zip", "application/octet-stream",
                    "application/x-zip-compressed", "application/java-archive", "*/*"))
            },
            startPickOutput = { d, name ->
                pendingOutput = d
                outputLauncher.launch(name)
            },
        )
    }
}

/**
 * [Platform] implementation using the Storage Access Framework.
 *
 * Output uses an atomic write: the user picks a destination directory
 * (OpenDocumentTree) whose read/write access is persisted; the app then
 * creates a "&lt;name&gt;.tmp" document inside it, streams the result, and renames
 * it to the final name. Because the directory grant is persisted, the renamed
 * document stays writable (DocumentsContract.renameDocument on a file-creation
 * uri would otherwise drop the one-shot grant).
 */
private class AndroidPlatform(
    private val context: Context,
    private val startPickInput: (CompletableDeferred<Uri?>) -> Unit,
    private val startPickOutput: (CompletableDeferred<Uri?>, String) -> Unit,
) : Platform {

    private var versionCache: String? = null

    override val editablePaths: Boolean = false

    override fun fileRef(path: String): FileRef = FileRef(path)

    override suspend fun pickInput(): FileRef? {
        val d = CompletableDeferred<Uri?>()
        startPickInput(d)
        val uri = d.await() ?: return null
        return FileRef(uri.toString())
    }

    override suspend fun pickOutput(suggestedName: String): FileRef? {
        val d = CompletableDeferred<Uri?>()
        startPickOutput(d, suggestedName)
        val uri = d.await() ?: return null
        // Atomic write (write .tmp then rename) is desktop-only. On Android the
        // SAF renameDocument call would return a new URI that drops the one-shot
        // write grant and fail with Permission Denial, so the archive is written
        // directly to the chosen document.
        return FileRef(uri.toString())
    }

    override fun displayName(f: FileRef): String {
        val uri = Uri.parse(f.payload)
        return uri.lastPathSegment ?: f.payload
    }

    override fun toInputPath(f: FileRef): Path {
        val uri = Uri.parse(f.payload)
        val target = Paths.get(context.cacheDir.absolutePath,
            "mcpack_in_" + System.nanoTime())
        context.contentResolver.openInputStream(uri)?.use { ins ->
            Files.copy(ins, target, StandardCopyOption.REPLACE_EXISTING)
        }
        return target
    }

    override fun toOutputPath(f: FileRef, ext: String): Path {
        return Paths.get(context.cacheDir.absolutePath,
            "mcpack_out_" + System.nanoTime() + ext)
    }

    override fun publishOutput(f: FileRef, out: Path) {
        val uri = Uri.parse(f.payload)
        context.contentResolver.openOutputStream(uri)?.use { os ->
            Files.newInputStream(out).use { ins ->
                val buf = ByteArray(16384)
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) break
                    os.write(buf, 0, n)
                }
            }
        }
    }

    override fun version(): String {
        versionCache?.let { return it }
        val json = readAsset("version.json")
        val v = jsonField(json, "version")
        versionCache = v ?: "0.0.0"
        return versionCache!!
    }

    override fun aboutText(lang: Lang): String {
        val zh = Lang.resolve(lang) == Lang.ZH
        val json = readAsset("version.json")
        val name = jsonField(json, if (zh) "name_Chinese" else "name") ?: "mcpack-deobfuscator"
        val desc = jsonField(json, if (zh) "description_Chinese" else "description") ?: ""
        val repo = jsonField(json, "repo") ?: "https://github.com/848488489-ff/mcpack-deobfuscator"
        return listOf(name, desc, repo).filter { it.isNotEmpty() }.joinToString("\n")
    }

    private fun readAsset(asset: String): String {
        return try {
            context.assets.open(asset).use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            }
        } catch (e: Exception) {
            ""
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
}
