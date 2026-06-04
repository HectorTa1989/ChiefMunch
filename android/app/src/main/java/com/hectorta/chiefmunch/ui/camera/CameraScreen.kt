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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.hectorta.chiefmunch.AppContainer
import com.hectorta.chiefmunch.models.FoodEntry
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
                            val compressedBytes = withContext(Dispatchers.IO) {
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

                                val stream = ByteArrayOutputStream()
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
                                val bytes = stream.toByteArray()
                                bitmap.recycle()
                                file.delete()
                                bytes
                            }

                            val analysis = container.foodAnalysis.analyzeImage(compressedBytes)
                            analyzedEntry = FoodEntry(
                                name = analysis.name,
                                calories = analysis.calories,
                                protein = analysis.protein,
                                carbs = analysis.carbs,
                                fat = analysis.fat,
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
            AnalysisResultDialog(
                entry = entry,
                onSave = {
                    scope.launch {
                        container.foodRepository.addEntry(entry)
                        Toast.makeText(context, "${entry.name} added", Toast.LENGTH_SHORT).show()
                        onBack()
                    }
                },
                onDismiss = {
                    analyzedEntry = null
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

@Composable
private fun AnalysisResultDialog(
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
