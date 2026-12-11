package com.github._848488489_ff.mcpack_deobfuscator

import java.nio.file.Path

/**
 * A file reference chosen by the user. The payload is platform specific
 * (desktop: absolute path; Android: content URI string, plus the suggested
 * file name for the atomic output flow). The UI only ever sees it through
 * [Platform].
 */
class FileRef(val payload: String, val name: String = "")

/**
 * Platform abstraction for the shared Compose UI. Desktop resolves paths
 * directly; Android routes through the Storage Access Framework (SAF). The
 * engine always works on [Path] objects; publishing converts the engine output
 * into the user-chosen destination (atomic on Android).
 */
interface Platform {
    /** Whether the UI lets the user type paths directly (desktop). */
    val editablePaths: Boolean

    /** Let the user pick an input archive (.zip / .mcpack); null when cancelled. */
    suspend fun pickInput(): FileRef?

    /** Let the user pick an output archive location; null when cancelled. */
    suspend fun pickOutput(suggestedName: String): FileRef?

    /** Build a FileRef from a user-typed path (desktop editable fields). */
    fun fileRef(path: String): FileRef

    /** Human readable name for the UI. */
    fun displayName(f: FileRef): String

    /** Resolve the chosen input to a readable engine path. */
    fun toInputPath(f: FileRef): Path

    /**
     * Resolve the chosen output to a writable engine path. The engine writes
     * here (atomically via its own .tmp + move); [publishOutput] then moves the
     * result to the user-visible destination.
     */
    fun toOutputPath(f: FileRef, ext: String): Path

    /** Publish the finished engine output to the user-chosen destination. */
    fun publishOutput(f: FileRef, out: Path)

    /** Tool version, used by the About dialog. */
    fun version(): String

    /** Localized about text (name, description, repository). */
    fun aboutText(lang: Lang): String
}
