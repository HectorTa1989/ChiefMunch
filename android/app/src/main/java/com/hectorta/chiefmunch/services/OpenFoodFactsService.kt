package com.hectorta.chiefmunch.services

import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.FoodSource
import com.hectorta.chiefmunch.models.MealType
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Open Food Facts barcode lookup — completely free, no API key required.
 * Endpoint: https://world.openfoodfacts.org/api/v3/product/{barcode}.json
 *
 * Only uses fields available on the product object to avoid fabricating data.
 */
object OpenFoodFactsService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Search products by text query. Returns up to [pageSize] results.
     */
    suspend fun search(query: String, pageSize: Int = 10): List<FoodEntry> {
        val url = "https://world.openfoodfacts.org/cgi/search.pl?search_terms=${java.net.URLEncoder.encode(query, "UTF-8")}&search_simple=1&action=process&json=1&page_size=$pageSize"
        val req = Request.Builder().url(url).get()
            .header("User-Agent", "ChiefMunch-Android/1.0 (github.com/HectorTa1989/chiefmunch)")
            .build()
        val resp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            client.newCall(req).execute()
        }
        val body = resp.body?.string() ?: return emptyList()
        if (!resp.isSuccessful) return emptyList()

        val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(body).jsonObject
        val products = root["products"]?.jsonArray ?: return emptyList()
        return products.mapNotNull { parseProduct(it.jsonObject) }
    }

    private fun parseProduct(product: kotlinx.serialization.json.JsonObject): FoodEntry? {
        val nutriments = product["nutriments"]?.jsonObject
        fun nut(key: String) = nutriments?.get("${key}_100g")?.jsonPrimitive?.doubleOrNull

        val name = product["product_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: product["product_name_en"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null
        val kcal100g = nut("energy-kcal") ?: (nut("energy")?.let { it / 4.184 }) ?: return null

        val servingG = product["serving_quantity"]?.jsonPrimitive?.doubleOrNull ?: 100.0
        val factor = servingG / 100.0
        fun scaled(key: String) = (nut(key) ?: 0.0) * factor

        return FoodEntry(
            name = name,
            calories = (kcal100g * factor).toInt(),
            protein = scaled("proteins"),
            carbs = scaled("carbohydrates"),
            fat = scaled("fat"),
            sugar = nut("sugars")?.let { it * factor },
            fiber = nut("fiber")?.let { it * factor },
            sodium = nut("sodium")?.let { it * factor * 1000 },
            servingSizeGrams = servingG,
            source = FoodSource.MANUAL,
            mealType = MealType.currentMeal
        )
    }

    /**
     * Returns a [FoodEntry] if the barcode is found, null if not found,
     * or throws on network error.
     */
    suspend fun lookup(barcode: String): FoodEntry? {
        val url  = "https://world.openfoodfacts.org/api/v3/product/$barcode.json"
        val req  = Request.Builder().url(url).get()
            .header("User-Agent", "ChiefMunch-Android/1.0 (github.com/HectorTa1989/chiefmunch)")
            .build()

        val resp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            client.newCall(req).execute()
        }
        val body = resp.body?.string() ?: return null
        if (!resp.isSuccessful) return null

        val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(body).jsonObject
        if (root["status"]?.jsonPrimitive?.content != "success") return null

        val product   = root["product"]?.jsonObject ?: return null
        val nutriments = product["nutriments"]?.jsonObject

        fun nut(key: String) = nutriments?.get("${key}_100g")?.jsonPrimitive?.doubleOrNull

        val name     = product["product_name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                       ?: product["product_name_en"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                       ?: return null
        val kcal100g = nut("energy-kcal") ?: (nut("energy")?.let { it / 4.184 }) ?: return null

        // Default 100g serving if not specified
        val servingG = product["serving_quantity"]?.jsonPrimitive?.doubleOrNull ?: 100.0
        val factor   = servingG / 100.0

        fun scaled(key: String) = (nut(key) ?: 0.0) * factor

        return FoodEntry(
            name             = name,
            calories         = (kcal100g * factor).toInt(),
            protein          = scaled("proteins"),
            carbs            = scaled("carbohydrates"),
            fat              = scaled("fat"),
            sugar            = nut("sugars")?.let { it * factor },
            fiber            = nut("fiber")?.let { it * factor },
            sodium           = nut("sodium")?.let { it * factor * 1000 }, // g -> mg
            servingSizeGrams = servingG,
            source           = FoodSource.BARCODE,
            mealType         = MealType.currentMeal
        )
    }
}
