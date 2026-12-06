package io.github.hubertnshuti.focuslock.platform

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.AtomicFile
import io.github.hubertnshuti.focuslock.core.Clock
import io.github.hubertnshuti.focuslock.core.EnforcementState
import io.github.hubertnshuti.focuslock.core.EventLog
import io.github.hubertnshuti.focuslock.core.StateCodec
import io.github.hubertnshuti.focuslock.core.StateStore
import io.github.hubertnshuti.focuslock.core.TimeSnapshot
import java.io.File
import java.io.FileNotFoundException

/** Reads and writes small text files atomically (write to a temp file, then rename). */
internal class TextFile(dir: File, name: String) {
    private val file = AtomicFile(File(dir, name))
    val baseFile: File get() = file.baseFile

    fun read(): String? = try {
        String(file.readFully(), Charsets.UTF_8)
    } catch (e: FileNotFoundException) {
        null
    }

    fun write(text: String) {
        val stream = file.startWrite()
        try {
            stream.write(text.toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }
}

/**
 * Enforcement state in no-backup app storage. Clearing app data is blocked for the Device Owner,
 * and the file is replaced atomically, so a crash mid-write leaves the previous version intact.
 */
class FileStateStore(context: Context, private val log: EventLog) : StateStore {

    private val file = TextFile(context.noBackupFilesDir, "focus_state.json")

    @Volatile private var corruptionDetected = false

    /** True once after the stored state could not be read and had to be reset. */
    fun takeCorruptionFlag(): Boolean = corruptionDetected.also { corruptionDetected = false }

    @Synchronized
    override fun load(): EnforcementState {
        val text = file.read() ?: return EnforcementState.EMPTY
        StateCodec.decode(text)?.let { return it }
        val backup = File(file.baseFile.parentFile, "focus_state.corrupt-${System.currentTimeMillis()}.json")
        file.baseFile.renameTo(backup)
        corruptionDetected = true
        log.warn("Saved state was unreadable; it was moved to ${backup.name} and reset")
        return EnforcementState.EMPTY
    }

    @Synchronized
    override fun save(state: EnforcementState) = file.write(StateCodec.encode(state))
}

/** UI configuration (app groups, domain groups, last choices) as opaque JSON owned by the Dart side. */
class ConfigStore(context: Context) {
    private val file = TextFile(context.filesDir, "config.json")
    fun load(): String? = file.read()
    fun save(json: String) = file.write(json)
}

class SystemClockSource(private val context: Context) : Clock {
    override fun now() = TimeSnapshot(
        wallMs = System.currentTimeMillis(),
        elapsedMs = SystemClock.elapsedRealtime(),
        bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1),
    )
}

/** Small rolling log of security-relevant events, shown on the diagnostics screen. */
class FileEventLog(context: Context) : EventLog {

    data class Entry(val atMs: Long, val level: String, val message: String)

    private val file = TextFile(context.noBackupFilesDir, "events.log")
    private val maxEntries = 300

    override fun info(message: String) = append("INFO", message)
    override fun warn(message: String) = append("WARN", message)

    @Synchronized
    fun entries(): List<Entry> = (file.read() ?: "").lineSequence().mapNotNull { line ->
        val parts = line.split('\t', limit = 3)
        if (parts.size == 3) parts[0].toLongOrNull()?.let { Entry(it, parts[1], parts[2]) } else null
    }.toList()

    @Synchronized
    private fun append(level: String, message: String) {
        android.util.Log.println(if (level == "WARN") android.util.Log.WARN else android.util.Log.INFO, "FocusLock", message)
        val clean = message.replace('\n', ' ').replace('\t', ' ')
        val lines = (file.read() ?: "").lines().filter { it.isNotBlank() }.takeLast(maxEntries - 1)
        runCatching { file.write((lines + "${System.currentTimeMillis()}\t$level\t$clean").joinToString("\n")) }
    }
}
