package io.github.muserooms.kiosk

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import io.github.muserooms.ui.MainActivity

/**
 * Kiosk mode: while this app is device owner and the kiosk is enabled, the screen is locked to
 * MuseRooms and the system Settings app (lock task). Home, recents, the notification shade, the
 * power menu and the keyguard are off, and MuseRooms is the home app.
 *
 * The kiosk can only be released from ADB (see AdminCommandReceiver): KIOSK_OFF, KIOSK_ON,
 * KIOSK_REMOVE_OWNER.
 */
object Kiosk {
    private const val TAG = "MuseRoomsKiosk"
    private const val PREFS = "kiosk"
    private const val KEY_ENABLED = "enabled"
    const val SETTINGS_PACKAGE = "com.android.settings"

    /**
     * What nobody may do from Settings while the kiosk is on. Debugging is not on the list: setting
     * DISALLOW_DEBUGGING_FEATURES turns ADB off at once, and ADB is how the owner manages the device.
     * Unknown sources do not cover ADB installs.
     */
    private val RESTRICTIONS = listOf(
        UserManager.DISALLOW_FACTORY_RESET,
        UserManager.DISALLOW_SAFE_BOOT,
        UserManager.DISALLOW_ADD_USER,
        UserManager.DISALLOW_USER_SWITCH,
        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
    )

    fun isEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    private fun setEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).commit()
    }

    /** Applies the device-owner policies for the current enabled state. No-op unless device owner. */
    fun applyPolicies(ctx: Context) {
        if (!DeviceOwner.isThisApp(ctx)) return
        val d = DeviceOwner.policies(ctx) ?: return
        val a = DeviceOwner.admin(ctx)
        try {
            if (isEnabled(ctx)) {
                d.setLockTaskPackages(a, arrayOf(ctx.packageName, SETTINGS_PACKAGE))
                d.setLockTaskFeatures(a, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
                d.setKeyguardDisabled(a, true)
                d.setStatusBarDisabled(a, true)
                val home = IntentFilter(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addCategory(Intent.CATEGORY_DEFAULT)
                }
                d.addPersistentPreferredActivity(a, home, ComponentName(ctx, MainActivity::class.java))
                RESTRICTIONS.forEach { d.addUserRestriction(a, it) }
            } else {
                RESTRICTIONS.forEach { d.clearUserRestriction(a, it) }
                // Removing this app from the allowlist ends lock task for its task.
                d.setLockTaskPackages(a, arrayOf())
                d.setStatusBarDisabled(a, false)
                d.setKeyguardDisabled(a, false)
                d.clearPackagePersistentPreferredActivities(a, ctx.packageName)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "applyPolicies failed", e)
        }
    }

    // Each policy call rewrites device_policies.xml; once per process is enough on resume.
    @Volatile private var appliedOnResume = false

    /** Called from MainActivity.onResume: enters lock task when the kiosk is on. */
    fun enter(activity: Activity) {
        if (!DeviceOwner.isThisApp(activity) || !isEnabled(activity)) return
        if (!appliedOnResume) {
            applyPolicies(activity)
            appliedOnResume = true
        }
        val am = activity.getSystemService(ActivityManager::class.java) ?: return
        if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) return
        try {
            activity.startLockTask()
        } catch (e: Exception) {
            Log.w(TAG, "startLockTask failed", e)
        }
    }

    /** Opens the system Settings app (allowed inside the kiosk). */
    fun openSystemSettings(activity: Activity): Boolean = try {
        activity.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        Log.w(TAG, "open settings failed", e)
        false
    }

    fun turnOn(ctx: Context): String {
        if (!DeviceOwner.isThisApp(ctx)) return "ERROR: not device owner"
        setEnabled(ctx, true)
        applyPolicies(ctx)
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "OK: kiosk on"
    }

    fun turnOff(ctx: Context): String {
        if (!DeviceOwner.isThisApp(ctx)) return "ERROR: not device owner"
        setEnabled(ctx, false)
        applyPolicies(ctx)
        return "OK: kiosk off (device owner kept)"
    }

    fun removeOwner(ctx: Context): String {
        if (!DeviceOwner.isThisApp(ctx)) return "OK: not device owner"
        setEnabled(ctx, false)
        applyPolicies(ctx)
        return try {
            DeviceOwner.policies(ctx)?.clearDeviceOwnerApp(ctx.packageName)
            "OK: device owner removed"
        } catch (e: Exception) {
            "ERROR: ${e.message}"
        }
    }
}
