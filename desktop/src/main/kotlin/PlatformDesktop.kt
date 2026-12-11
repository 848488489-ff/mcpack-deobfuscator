package com.github._848488489_ff.mcpack_deobfuscator

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.Path
import java.nio.file.Paths
import javax.swing.SwingUtilities

/**
 * Desktop [Platform] implementation. Files are resolved to local paths and the
 * engine writes directly to the chosen destination (the engine itself writes
 * atomically via its .tmp + move). File dialogs use the native OS dialog
 * (java.awt.FileDialog) rather than the Swing JFileChooser.
 */
class PlatformDesktop : Platform {

    override val editablePaths: Boolean = true

    override fun fileRef(path: String): FileRef = FileRef(path)

    override suspend fun pickInput(): FileRef? = withContext(Dispatchers.IO) {
        var ref: FileRef? = null
        SwingUtilities.invokeAndWait {
            val d = FileDialog(null as Frame?, "Open", FileDialog.LOAD)
            d.isMultipleMode = false
            d.isVisible = true
            val dir = d.directory
            val name = d.file
            if (name != null && dir != null) {
                ref = FileRef(File(dir, name).absolutePath)
            }
            d.dispose()
        }
        ref
    }

    override suspend fun pickOutput(suggestedName: String): FileRef? = withContext(Dispatchers.IO) {
        var ref: FileRef? = null
        SwingUtilities.invokeAndWait {
            val d = FileDialog(null as Frame?, "Save", FileDialog.SAVE)
            d.file = suggestedName
            d.isVisible = true
            val dir = d.directory
            val name = d.file
            if (name != null && dir != null) {
                ref = FileRef(File(dir, name).absolutePath)
            }
            d.dispose()
        }
        ref
    }

    override fun displayName(f: FileRef): String {
        val p = Paths.get(f.payload)
        val n = p.fileName
        return n?.toString() ?: f.payload
    }

    override fun toInputPath(f: FileRef): Path = Paths.get(f.payload)

    override fun toOutputPath(f: FileRef, ext: String): Path = Paths.get(f.payload)

    override fun publishOutput(f: FileRef, out: Path) {
        // Desktop: the engine already wrote the final archive at the chosen path.
    }

    override fun version(): String = CliMain.VERSION

    override fun aboutText(lang: Lang): String {
        val zh = Lang.resolve(lang) == Lang.ZH
        val json = try {
            CliMain::class.java.getResourceAsStream("/version.json")
                ?.bufferedReader()?.readText() ?: ""
        } catch (e: Exception) {
            ""
        }
        val name = field(json, if (zh) "name_Chinese" else "name") ?: "mcpack-deobfuscator"
        val desc = field(json, if (zh) "description_Chinese" else "description") ?: ""
        val repo = field(json, "repo") ?: CliMain.GITHUB_URL
        return listOf(name, desc, repo).filter { it.isNotEmpty() }.joinToString("\n")
    }

    private fun field(json: String, key: String): String? {
        val k = "\"$key\":\""
        val i = json.indexOf(k)
        if (i < 0) return null
        val s = i + k.length
        val e = json.indexOf('"', s)
        return if (e < 0) null else json.substring(s, e)
    }
}
