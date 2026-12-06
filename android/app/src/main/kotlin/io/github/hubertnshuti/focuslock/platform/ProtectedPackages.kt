package io.github.hubertnshuti.focuslock.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import io.github.hubertnshuti.focuslock.core.PackageGuard

/**
 * Packages that are never blocked because the phone must stay usable for calls, emergencies,
 * alarms, typing, recovery and this app itself. Android also refuses to suspend some of these on
 * its own (for example the active launcher, dialer and input method); listing them here gives a
 * clear reason in the UI instead of a failure.
 */
class ProtectedPackages(private val context: Context) : PackageGuard {

    private val fixed = mapOf(
        "com.android.settings" to "Device settings",
        "com.android.systemui" to "System UI",
        "com.android.phone" to "Phone service",
        "com.android.server.telecom" to "Calls",
        "com.android.dialer" to "Phone and emergency calls",
        "com.google.android.dialer" to "Phone and emergency calls",
        "com.android.emergency" to "Emergency information",
        "com.google.android.apps.safetyhub" to "Personal Safety",
        "com.android.permissioncontroller" to "Permissions",
        "com.google.android.permissioncontroller" to "Permissions",
        "com.android.packageinstaller" to "App installer",
        "com.google.android.packageinstaller" to "App installer",
        "com.android.deskclock" to "Alarms",
        "com.google.android.deskclock" to "Alarms",
        "com.google.android.gms" to "Google Play services",
        "com.google.android.apps.nexuslauncher" to "Home screen",
        "com.android.launcher3" to "Home screen",
    )

    override fun protectionReason(packageName: String): String? = reasons()[packageName]

    /** Current protected packages and why. Defaults are read fresh because the user can change them. */
    fun reasons(): Map<String, String> {
        val result = fixed.toMutableMap()
        result[context.packageName] = "Focus Lock itself"
        val pm = context.packageManager
        runCatching {
            pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.let { result[it] = "Home screen" }
        }
        runCatching {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { result[it] = "Phone and emergency calls" }
        }
        runCatching {
            Telephony.Sms.getDefaultSmsPackage(context)?.let { result[it] = "Default SMS app (emergency texts)" }
        }
        runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.let { ComponentName.unflattenFromString(it)?.packageName }
                ?.let { result[it] = "Keyboard" }
        }
        return result
    }
}
