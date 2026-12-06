package io.github.hubertnshuti.focuslock.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.hubertnshuti.focuslock.core.AlarmGateway

/**
 * The session-expiry alarm. Uses the monotonic clock (ELAPSED_REALTIME_WAKEUP) so changing the wall
 * clock cannot make it fire early, and the allow-while-idle variant so Doze cannot delay it much.
 */
class ExpiryAlarms(private val context: Context) : AlarmGateway {

    private val alarms = context.getSystemService(AlarmManager::class.java)

    private fun intent() = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, SessionAlarmReceiver::class.java).setAction(SessionAlarmReceiver.ACTION_EXPIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    override fun scheduleExpiry(elapsedRealtimeMs: Long) {
        if (canScheduleExact()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, elapsedRealtimeMs, intent())
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, elapsedRealtimeMs, intent())
        }
    }

    override fun cancelExpiry() = alarms.cancel(intent())
}

class SessionAlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_EXPIRE = "io.github.hubertnshuti.focuslock.EXPIRE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_EXPIRE) return
        val pending = goAsync()
        FocusGraph.reconcileAsync(context, "expiry alarm") { pending.finish() }
    }
}

/** Restores enforcement after boot and app updates, and records the time just before shutdown. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reason = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> "boot"
            Intent.ACTION_MY_PACKAGE_REPLACED -> "app updated"
            Intent.ACTION_SHUTDOWN -> "shutdown"
            else -> return
        }
        val pending = goAsync()
        FocusGraph.reconcileAsync(context, reason) { pending.finish() }
    }
}
