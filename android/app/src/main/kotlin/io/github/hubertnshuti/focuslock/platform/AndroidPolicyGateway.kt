package io.github.hubertnshuti.focuslock.platform

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import io.github.hubertnshuti.focuslock.admin.FocusAdminReceiver
import io.github.hubertnshuti.focuslock.core.EventLog
import io.github.hubertnshuti.focuslock.core.PolicyGateway

/** User restrictions held only while a session is active. */
object SessionRestrictions {
    val keys: List<String> = buildList {
        add(UserManager.DISALLOW_APPS_CONTROL)          // no force stop, clear data, disable or uninstall via Settings
        add(UserManager.DISALLOW_CONFIG_VPN)            // the filter VPN cannot be switched off or replaced
        add(UserManager.DISALLOW_SAFE_BOOT)             // safe mode would disable the filter
        add(UserManager.DISALLOW_CONFIG_DATE_TIME)      // the clock stays on network time
        add(UserManager.DISALLOW_FACTORY_RESET)         // no reset from Settings (recovery mode is still possible)
        add(UserManager.DISALLOW_INSTALL_APPS)          // no installing another browser or client mid-session
        add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        add(UserManager.DISALLOW_ADD_USER)              // other users and guests are not covered by the blocks
        add(UserManager.DISALLOW_USER_SWITCH)
        add(UserManager.DISALLOW_ADD_MANAGED_PROFILE)
        add(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)    // Private DNS could bypass the DNS filter
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            add(UserManager.DISALLOW_ADD_PRIVATE_PROFILE) // a private space would escape the blocks
        }
    }

    fun label(key: String): String = when (key) {
        UserManager.DISALLOW_APPS_CONTROL -> "App controls in Settings"
        UserManager.DISALLOW_CONFIG_VPN -> "VPN settings"
        UserManager.DISALLOW_SAFE_BOOT -> "Safe mode"
        UserManager.DISALLOW_CONFIG_DATE_TIME -> "Date and time"
        UserManager.DISALLOW_FACTORY_RESET -> "Factory reset from Settings"
        UserManager.DISALLOW_INSTALL_APPS -> "Installing apps"
        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES -> "Installing from unknown sources"
        UserManager.DISALLOW_ADD_USER -> "Adding users"
        UserManager.DISALLOW_USER_SWITCH -> "Switching users"
        UserManager.DISALLOW_ADD_MANAGED_PROFILE -> "Adding a work profile"
        UserManager.DISALLOW_CONFIG_PRIVATE_DNS -> "Private DNS"
        "no_add_private_profile" -> "Creating a private space"
        else -> key
    }
}

class AndroidPolicyGateway(private val context: Context, private val log: EventLog) : PolicyGateway {

    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val admin = FocusAdminReceiver.component(context)

    override val isDeviceOwner: Boolean
        get() = dpm.isDeviceOwnerApp(context.packageName)

    override fun setSuspended(packages: Collection<String>, suspended: Boolean): Set<String> = try {
        dpm.setPackagesSuspended(admin, packages.toTypedArray(), suspended).toSet()
    } catch (e: Exception) {
        log.warn("Package suspension failed: ${e.message}")
        packages.toSet()
    }

    fun isSuspended(packageName: String): Boolean = try {
        isDeviceOwner && dpm.isPackageSuspended(admin, packageName)
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    override fun addRestriction(key: String): Boolean = runCatching { dpm.addUserRestriction(admin, key) }
        .onFailure { log.warn("Restriction $key failed: ${it.message}") }
        .isSuccess

    override fun clearRestriction(key: String): Boolean = runCatching { dpm.clearUserRestriction(admin, key) }
        .onFailure { log.warn("Clearing $key failed: ${it.message}") }
        .isSuccess

    fun activeRestrictions(): List<String> {
        if (!isDeviceOwner) return emptyList()
        val bundle = dpm.getUserRestrictions(admin)
        return SessionRestrictions.keys.filter { bundle.getBoolean(it, false) }
    }

    override fun prepareForSession(): List<String> {
        val failures = mutableListOf<String>()
        // The wall clock measures time while the phone is off, so keep it on network time.
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (!dpm.getAutoTimeEnabled(admin)) dpm.setAutoTimeEnabled(admin, true)
            } else {
                @Suppress("DEPRECATION")
                dpm.setAutoTimeRequired(admin, true)
            }
        }.onFailure { failures += "Could not lock the clock to network time: ${it.message}" }
        // A Private DNS hostname would send DNS around the filter; automatic mode cannot.
        runCatching {
            if (dpm.getGlobalPrivateDnsMode(admin) == DevicePolicyManager.PRIVATE_DNS_MODE_PROVIDER_HOSTNAME) {
                val result = dpm.setGlobalPrivateDnsModeOpportunistic(admin)
                if (result == DevicePolicyManager.PRIVATE_DNS_SET_NO_ERROR) {
                    log.info("Private DNS switched to Automatic so the filter cannot be bypassed")
                } else {
                    failures += "Could not switch Private DNS to Automatic (code $result)"
                }
            }
        }.onFailure { failures += "Private DNS check failed: ${it.message}" }
        return failures
    }

    override fun setAlwaysOnFilter(enabled: Boolean): Boolean = try {
        val wanted = if (enabled) context.packageName else null
        if (dpm.getAlwaysOnVpnPackage(admin) != wanted) {
            dpm.setAlwaysOnVpnPackage(admin, wanted, false)
        }
        true
    } catch (e: Exception) {
        log.warn("Always-on VPN change failed: ${e.message}")
        false
    }

    /**
     * Last-resort cleanup when the saved state was lost: unsuspend every app this owner suspended,
     * lift all session restrictions and turn off the always-on filter.
     */
    fun releaseEverything(): Int {
        if (!isDeviceOwner) return 0
        SessionRestrictions.keys.forEach { clearRestriction(it) }
        setAlwaysOnFilter(false)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val suspended = context.packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { isSuspended(it) }
        if (suspended.isNotEmpty()) setSuspended(suspended, false)
        return suspended.size
    }

    /** Gives up Device Owner. Only offered when no session is running. */
    fun clearDeviceOwner() {
        dpm.clearDeviceOwnerApp(context.packageName)
    }
}
