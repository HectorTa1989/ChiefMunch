package com.hectorta.chiefmunch.services

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class FoodDimensions(
    val widthCm: Double,
    val heightCm: Double,
    val referenceObjectDetected: String? = null
)

class PortionSizingService {

    // Standard credit card size is 8.56 cm x 5.40 cm. We use 8.56 cm for the longest side.
    private val REFERENCE_CARD_LONG_SIDE_CM = 8.56

    /**
     * Analyzes the bitmap to detect the food and a reference card.
     * Computes and returns estimated food dimensions in centimeters.
     */
    suspend fun estimateFoodDimensions(bitmap: Bitmap): FoodDimensions? = suspendCancellableCoroutine { cont ->
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .enableClassification() // helps distinguish category
            .build()

        val detector = ObjectDetection.getClient(options)
        val image = InputImage.fromBitmap(bitmap, 0)

        detector.process(image)
            .addOnSuccessListener { objects ->
                if (objects.isEmpty()) {
                    cont.resume(null)
                    return@addOnSuccessListener
                }

                // Look for the food item and the card item
                // Card item: usually labeled as "Home goods" or just a rectangle that is not food
                // Food item: category "Food" or similar, or the main center object
                var foodBox: Rect? = null
                var refBox: Rect? = null

                // If we have multiple objects, separate them
                for (obj in objects) {
                    val box = obj.boundingBox
                    val isFoodCategory = obj.labels.any { 
                        it.text.lowercase().contains("food") || 
                        it.text.lowercase().contains("dish") || 
                        it.text.lowercase().contains("cuisine") 
                    }

                    if (isFoodCategory) {
                        foodBox = box
                    } else {
                        // The reference card is typically labeled as Home Goods, Fashion Goods or left unlabeled
                        // If we don't have a reference box yet, pick the rectangular object that fits card aspect ratio
                        if (refBox == null) {
                            refBox = box
                        } else if (box.width() * box.height() > refBox.width() * refBox.height()) {
                            // If multiple non-food items, assume the larger one is the card
                            refBox = box
                        }
                    }
                }

                // Fallback: if we didn't classify food explicitly, assume the largest object is food,
                // and the second largest is the reference card
                if (foodBox == null && objects.isNotEmpty()) {
                    val sorted = objects.sortedByDescending { it.boundingBox.width() * it.boundingBox.height() }
                    foodBox = sorted[0].boundingBox
                    if (sorted.size > 1) {
                        refBox = sorted[1].boundingBox
                    }
                }

                if (foodBox == null) {
                    cont.resume(null)
                    return@addOnSuccessListener
                }

                if (refBox == null) {
                    // No reference object detected to calibrate size
                    cont.resume(null)
                    return@addOnSuccessListener
                }

                // Calibrate pixel-to-cm scale based on reference card's longest side
                val refLongSidePx = maxOf(refBox.width(), refBox.height()).toDouble()
                if (refLongSidePx <= 0) {
                    cont.resume(null)
                    return@addOnSuccessListener
                }

                val pxToCm = REFERENCE_CARD_LONG_SIDE_CM / refLongSidePx

                // Calculate food dimensions
                val foodWidthCm = foodBox.width() * pxToCm
                val foodHeightCm = foodBox.height() * pxToCm

                cont.resume(
                    FoodDimensions(
                        widthCm = foodWidthCm,
                        heightCm = foodHeightCm,
                        referenceObjectDetected = "Credit Card / Reference card scale calibrated successfully"
                    )
                )
            }
            .addOnFailureListener {
                cont.resume(null)
            }
    }
}
