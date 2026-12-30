package io.github.muserooms.kiosk

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

/** Whether this app manages the device (Android's device owner). The kiosk and updates without a question both hang on it. */
internal object DeviceOwner {
    fun isThisApp(ctx: Context): Boolean = policies(ctx)?.isDeviceOwnerApp(ctx.packageName) == true

    fun policies(ctx: Context): DevicePolicyManager? = ctx.getSystemService(DevicePolicyManager::class.java)

    fun admin(ctx: Context) = ComponentName(ctx, KioskAdminReceiver::class.java)
}
