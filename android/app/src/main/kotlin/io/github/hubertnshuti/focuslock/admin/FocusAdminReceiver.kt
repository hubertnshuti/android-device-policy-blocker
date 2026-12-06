package io.github.hubertnshuti.focuslock.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.hubertnshuti.focuslock.platform.FocusGraph

/**
 * The Device Policy Controller entry point. It becomes Device Owner with
 * `adb shell dpm set-device-owner io.github.hubertnshuti.focuslock/.admin.FocusAdminReceiver`.
 */
class FocusAdminReceiver : DeviceAdminReceiver() {

    companion object {
        fun component(context: Context) = ComponentName(context, FocusAdminReceiver::class.java)
    }

    override fun onEnabled(context: Context, intent: Intent) {
        FocusGraph.log(context).info("Device admin enabled")
        FocusGraph.reconcileAsync(context, "admin enabled")
    }

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        FocusGraph.log(context).info("Provisioning complete")
        FocusGraph.reconcileAsync(context, "provisioning complete")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Focus Lock enforces your focus sessions. Remove it from inside the app when no session is running."

    override fun onDisabled(context: Context, intent: Intent) {
        FocusGraph.log(context).warn("Device admin disabled")
    }
}
