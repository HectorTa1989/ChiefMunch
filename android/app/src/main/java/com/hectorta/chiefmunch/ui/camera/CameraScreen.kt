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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
    var analyzedEntry by remember { mutableStateOf<FoodEntry?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Feature 2: Location context refinement
    var capturedImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var nearbyRestaurant by remember { mutableStateOf<String?>(null) }
    var isRefining by remember { mutableStateOf(false) }

    // Feature 1: AR Portion Sizing reference mode
    var isReferenceMode by remember { mutableStateOf(false) }
    var calibratedDimensions by remember { mutableStateOf<com.hectorta.chiefmunch.services.FoodDimensions?>(null) }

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
    LaunchedEffect(analyzedEntry) {
        if (analyzedEntry != null && locationPermissionGranted) {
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

    Box(modifier = Modifier.fillMaxSize().background(AppColors.AppBg)) {
        if (hasPermission && analyzedEntry == null) {
            CameraPreviewWithCapture(
                lifecycleOwner = lifecycleOwner,
                onCapture = { file ->
                    scope.launch {
                        isAnalyzing = true
                        error = null
                        try {
                            // Resize + compress on IO thread to keep API payload small
                            val (compressedBytes, dimensions) = withContext(Dispatchers.IO) {
                                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeFile(file.absolutePath, options)

                                val maxDim = 1024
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
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                                val bytes = stream.toByteArray()
                                bitmap.recycle()
                                file.delete()
                                Pair(bytes, dims)
                            }

                            capturedImageBytes = compressedBytes
                            calibratedDimensions = dimensions
                            val analysis = container.foodAnalysis.analyzeImage(
                                compressedBytes,
                                dimensions?.widthCm,
                                dimensions?.heightCm
                            )
                            analyzedEntry = FoodEntry(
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
                                source = com.hectorta.chiefmunch.models.FoodSource.SNAP_FOOD,
                                mealType = com.hectorta.chiefmunch.models.MealType.currentMeal
                            )
                        } catch (e: java.net.UnknownHostException) {
                            error = "No internet connection"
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
                            "AI Photo Scanner",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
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
                if (isAnalyzing) {
                    CircularProgressIndicator(color = CyanAccent, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Analyzing...", color = CyanAccent, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(modifier = Modifier.height(80.dp))
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(modifier = Modifier.height(80.dp))
                }
            }
        }

        analyzedEntry?.let { entry ->
            FoodResultSheet(
                entry = entry,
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
                                        val refined = container.foodAnalysis.analyzeImageWithContext(bytes, restaurant.name)
                                        analyzedEntry = FoodEntry(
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
                                            source           = com.hectorta.chiefmunch.models.FoodSource.SNAP_FOOD,
                                            mealType         = entry.mealType
                                        )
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
                onLog = { mealType, qty ->
                    scope.launch {
                        // Scale macros by quantity before saving
                        val scaled = entry.copy(
                            calories        = (entry.calories * qty).toInt(),
                            protein         = entry.protein * qty,
                            carbs           = entry.carbs   * qty,
                            fat             = entry.fat     * qty,
                            sugar           = entry.sugar?.let  { it * qty },
                            fiber           = entry.fiber?.let  { it * qty },
                            sodium          = entry.sodium?.let { it * qty },
                            servingSizeGrams= entry.servingSizeGrams?.let { it * qty },
                            mealType        = mealType
                        )
                        container.foodRepository.addEntry(scaled)
                        Toast.makeText(context, "${entry.name} added to ${mealType.displayName}", Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                },
                onRetake = {
                    analyzedEntry = null
                    capturedImageBytes = null
                    nearbyRestaurant = null
                    calibratedDimensions = null
                    error = null
                }
            )
        }
    }
}

@Composable
private fun CameraPreviewWithCapture(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onCapture: (File) -> Unit
) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture
                        )
                    } catch (_: Exception) {}
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Capture button
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 64.dp)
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
    entry: FoodEntry,
    nearbyRestaurant: String?,
    isRefining: Boolean,
    onRefineClick: () -> Unit,
    calibratedDimensions: com.hectorta.chiefmunch.services.FoodDimensions?,
    onLog: (mealType: MealType, quantity: Float) -> Unit,
    onRetake: () -> Unit
) {
    var selectedMeal by remember { mutableStateOf(entry.mealType) }
    var quantity by remember { mutableStateOf(1f) }

    val kcal = (entry.calories * quantity).toInt()
    val prot = entry.protein * quantity
    val carb = entry.carbs   * quantity
    val fat  = entry.fat     * quantity

    // Caloric contribution for bar widths
    val macroTotal = (prot * 4 + carb * 4 + fat * 9).coerceAtLeast(1.0)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 136.dp)
        ) {

            // ── Hero card: emoji + name + serving size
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
                        Text(
                            text = entry.emoji ?: "🍽️",
                            fontSize = 72.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = TextPrimary
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 28.dp)
                        )
                        entry.servingSizeGrams?.let { grams ->
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = CyanAccentBg
                            ) {
                                Text(
                                    text = "~${(grams * quantity).toInt()} g per serving",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanAccent,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── Big calorie number
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "$kcal",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontWeight = FontWeight.Black,
                            color = CyanAccent,
                            fontSize = 72.sp
                        )
                    )
                    Text(
                        text = "CALORIES",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = TextMuted,
                            letterSpacing = 4.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            // ── Quantity stepper
            item {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(BgSurface)
                        .border(1.dp, BgOverlay, RoundedCornerShape(16.dp))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Servings", style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary, fontWeight = FontWeight.SemiBold))
                        Text("Tap ± to adjust portion", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledIconButton(
                            onClick = { if (quantity > 0.5f) quantity = (quantity - 0.5f).coerceAtLeast(0.5f) },
                            modifier = Modifier.size(36.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = BgSurface2, contentColor = TextPrimary)
                        ) { Text("−", style = MaterialTheme.typography.titleMedium) }

                        Text(
                            text = if (quantity % 1f == 0f) quantity.toInt().toString() else "%.1f".format(quantity),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = TextPrimary),
                            modifier = Modifier.widthIn(min = 36.dp),
                            textAlign = TextAlign.Center
                        )

                        FilledIconButton(
                            onClick = { quantity += 0.5f },
                            modifier = Modifier.size(36.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = CyanAccent, contentColor = BgBase)
                        ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // ── Macro bars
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
                        "Macronutrients",
                        style = MaterialTheme.typography.labelLarge.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                    )
                    MacroBar(label = "Protein", grams = prot, ratio = (prot * 4 / macroTotal).toFloat(), color = Color(0xFF34D399))
                    MacroBar(label = "Carbs",   grams = carb, ratio = (carb * 4 / macroTotal).toFloat(), color = Color(0xFF60A5FA))
                    MacroBar(label = "Fat",     grams = fat,  ratio = (fat  * 9 / macroTotal).toFloat(), color = Color(0xFFFBBF24))
                }
                Spacer(Modifier.height(14.dp))
            }

            // ── Feature 1: Calibrated dimensions display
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

            // ── Feature 2: Restaurant context refinement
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
                            "Analyzing menu & refining nutritional estimate...",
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

            // ── Secondary nutrients
            val hasSecondary = entry.sugar != null || entry.fiber != null || entry.sodium != null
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
                            "More Details",
                            style = MaterialTheme.typography.labelLarge.copy(color = CyanAccent, letterSpacing = 1.5.sp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            entry.sugar?.let  { NutrientChip("Sugar",  "%.1f g".format(it * quantity), Modifier.weight(1f)) }
                            entry.fiber?.let  { NutrientChip("Fiber",  "%.1f g".format(it * quantity), Modifier.weight(1f)) }
                            entry.sodium?.let { NutrientChip("Sodium", "%.0f mg".format(it * quantity), Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            // ── Meal type picker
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

        // ── Sticky bottom CTAs
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f    to Color.Transparent,
                        0.3f  to AppColors.AppBg
                    )
                )
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onLog(selectedMeal, quantity) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgBase),
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
            ) {
                Text(
                    "Log to ${selectedMeal.displayName}",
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
