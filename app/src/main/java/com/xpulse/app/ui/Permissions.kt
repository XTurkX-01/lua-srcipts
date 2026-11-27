package com.xpulse.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/** Opens the Android settings screen where the *user* grants each permission. X-PULSE never grants anything itself. */
object Permissions {
    fun openUsageAccess(ctx: Context) = launch(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    fun openNotificationListener(ctx: Context) = launch(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun openAppDetails(ctx: Context, pkg: String = ctx.packageName) =
        launch(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

    fun openBatteryOptimizationList(ctx: Context) = launch(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    fun isIgnoringBatteryOpt(ctx: Context): Boolean =
        try { (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName) } catch (e: Exception) { false }

    fun openLauncherOf(ctx: Context, pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return launch(ctx, i)
    }

    private fun launch(ctx: Context, i: Intent): Boolean {
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }
}
