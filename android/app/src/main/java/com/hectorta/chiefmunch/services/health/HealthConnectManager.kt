package com.hectorta.chiefmunch.services.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.WeightEntry
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.records.MealType as HealthConnectMealType
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.ZoneOffset

/**
 * Health Connect integration — wraps AndroidX Health Connect SDK.
 * Feature 5: Extended with sleep, steps, and active calories reads.
 */
class HealthConnectManager(private val context: Context) {

    fun isAvailable(): Boolean = try {
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    } catch (e: Exception) { false }

    private fun client() = HealthConnectClient.getOrCreate(context)

    // ── Write ──────────────────────────────────────────────────────────

    suspend fun writeNutrition(entry: FoodEntry): Boolean = runCatching {
        if (!isAvailable()) return false
        val zoneOffset = ZoneOffset.systemDefault().rules.getOffset(entry.timestamp)
        val record = NutritionRecord(
            startTime = entry.timestamp,
            endTime = entry.timestamp.plusSeconds(60),
            startZoneOffset = zoneOffset,
            endZoneOffset = zoneOffset,
            metadata = androidx.health.connect.client.records.metadata.Metadata.manualEntry(),
            energy = Energy.kilocalories(entry.calories.toDouble()),
            protein = Mass.grams(entry.protein),
            totalCarbohydrate = Mass.grams(entry.carbs),
            totalFat = Mass.grams(entry.fat),
            mealType = when (entry.mealType) {
                com.hectorta.chiefmunch.models.MealType.BREAKFAST -> HealthConnectMealType.MEAL_TYPE_BREAKFAST
                com.hectorta.chiefmunch.models.MealType.LUNCH -> HealthConnectMealType.MEAL_TYPE_LUNCH
                com.hectorta.chiefmunch.models.MealType.DINNER -> HealthConnectMealType.MEAL_TYPE_DINNER
                com.hectorta.chiefmunch.models.MealType.SNACK -> HealthConnectMealType.MEAL_TYPE_SNACK
                else -> HealthConnectMealType.MEAL_TYPE_UNKNOWN
            }
        )
        client().insertRecords(listOf(record))
        true
    }.getOrDefault(false)

    suspend fun updateNutrition(entry: FoodEntry): Boolean = writeNutrition(entry)

    suspend fun writeWeight(entry: WeightEntry): Boolean = runCatching {
        if (!isAvailable()) return false
        val zoneOffset = ZoneOffset.systemDefault().rules.getOffset(entry.date)
        val record = WeightRecord(
            time = entry.date,
            zoneOffset = zoneOffset,
            metadata = androidx.health.connect.client.records.metadata.Metadata.manualEntry(),
            weight = Mass.kilograms(entry.weightKg)
        )
        client().insertRecords(listOf(record))
        true
    }.getOrDefault(false)

    suspend fun writeHydration(ml: Int, timestamp: Instant): Boolean = runCatching {
        if (!isAvailable()) return false
        val zoneOffset = ZoneOffset.systemDefault().rules.getOffset(timestamp)
        val record = HydrationRecord(
            startTime = timestamp,
            endTime = timestamp.plusSeconds(60),
            startZoneOffset = zoneOffset,
            endZoneOffset = zoneOffset,
            metadata = androidx.health.connect.client.records.metadata.Metadata.manualEntry(),
            volume = Volume.milliliters(ml.toDouble())
        )
        client().insertRecords(listOf(record))
        true
    }.getOrDefault(false)

    // ── Feature 5: Read health metrics ────────────────────────────────

    /** Returns total sleep duration in hours for the most recent sleep session. */
    suspend fun readSleepDurationHours(): Double? = runCatching {
        if (!isAvailable()) return null
        val zone = ZoneId.systemDefault()
        val todayStart = ZonedDateTime.now(zone).toLocalDate()
            .minusDays(1).atStartOfDay(zone).toInstant()
        val now = Instant.now()

        val response = client().readRecords(
            ReadRecordsRequest(
                recordType = SleepSessionRecord::class,
                timeRangeFilter = TimeRangeFilter.between(todayStart, now)
            )
        )
        if (response.records.isEmpty()) return null
        val latest = response.records.maxByOrNull { it.endTime } ?: return null
        val millis = latest.endTime.toEpochMilli() - latest.startTime.toEpochMilli()
        millis / 3_600_000.0
    }.getOrNull()

    /** Returns total steps today. */
    suspend fun readStepsToday(): Int? = runCatching {
        if (!isAvailable()) return null
        val zone = ZoneId.systemDefault()
        val todayStart = ZonedDateTime.now(zone).toLocalDate().atStartOfDay(zone).toInstant()

        val response = client().readRecords(
            ReadRecordsRequest(
                recordType = StepsRecord::class,
                timeRangeFilter = TimeRangeFilter.between(todayStart, Instant.now())
            )
        )
        response.records.sumOf { it.count }.toInt()
    }.getOrNull()

    /** Returns total active calories burned today. */
    suspend fun readActiveCaloriesToday(): Double? = runCatching {
        if (!isAvailable()) return null
        val zone = ZoneId.systemDefault()
        val todayStart = ZonedDateTime.now(zone).toLocalDate().atStartOfDay(zone).toInstant()

        val response = client().readRecords(
            ReadRecordsRequest(
                recordType = ActiveCaloriesBurnedRecord::class,
                timeRangeFilter = TimeRangeFilter.between(todayStart, Instant.now())
            )
        )
        response.records.sumOf { it.energy.inKilocalories }
    }.getOrNull()

    // ── Permissions ────────────────────────────────────────────────────

    suspend fun requestPermissions(activity: android.app.Activity) {
        val contract = PermissionController.createRequestPermissionResultContract()
        val permissions = setOf(
            HealthPermission.getWritePermission(NutritionRecord::class),
            HealthPermission.getWritePermission(WeightRecord::class),
            HealthPermission.getWritePermission(HydrationRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        )
        // Caller should use rememberLauncherForActivityResult with this contract
    }
}
