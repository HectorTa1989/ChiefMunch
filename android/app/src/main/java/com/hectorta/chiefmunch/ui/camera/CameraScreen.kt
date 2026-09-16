package com.hectorta.chiefmunch.ui.camera

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.models.MealType
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.camera.core.ImageAnalysis
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.hectorta.chiefmunch.services.OpenFoodFactsService

// ─────────────────────────────────────────────────────────────
// AI Photo Scanner — CameraX capture → FoodAnalysisService
// ─────────────────────────────────────────────────────────────

@Composable
fun CameraScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var isAnalyzing by remember { mutableStateOf(false) }
    var analysisProgressText by remember { mutableStateOf("Analyzing...") }

    // Dynamic scanning phase texts for the Hollywood scan animation
    val scanPhases = remember {
        listOf(
            "🔍 Detecting ingredients...",
            "📐 Estimating portion sizes...",
            "🧬 Querying nutrition database...",
            "⚡ Calculating macros...",
            "✨ Finalizing results..."
        )
    }
    var currentPhaseIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(isAnalyzing) {
        if (isAnalyzing) {
            currentPhaseIndex = 0
            while (isAnalyzing) {
                kotlinx.coroutines.delay(2200)
                currentPhaseIndex = (currentPhaseIndex + 1) % scanPhases.size
            }
        }
    }
    var analyzedEntries by remember { mutableStateOf<List<FoodEntry>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

    // Feature 2: Location context refinement
    var capturedImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var nearbyRestaurant by remember { mutableStateOf<String?>(null) }
    var isRefining by remember { mutableStateOf(false) }

    // Feature 1: AR Portion Sizing reference mode
    var isReferenceMode by remember { mutableStateOf(false) }
    var isNutritionLabelMode by remember { mutableStateOf(false) }
    var calibratedDimensions by remember { mutableStateOf<com.hectorta.chiefmunch.services.FoodDimensions?>(null) }

    // Barcode Unified Scanner States
    var scannedBarcodeEntry by remember { mutableStateOf<FoodEntry?>(null) }
    var isBarcodeLoading by remember { mutableStateOf(false) }
    var hasScannedBarcode by remember { mutableStateOf(false) }

    var locationPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    val locationLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        locationPermissionGranted = permissions.values.any { it }
    }

    // Attempt to auto-detect nearby restaurant when sheet is shown
    LaunchedEffect(analyzedEntries) {
        if (analyzedEntries.isNotEmpty() && locationPermissionGranted) {
            nearbyRestaurant = container.locationContext.detectNearbyRestaurant()?.name
        }
    }

    // Permission
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    val galleryLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            scope.launch {
                isAnalyzing = true
                analysisProgressText = "Starting..."
                error = null
                try {
                    val (compressedBytes, dimensions) = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { inputStream ->
                            val tempFile = File(context.cacheDir, "gallery_${System.currentTimeMillis()}.jpg")
                            tempFile.outputStream().use { outputStream ->
                                inputStream.copyTo(outputStream)
                            }

                            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(tempFile.absolutePath, options)

                            val maxDim = 800 // Aggressively downscale to reduce upload time
                            var inSampleSize = 1
                            while (options.outWidth / inSampleSize > maxDim || options.outHeight / inSampleSize > maxDim) {
                                inSampleSize *= 2
                            }

                            val decodeOpts = BitmapFactory.Options().apply {
                                this.inSampleSize = inSampleSize
                            }
                            val bitmap = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                                ?: throw IllegalStateException("Could not decode selected image")

                            val dims = if (isReferenceMode) {
                                kotlinx.coroutines.runBlocking {
                                    container.portionSizing.estimateFoodDimensions(bitmap)
                                }
                            } else null

                            val stream = ByteArrayOutputStream()
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 75, stream) // 75% quality keeps visual fidelity for AI
                            val bytes = stream.toByteArray()
                            bitmap.recycle()
                            tempFile.delete()
                            Pair(bytes, dims)
                        } ?: throw IllegalStateException("Could not open selected image")
                    }

                    capturedImageBytes = compressedBytes
                    calibratedDimensions = dimensions
                    val analysisList = if (isNutritionLabelMode) {
                        val labelAnalysis = container.foodAnalysis.analyzeNutritionLabel(compressedBytes)
                        listOf(labelAnalysis)
                    } else {
                        container.foodAnalysis.analyzeImage(
                            imageBytes = compressedBytes,
                            widthCm = dimensions?.widthCm,
                            heightCm = dimensions?.heightCm,
                            onProgress = { progressText ->
                                analysisProgressText = progressText
                            }
                        )
                    }
                    analyzedEntries = analysisList.map { analysis ->
                        FoodEntry(
                            name = analysis.name,
                            calories = analysis.calories,
                            protein = analysis.protein,
                            carbs = analysis.carbs,
                            fat = analysis.fat,
                            emoji = analysis.emoji,
                            sugar = analysis.sugar,
                            fiber = analysis.fiber,
                            sodium = analysis.sodium,
                            servingSizeGrams = analysis.servingSizeGrams,
                            confidence = analysis.confidence,
                            source = if (isNutritionLabelMode) com.hectorta.chiefmunch.models.FoodSource.NUTRITION_LABEL else com.hectorta.chiefmunch.models.FoodSource.SNAP_FOOD,
                            mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                        )
                    }
                } catch (e: java.net.UnknownHostException) {
                    val cachedFile = File(context.cacheDir, "offline_sync/photo_${System.currentTimeMillis()}.jpg")
                    try {
                        cachedFile.parentFile?.mkdirs()
                        capturedImageBytes?.let { cachedFile.writeBytes(it) }
                        val item = com.hectorta.chiefmunch.models.SyncQueueItem(
                            type = "photo",
                            filePath = cachedFile.absolutePath,
                            mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                        )
                        val currentQueue = container.prefs.syncQueue.first()
                        container.prefs.setSyncQueue(currentQueue + item)
                        error = "Offline mode: Saved request to pending sync queue"
                    } catch (ex: Exception) {
                        error = "No internet connection"
                    }
                } catch (e: java.io.IOException) {
                    val cachedFile = File(context.cacheDir, "offline_sync/photo_${System.currentTimeMillis()}.jpg")
                    try {
                        cachedFile.parentFile?.mkdirs()
                        capturedImageBytes?.let { cachedFile.writeBytes(it) }
                        val item = com.hectorta.chiefmunch.models.SyncQueueItem(
                            type = "photo",
                            filePath = cachedFile.absolutePath,
                            mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                        )
                        val currentQueue = container.prefs.syncQueue.first()
                        container.prefs.setSyncQueue(currentQueue + item)
                        error = "Offline mode: Saved request to pending sync queue"
                    } catch (ex: Exception) {
                        error = "Network error — please try again"
                    }
                } catch (e: android.os.NetworkOnMainThreadException) {
                    error = "Network error — please try again"
                } catch (e: IllegalStateException) {
                    error = e.message ?: "Analysis failed"
                } catch (e: Exception) {
                    error = e.message ?: "Analysis failed — check your API key in Settings"
                }
                isAnalyzing = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(AppColors.AppBg)) {
        if (hasPermission && analyzedEntries.isEmpty()) {
            CameraPreviewWithCapture(
                lifecycleOwner = lifecycleOwner,
                isNutritionLabelMode = isNutritionLabelMode,
                onModeChange = { isNutritionLabelMode = it },
                onCapture = { file ->
                    scope.launch {
                        isAnalyzing = true
                        analysisProgressText = "Starting..."
                        error = null
                        try {
                            // Resize + compress on IO thread to keep API payload small
                            val (compressedBytes, dimensions) = withContext(Dispatchers.IO) {
                                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeFile(file.absolutePath, options)

                                val maxDim = 800 // Aggressively downscale to reduce upload time
                                var inSampleSize = 1
                                while (options.outWidth / inSampleSize > maxDim || options.outHeight / inSampleSize > maxDim) {
                                    inSampleSize *= 2
                                }

                                val decodeOpts = BitmapFactory.Options().apply {
                                    this.inSampleSize = inSampleSize
                                }
                                val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                                    ?: throw IllegalStateException("Could not decode captured image")

                                // Feature 1: estimate dimensions if Reference Mode is enabled
                                val dims = if (isReferenceMode) {
                                    kotlinx.coroutines.runBlocking {
                                        container.portionSizing.estimateFoodDimensions(bitmap)
                                    }
                                } else null

                                val stream = ByteArrayOutputStream()
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 75, stream) // 75% quality keeps visual fidelity for AI
                                val bytes = stream.toByteArray()
                                bitmap.recycle()
                                file.delete()
                                Pair(bytes, dims)
                            }

                            capturedImageBytes = compressedBytes
                            calibratedDimensions = dimensions
                            val analysisList = if (isNutritionLabelMode) {
                                val labelAnalysis = container.foodAnalysis.analyzeNutritionLabel(compressedBytes)
                                listOf(labelAnalysis)
                            } else {
                                container.foodAnalysis.analyzeImage(
                                    imageBytes = compressedBytes,
                                    widthCm = dimensions?.widthCm,
                                    heightCm = dimensions?.heightCm,
                                    onProgress = { progressText ->
                                        analysisProgressText = progressText
                                    }
                                )
                            }
                            analyzedEntries = analysisList.map { analysis ->
                                FoodEntry(
                                    name = analysis.name,
                                    calories = analysis.calories,
                                    protein = analysis.protein,
                                    carbs = analysis.carbs,
                                    fat = analysis.fat,
                                    emoji = analysis.emoji,
                                    sugar = analysis.sugar,
                                    fiber = analysis.fiber,
                                    sodium = analysis.sodium,
                                    servingSizeGrams = analysis.servingSizeGrams,
                                    confidence = analysis.confidence,
                                    source = if (isNutritionLabelMode) com.hectorta.chiefmunch.models.FoodSource.NUTRITION_LABEL else com.hectorta.chiefmunch.models.FoodSource.SNAP_FOOD,
                                    mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                                )
                            }
                        } catch (e: java.net.UnknownHostException) {
                            val cachedFile = File(context.cacheDir, "offline_sync/photo_${System.currentTimeMillis()}.jpg")
                            try {
                                cachedFile.parentFile?.mkdirs()
                                capturedImageBytes?.let { cachedFile.writeBytes(it) }
                                val item = com.hectorta.chiefmunch.models.SyncQueueItem(
                                    type = "photo",
                                    filePath = cachedFile.absolutePath,
                                    mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                                )
                                val currentQueue = container.prefs.syncQueue.first()
                                container.prefs.setSyncQueue(currentQueue + item)
                                error = "Offline mode: Saved request to pending sync queue"
                            } catch (ex: Exception) {
                                error = "No internet connection"
                            }
                        } catch (e: java.io.IOException) {
                            val cachedFile = File(context.cacheDir, "offline_sync/photo_${System.currentTimeMillis()}.jpg")
                            try {
                                cachedFile.parentFile?.mkdirs()
                                capturedImageBytes?.let { cachedFile.writeBytes(it) }
                                val item = com.hectorta.chiefmunch.models.SyncQueueItem(
                                    type = "photo",
                                    filePath = cachedFile.absolutePath,
                                    mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                                )
                                val currentQueue = container.prefs.syncQueue.first()
                                container.prefs.setSyncQueue(currentQueue + item)
                                error = "Offline mode: Saved request to pending sync queue"
                            } catch (ex: Exception) {
                                error = "Network error — please try again"
                            }
                        } catch (e: android.os.NetworkOnMainThreadException) {
                            error = "Network error — please try again"
                        } catch (e: IllegalStateException) {
                            error = e.message ?: "Analysis failed"
                        } catch (e: Exception) {
                            error = e.message ?: "Analysis failed — check your API key in Settings"
                        }
                        isAnalyzing = false
                    }
                },
                onBarcode = { barcode ->
                    if (isAnalyzing || isBarcodeLoading || hasScannedBarcode) return@CameraPreviewWithCapture
                    hasScannedBarcode = true
                    scope.launch {
                        isBarcodeLoading = true
                        try {
                            val entry = OpenFoodFactsService.lookup(barcode)
                            if (entry != null) {
                                scannedBarcodeEntry = entry
                            } else {
                                scannedBarcodeEntry = FoodEntry(
                                    name = "Scanned Barcode: $barcode",
                                    calories = 0,
                                    protein = 0.0,
                                    carbs = 0.0,
                                    fat = 0.0,
                                    servingSizeGrams = 100.0,
                                    source = com.hectorta.chiefmunch.models.FoodSource.BARCODE,
                                    mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                                )
                            }
                        } catch (e: Exception) {
                            hasScannedBarcode = false
                        } finally {
                            isBarcodeLoading = false
                        }
                    }
                },
                onGalleryClick = {
                    galleryLauncher.launch("image/*")
                }
            )

            // Overlay
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                        }
                        Text(
                            if (isNutritionLabelMode) "AI Label Scanner" else "AI Photo Scanner",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    if (!isNutritionLabelMode) {
                        // Feature 1: AR Reference scale mode toggle button
                        Button(
                            onClick = { isReferenceMode = !isReferenceMode },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isReferenceMode) CyanAccent else BgSurface2,
                                contentColor = if (isReferenceMode) BgBase else TextSecondary
                            ),
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text(
                                text = if (isReferenceMode) "📏 Calibrating" else "📏 Reference Mode",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // Reference card banner instruction overlay
                if (isReferenceMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BgSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "💡 Place a credit card/standard card next to your food. We will auto-detect it to calculate real size in cm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanAccent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // ── Animated AI Scanner UI (below capture button) ─────────────────
                if (isAnalyzing || isBarcodeLoading) {
                    val infiniteTransition = rememberInfiniteTransition(label = "scan")
                    val scanProgress by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1800, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "scanBar"
                    )
                    val pulseAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.4f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(800, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "pulse"
                    )

                    // Spacer to push UI below the camera shutter button (which is ~80dp)
                    Spacer(modifier = Modifier.height(100.dp))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = BgSurface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Scanning progress bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(CyanAccent.copy(alpha = 0.15f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(scanProgress)
                                        .fillMaxHeight()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(CyanAccent.copy(alpha = 0f), CyanAccent, CyanAccent.copy(alpha = 0f))
                                            )
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            // Animated phase text
                            AnimatedContent(
                                targetState = if (isBarcodeLoading) "🔍 Looking up barcode..." else scanPhases[currentPhaseIndex],
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(400)) togetherWith fadeOut(animationSpec = tween(400))
                                },
                                label = "phaseText"
                            ) { phase ->
                                Text(
                                    text = phase,
                                    color = CyanAccent.copy(alpha = pulseAlpha),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }

        if (analyzedEntries.isNotEmpty()) {
            FoodResultSheet(
                entries = analyzedEntries,
                capturedImageBytes = capturedImageBytes,
                nearbyRestaurant = nearbyRestaurant,
                isRefining = isRefining,
                onRefineClick = {
                    scope.launch {
                        if (!locationPermissionGranted) {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            isRefining = true
                            try {
                                val restaurant = container.locationContext.detectNearbyRestaurant()
                                nearbyRestaurant = restaurant?.name
                                if (restaurant != null) {
                                    val bytes = capturedImageBytes
                                    if (bytes != null) {
                                        val refinedList = container.foodAnalysis.analyzeImageWithContext(bytes, restaurant.name)
                                        analyzedEntries = refinedList.map { refined ->
                                            FoodEntry(
                                                name             = refined.name,
                                                calories         = refined.calories,
                                                protein          = refined.protein,
                                                carbs            = refined.carbs,
                                                fat              = refined.fat,
                                                emoji            = refined.emoji,
                                                sugar            = refined.sugar,
                                                fiber            = refined.fiber,
                                                sodium           = refined.sodium,
                                                servingSizeGrams = refined.servingSizeGrams,
                                                confidence       = refined.confidence,
                                                source           = com.hectorta.chiefmunch.models.FoodSource.SNAP_FOOD,
                                                mealType         = com.hectorta.chiefmunch.models.MealType.currentMeal
                                            )
                                        }
                                    } else {
                                        Toast.makeText(context, "Image data lost — take photo again", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    Toast.makeText(context, "No nearby restaurant detected", Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, "Refinement failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                            } finally {
                                isRefining = false
                            }
                        }
                    }
                },
                calibratedDimensions = calibratedDimensions,
                onLog = { toLog ->
                    scope.launch {
                        toLog.forEach { entry ->
                            container.foodRepository.addEntry(entry)
                        }
                        val itemsText = if (toLog.size == 1) "item" else "items"
                        Toast.makeText(context, "${toLog.size} $itemsText logged successfully", Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                },
                onRetake = {
                    analyzedEntries = emptyList()
                    capturedImageBytes = null
                    nearbyRestaurant = null
                    calibratedDimensions = null
                    error = null
                }
            )
        }

        scannedBarcodeEntry?.let { entry ->
            BarcodeResultDialog(
                entry = entry,
                onSave = {
                    scope.launch {
                        container.foodRepository.addEntry(entry.copy(source = com.hectorta.chiefmunch.models.FoodSource.BARCODE))
                        Toast.makeText(context, "${entry.name} logged successfully", Toast.LENGTH_SHORT).show()
                        scannedBarcodeEntry = null
                        hasScannedBarcode = false
                        onBack()
                    }
                },
                onDismiss = {
                    scannedBarcodeEntry = null
                    hasScannedBarcode = false
                }
            )
        }
    }
}

@Composable
private fun CameraPreviewWithCapture(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    isNutritionLabelMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    onCapture: (File) -> Unit,
    onBarcode: (String) -> Unit,
    onGalleryClick: () -> Unit
) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val scanner = remember { BarcodeScanning.getClient() }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(executor) @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class) { imageProxy ->
                                val mediaImage = imageProxy.image ?: run { imageProxy.close(); return@setAnalyzer }
                                val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                scanner.process(image)
                                    .addOnSuccessListener { barcodes ->
                                        barcodes.firstOrNull()?.rawValue?.let { onBarcode(it) }
                                    }
                                    .addOnCompleteListener { imageProxy.close() }
                            }
                        }
                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture,
                            imageAnalysis
                        )
                    } catch (_: Exception) {}
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Bottom UI containing Capture button, Gallery button and Mode Switcher
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Mode Switcher Row
            Row(
                modifier = Modifier
                    .background(BgSurface.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI SNAP",
                    color = if (!isNutritionLabelMode) CyanAccent else TextSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { onModeChange(false) }
                )
                Text(
                    text = "NUTRITION LABEL",
                    color = if (isNutritionLabelMode) CyanAccent else TextSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { onModeChange(true) }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Gallery button on the left
                IconButton(
                    onClick = onGalleryClick,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 48.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(BgSurface.copy(alpha = 0.8f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Photo,
                        contentDescription = "Gallery",
                        tint = TextPrimary
                    )
                }

                // Capture button in center
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(CyanAccent)
                        .clickable {
                            val file = File(context.cacheDir, "photo_${System.currentTimeMillis()}.jpg")
                            val output = androidx.camera.core.ImageCapture.OutputFileOptions.Builder(file).build()
                            imageCapture.takePicture(
                                output,
                                executor,
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                        onCapture(file)
                                    }
                                    override fun onError(exception: ImageCaptureException) {
                                        // handled in caller
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Capture", tint = BgBase, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// FoodResultSheet — premium result screen
//
// UX pattern from MyFitnessPal / Lose It! / Cronometer:
//   1. Food emoji + name hero
//   2. Big bold calorie number (primary stat)
//   3. Animated macro bars (protein / carbs / fat)
//   4. Secondary nutrients pill grid (sugar / fiber / sodium)
//   5. Quantity stepper (0.5 increments)
//   6. Meal-type chip picker
//   7. "Log" + "Retake Photo" sticky CTAs
// ─────────────────────────────────────────────────────────────

@Composable
private fun FoodResultSheet(
    entries: List<FoodEntry>,
    capturedImageBytes: ByteArray?,
    nearbyRestaurant: String?,
    isRefining: Boolean,
    onRefineClick: () -> Unit,
    calibratedDimensions: com.hectorta.chiefmunch.services.FoodDimensions?,
    onLog: (List<FoodEntry>) -> Unit,
    onRetake: () -> Unit
) {
    var selectedMeal by remember { mutableStateOf(MealType.currentMeal) }

    // Track states of items
    val checkedMap = remember(entries) {
        mutableStateMapOf<String, Boolean>().apply {
            entries.forEach { this[it.id.toString()] = true }
        }
    }
    val quantityMap = remember(entries) {
        mutableStateMapOf<String, Float>().apply {
            entries.forEach { this[it.id.toString()] = 1f }
        }
    }
    val editedMap = remember(entries) {
        mutableStateMapOf<String, FoodEntry>().apply {
            entries.forEach { this[it.id.toString()] = it }
        }
    }

    var editingEntryId by remember { mutableStateOf<String?>(null) }

    // Calculate totals of selected items
    var totalCalories = 0
    var totalProtein = 0.0
    var totalCarbs = 0.0
    var totalFat = 0.0
    var totalSugar: Double? = null
    var totalFiber: Double? = null
    var totalSodium: Double? = null

    entries.forEach { item ->
        val idStr = item.id.toString()
        if (checkedMap[idStr] == true) {
            val q = quantityMap[idStr] ?: 1f
            val baseItem = editedMap[idStr] ?: item
            totalCalories += (baseItem.calories * q).toInt()
            totalProtein += baseItem.protein * q
            totalCarbs += baseItem.carbs * q
            totalFat += baseItem.fat * q
            baseItem.sugar?.let { totalSugar = (totalSugar ?: 0.0) + it * q }
            baseItem.fiber?.let { totalFiber = (totalFiber ?: 0.0) + it * q }
            baseItem.sodium?.let { totalSodium = (totalSodium ?: 0.0) + it * q }
        }
    }

    // Caloric contribution for bar widths
    val macroTotal = (totalProtein * 4 + totalCarbs * 4 + totalFat * 9).coerceAtLeast(1.0)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 136.dp)
        ) {
            // Hero section: captured image or platter emoji, and grand total calories
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(BgSurface, AppColors.AppBg)
                            )
                        )
                        .padding(top = 32.dp, bottom = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (capturedImageBytes != null) {
                            val bitmap = remember(capturedImageBytes) {
                                BitmapFactory.decodeByteArray(capturedImageBytes, 0, capturedImageBytes.size)
                            }
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Food Image",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(150.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .border(2.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                                )
                            } else {
                                Text(text = "🍱", fontSize = 72.sp)
                            }
                        } else {
                            Text(text = "🍱", fontSize = 72.sp)
                        }

                        Spacer(Modifier.height(14.dp))

                        Text(
                            text = "$totalCalories",
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontWeight = FontWeight.Black,
                                color = CyanAccent,
                                fontSize = 72.sp
                            )
                        )
                        Text(
                            text = "TOTAL CALORIES",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = TextMuted,
                                letterSpacing = 4.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }

            // Macro progress bars
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(BgSurface)
                        .border(1.dp, BgOverlay, RoundedCornerShape(18.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        "Macronutrients Summary",
                        style = MaterialTheme.typography.labelLarge.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        MacroBar(label = "Protein", grams = totalProtein, ratio = (totalProtein * 4 / macroTotal).toFloat(), color = Color(0xFF34D399))
                        MacroBar(label = "Carbs",   grams = totalCarbs, ratio = (totalCarbs * 4 / macroTotal).toFloat(), color = Color(0xFF60A5FA))
                        MacroBar(label = "Fat",     grams = totalFat,  ratio = (totalFat  * 9 / macroTotal).toFloat(), color = Color(0xFFFBBF24))
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Reference calibrating (physical dimensions banner)
            if (calibratedDimensions != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(BgSurface)
                            .border(1.dp, CyanAccent.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "📏 AR Portion Calibration",
                            style = MaterialTheme.typography.labelLarge.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                        )
                        Text(
                            "Estimated size: %.1f cm × %.1f cm".format(
                                calibratedDimensions.widthCm,
                                calibratedDimensions.heightCm
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimary)
                        )
                        Text(
                            "Portion volume and calorie density calibrated using reference object scaling.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            // Location Context refinement
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(BgSurface)
                        .border(1.dp, BgOverlay, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Location Context",
                            style = MaterialTheme.typography.labelLarge.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                        )
                        if (isRefining) {
                            CircularProgressIndicator(color = CyanAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (isRefining) {
                        Text(
                            "Analyzing menu & refining nutritional estimates...",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        val btnText = if (nearbyRestaurant != null) "Refine as $nearbyRestaurant menu item" else "Refine with Location"
                        Button(
                            onClick = onRefineClick,
                            colors = ButtonDefaults.buttonColors(containerColor = CyanAccentBg, contentColor = CyanAccent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(btnText, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        Spacer(Modifier.height(6.dp))
                        val infoText = if (nearbyRestaurant != null) {
                            "Found near: $nearbyRestaurant. Tap above to cross-reference menu items."
                        } else {
                            "Detect if you are at a restaurant to match with specific menu items."
                        }
                        Text(
                            infoText,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Secondary nutrients summary (Sugar, Fiber, Sodium)
            val hasSecondary = totalSugar != null || totalFiber != null || totalSodium != null
            if (hasSecondary) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(BgSurface)
                            .border(1.dp, BgOverlay, RoundedCornerShape(18.dp))
                            .padding(20.dp)
                    ) {
                        Text(
                            "More Details Summary",
                            style = MaterialTheme.typography.labelLarge.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            totalSugar?.let  { NutrientChip("Sugar",  "%.1f g".format(it), Modifier.weight(1f)) }
                            totalFiber?.let  { NutrientChip("Fiber",  "%.1f g".format(it), Modifier.weight(1f)) }
                            totalSodium?.let { NutrientChip("Sodium", "%.0f mg".format(it), Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            // Items checklist header
            item {
                Text(
                    text = "Detected Items",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
            }

            // Items checklist cards
            items(entries.size) { index ->
                val originalItem = entries[index]
                val idStr = originalItem.id.toString()
                val currentItem = editedMap[idStr] ?: originalItem
                val checked = checkedMap[idStr] ?: true
                val qty = quantityMap[idStr] ?: 1f

                Card(
                    colors = CardDefaults.cardColors(containerColor = BgSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { checkedMap[idStr] = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = CyanAccent,
                                    uncheckedColor = TextMuted
                                )
                            )
                            Text(
                                currentItem.emoji ?: "🍽️",
                                fontSize = 28.sp,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                                Text(
                                    currentItem.name,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    "P: ${(currentItem.protein * qty).toInt()}g • C: ${(currentItem.carbs * qty).toInt()}g • F: ${(currentItem.fat * qty).toInt()}g",
                                    color = TextMuted,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                currentItem.servingSizeGrams?.let { grams ->
                                    Text(
                                        text = "~${(grams * qty).toInt()} g portion",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyanAccent
                                    )
                                }
                                currentItem.confidence?.let { conf ->
                                    val (badgeText, badgeColor) = when {
                                        conf >= 0.85 -> Pair("High Confidence 🟢", Color(0xFF34D399))
                                        conf >= 0.6  -> Pair("Medium Confidence 🟡", Color(0xFFFBBF24))
                                        else         -> Pair("Low Confidence 🔴", Color(0xFFF87171))
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = badgeColor
                                    )
                                }
                            }
                            Text(
                                "${(currentItem.calories * qty).toInt()} kcal",
                                color = CyanAccent,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        if (checked) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                // Stepper
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BgSurface2,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clickable {
                                                if (qty > 0.5f) {
                                                    quantityMap[idStr] = (qty - 0.5f).coerceAtLeast(0.5f)
                                                }
                                            },
                                        border = BorderStroke(1.dp, BgOverlay)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("-", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        }
                                    }
                                    Text(
                                        text = "${"%.1f".format(qty)}x",
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BgSurface2,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clickable {
                                                quantityMap[idStr] = qty + 0.5f
                                            },
                                        border = BorderStroke(1.dp, BgOverlay)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("+", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        }
                                    }
                                }

                                // Edit button
                                Text(
                                    "Edit Details",
                                    color = CyanAccent,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { editingEntryId = idStr }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Meal type picker
            item {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(BgSurface)
                        .border(1.dp, BgOverlay, RoundedCornerShape(18.dp))
                        .padding(20.dp)
                ) {
                    Text(
                        "Add to Meal",
                        style = MaterialTheme.typography.labelLarge.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MealType.entries.forEach { meal ->
                            val active = meal == selectedMeal
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = if (active) CyanAccent else BgSurface2,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedMeal = meal }
                            ) {
                                Text(
                                    text = meal.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        color = if (active) BgBase else TextMuted
                                    ),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 11.dp, horizontal = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sticky bottom CTAs
        val checkedCount = entries.count { checkedMap[it.id.toString()] == true }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, AppColors.AppBg.copy(alpha = 0.95f), AppColors.AppBg)
                    )
                )
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val toSave = entries.filter { checkedMap[it.id.toString()] == true }.map { item ->
                        val idStr = item.id.toString()
                        val q = quantityMap[idStr] ?: 1f
                        val current = editedMap[idStr] ?: item
                        current.copy(
                            calories = (current.calories * q).toInt(),
                            protein = current.protein * q,
                            carbs = current.carbs * q,
                            fat = current.fat * q,
                            sugar = current.sugar?.let { it * q },
                            fiber = current.fiber?.let { it * q },
                            sodium = current.sodium?.let { it * q },
                            servingSizeGrams = current.servingSizeGrams?.let { it * q },
                            mealType = selectedMeal
                        )
                    }
                    onLog(toSave)
                },
                enabled = checkedCount > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
            ) {
                val btnLabel = if (checkedCount == 1) "Log 1 Item" else "Log $checkedCount Items"
                Text(
                    "$btnLabel • $totalCalories kcal",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold)
                )
            }
            OutlinedButton(
                onClick = onRetake,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                border = BorderStroke(1.dp, BgOverlay),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Retake Photo", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }

    // Edit Item Dialog
    editingEntryId?.let { idStr ->
        val itemToEdit = editedMap[idStr] ?: return@let
        var editableName by remember { mutableStateOf(itemToEdit.name) }
        var editableCalories by remember { mutableStateOf(itemToEdit.calories.toString()) }
        var editableProtein by remember { mutableStateOf(itemToEdit.protein.toString()) }
        var editableCarbs by remember { mutableStateOf(itemToEdit.carbs.toString()) }
        var editableFat by remember { mutableStateOf(itemToEdit.fat.toString()) }

        AlertDialog(
            onDismissRequest = { editingEntryId = null },
            title = { Text("Edit Item", color = TextPrimary, fontWeight = FontWeight.Bold) },
            containerColor = BgSurface,
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editableName,
                        onValueChange = { editableName = it },
                        label = { Text("Name", color = TextSecondary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = BgSurface2,
                            unfocusedContainerColor = BgSurface2
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editableCalories,
                        onValueChange = { editableCalories = it },
                        label = { Text("Calories (kcal)", color = TextSecondary) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanAccent,
                            unfocusedBorderColor = BgOverlay,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = BgSurface2,
                            unfocusedContainerColor = BgSurface2
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editableProtein,
                            onValueChange = { editableProtein = it },
                            label = { Text("Protein (g)", color = TextSecondary) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = BgOverlay,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = BgSurface2,
                                unfocusedContainerColor = BgSurface2
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editableCarbs,
                            onValueChange = { editableCarbs = it },
                            label = { Text("Carbs (g)", color = TextSecondary) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = BgOverlay,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = BgSurface2,
                                unfocusedContainerColor = BgSurface2
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editableFat,
                            onValueChange = { editableFat = it },
                            label = { Text("Fat (g)", color = TextSecondary) },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = BgOverlay,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedContainerColor = BgSurface2,
                                unfocusedContainerColor = BgSurface2
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val calories = editableCalories.toIntOrNull() ?: itemToEdit.calories
                        val protein = editableProtein.toDoubleOrNull() ?: itemToEdit.protein
                        val carbs = editableCarbs.toDoubleOrNull() ?: itemToEdit.carbs
                        val fat = editableFat.toDoubleOrNull() ?: itemToEdit.fat

                        editedMap[idStr] = itemToEdit.copy(
                            name = editableName,
                            calories = calories,
                            protein = protein,
                            carbs = carbs,
                            fat = fat
                        )
                        editingEntryId = null
                    }
                ) {
                    Text("Save", color = CyanAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntryId = null }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}

// ── Animated macro bar row
@Composable
private fun MacroBar(label: String, grams: Double, ratio: Float, color: Color) {
    val animRatio by animateFloatAsState(
        targetValue  = ratio.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label        = "macro_$label"
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary))
            Text(
                "%.1f g".format(grams),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = color)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(BgSurface3)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animRatio)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}

// ── Nutrient detail pill
@Composable
private fun NutrientChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(BgSurface2)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.ExtraBold, color = TextPrimary)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
private fun BarcodeResultDialog(
    entry: FoodEntry,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSurface,
        title = { Text(entry.name, color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("%.0f kcal".format(entry.calories.toDouble()), color = CyanAccent, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Protein: %.1fg".format(entry.protein), color = TextSecondary)
                Text("Carbs: %.1fg".format(entry.carbs), color = TextSecondary)
                Text("Fat: %.1fg".format(entry.fat), color = TextSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text("Save", color = CyanAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextMuted) }
        }
    )
}
