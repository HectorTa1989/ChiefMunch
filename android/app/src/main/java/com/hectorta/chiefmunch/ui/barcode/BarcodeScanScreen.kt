package com.hectorta.chiefmunch.ui.barcode

import android.Manifest
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
import com.hectorta.chiefmunch.services.OpenFoodFactsService
import com.hectorta.chiefmunch.ui.theme.*
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

// ─────────────────────────────────────────────────────────────
// Barcode Scan — CameraX + ML Kit → Open Food Facts lookup
// ─────────────────────────────────────────────────────────────

@Composable
fun BarcodeScanScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var scannedEntry by remember { mutableStateOf<FoodEntry?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var hasScanned by remember { mutableStateOf(false) }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.AppBg)
    ) {
        if (hasPermission && scannedEntry == null) {
            CameraPreview(
                lifecycleOwner = lifecycleOwner,
                onBarcode = { barcode ->
                    if (hasScanned) return@CameraPreview
                    hasScanned = true
                    scope.launch {
                        isLoading = true
                        try {
                            val entry = OpenFoodFactsService.lookup(barcode)
                            if (entry != null) {
                                scannedEntry = entry
                            } else {
                                scannedEntry = FoodEntry(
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
                            error = e.message ?: "Lookup failed"
                            hasScanned = false
                        }
                        isLoading = false
                    }
                }
            )

            // Overlay UI
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Text(
                        "Scan Barcode",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isLoading) {
                    CircularProgressIndicator(
                        color = CyanAccent,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        // Result dialog
        scannedEntry?.let { entry ->
            BarcodeResultDialog(
                entry = entry,
                onSave = {
                    scope.launch {
                        container.foodRepository.addEntry(entry)
                        Toast.makeText(context, "${entry.name} added", Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                },
                onDismiss = {
                    scannedEntry = null
                    error = null
                    hasScanned = false
                }
            )
        }
    }
}

@Composable
private fun CameraPreview(
    lifecycleOwner: LifecycleOwner,
    onBarcode: (String) -> Unit
) {
    val context = LocalContext.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }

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
                        imageAnalysis
                    )
                } catch (_: Exception) {}
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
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
