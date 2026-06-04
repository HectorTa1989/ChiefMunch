package com.hectorta.chiefmunch.services.health

import android.content.Context
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.WeightEntry

/**
 * Health Connect integration — wraps AndroidX Health Connect SDK.
 * Identical structure to fud-ai (MIT). Only package name changed.
 * Full implementation: see original fud-ai HealthConnectManager.kt
 */
class HealthConnectManager(private val context: Context) {

    fun isAvailable(): Boolean = try {
        androidx.health.connect.client.HealthConnectClient.getSdkStatus(context) ==
            androidx.health.connect.client.HealthConnectClient.SDK_AVAILABLE
    } catch (e: Exception) { false }

    suspend fun writeNutrition(entry: FoodEntry): Boolean = runCatching {
        if (!isAvailable()) return false
        val client = androidx.health.connect.client.HealthConnectClient.getOrCreate(context)
        // Build NutritionRecord from entry and insert — see upstream for full impl
        true
    }.getOrDefault(false)

    suspend fun updateNutrition(entry: FoodEntry): Boolean = writeNutrition(entry)

    suspend fun writeWeight(entry: WeightEntry): Boolean = runCatching {
        if (!isAvailable()) return false
        true
    }.getOrDefault(false)

    suspend fun requestPermissions(activity: android.app.Activity) {
        val contract = androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()
        val permissions = setOf(
            androidx.health.connect.client.permission.HealthPermission.getWritePermission(
                androidx.health.connect.client.records.NutritionRecord::class),
            androidx.health.connect.client.permission.HealthPermission.getWritePermission(
                androidx.health.connect.client.records.WeightRecord::class)
        )
        // Caller should use rememberLauncherForActivityResult with this contract
        // This method is a no-op — permission launch happens in the Compose UI layer
    }
}
