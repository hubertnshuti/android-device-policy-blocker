package io.github.hubertnshuti.focuslock.vpn

import android.content.Context
import android.util.AtomicFile
import java.io.File

/**
 * The domains the filter enforces, in their own small file so the VPN service can start on its own
 * (Android starts an always-on VPN at boot, before the rest of the app has run).
 */
object FilterConfig {

    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "filter_domains.txt"))

    fun save(context: Context, domains: Set<String>) {
        val target = file(context)
        val stream = target.startWrite()
        try {
            stream.write(domains.sorted().joinToString("\n").toByteArray())
            target.finishWrite(stream)
        } catch (e: Exception) {
            target.failWrite(stream)
            throw e
        }
    }

    fun load(context: Context): Set<String> = try {
        String(file(context).readFully()).lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    } catch (e: Exception) {
        emptySet()
    }
}
