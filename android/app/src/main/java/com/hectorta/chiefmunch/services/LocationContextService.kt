package com.hectorta.chiefmunch.services

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Feature 2: Location-Context Service
 * Detects if the user is at/near a restaurant and returns its name,
 * so the AI can cross-reference the food photo with known menu items.
 */
data class RestaurantContext(
    val name: String,
    val placeType: String = "restaurant"
)

class LocationContextService(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Returns the nearest named restaurant/food establishment if the user has location
     * permission, otherwise returns null.
     */
    suspend fun detectNearbyRestaurant(): RestaurantContext? {
        if (!hasPermission()) return null
        return try {
            val latLng = getCurrentLocation() ?: return null
            reverseGeocodeRestaurant(latLng.first, latLng.second)
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun getCurrentLocation(): Pair<Double, Double>? =
        suspendCancellableCoroutine { cont ->
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }

            if (!hasPermission()) { cont.resume(null); return@suspendCancellableCoroutine }

            try {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                    .addOnSuccessListener { loc ->
                        cont.resume(if (loc != null) Pair(loc.latitude, loc.longitude) else null)
                    }
                    .addOnFailureListener { cont.resume(null) }
            } catch (e: SecurityException) {
                cont.resume(null)
            }
        }

    private suspend fun reverseGeocodeRestaurant(lat: Double, lng: Double): RestaurantContext? =
        suspendCancellableCoroutine { cont ->
            val geocoder = Geocoder(context, Locale.getDefault())
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    geocoder.getFromLocation(lat, lng, 5) { addresses ->
                        cont.resume(extractRestaurant(addresses))
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(lat, lng, 5) ?: emptyList()
                    cont.resume(extractRestaurant(addresses))
                }
            } catch (e: Exception) {
                cont.resume(null)
            }
        }

    /**
     * Tries to find a food-related establishment from the address list.
     * Falls back to the feature name (e.g. "McDonald's") if available.
     */
    private fun extractRestaurant(addresses: List<Address>): RestaurantContext? {
        if (addresses.isEmpty()) return null
        val foodKeywords = listOf(
            "restaurant", "cafe", "coffee", "pizza", "burger",
            "sushi", "noodle", "grill", "bar", "food", "kitchen",
            "bakery", "bistro", "diner", "eatery", "chipotle",
            "mcdonald", "kfc", "subway", "starbucks", "panera"
        )
        for (address in addresses) {
            val featureName = address.featureName ?: continue
            val lower = featureName.lowercase()
            if (foodKeywords.any { lower.contains(it) }) {
                return RestaurantContext(name = featureName)
            }
        }
        // Return first feature name as fallback (might still be useful context)
        val fallback = addresses.firstOrNull()?.featureName
        return if (fallback != null) RestaurantContext(name = fallback) else null
    }
}
