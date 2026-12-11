package com.github._848488489_ff.mcpack_deobfuscator

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

/**
 * Desktop entry point. CLI commands are handled by [CliMain]; otherwise the
 * shared Compose UI is shown.
 */
fun main(args: Array<String>) {
    if (CliMain.tryCli(args)) {
        return
    }
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "mcpack-deobfuscator",
        ) {
            App(PlatformDesktop())
        }
    }
}
