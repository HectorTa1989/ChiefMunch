package com.hectorta.chiefmunch.services.update

import android.content.Context
import android.content.pm.PackageManager

sealed class AndroidUpdateState {
    object UpToDate : AndroidUpdateState()
    data class Available(val latestVersion: String) : AndroidUpdateState()
}

object AndroidUpdateChecker {
    fun currentVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
    } catch (e: PackageManager.NameNotFoundException) { "1.0.0" }

    suspend fun check(context: Context, currentVersion: String): AndroidUpdateState =
        AndroidUpdateState.UpToDate  // implement via Play In-App Update or GitHub release check
}
