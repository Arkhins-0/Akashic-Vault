package com.arkhins.akashic.platform

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NoPhotography
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.arkhins.akashic.ui.components.BackButton
import com.arkhins.akashic.ui.components.MainButton
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun QrScanner(platform: AndroidPlatform, onResult: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    // The camera fills the screen wherever it opens (codes, IDs, vehicles), so the tab bar steps aside.
    val bar = com.arkhins.akashic.ui.components.LocalBar.current
    if (bar != null) androidx.compose.runtime.DisposableEffect(bar) { bar.forms++; onDispose { bar.forms-- } }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        platform.externalScreenOpen = false
        granted = ok; asked = true
    }
    LaunchedEffect(Unit) {
        if (!granted) { platform.externalScreenOpen = true; launcher.launch(Manifest.permission.CAMERA) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraPreview(onResult)
            // Viewfinder
            Box(
                Modifier.align(Alignment.Center).size(260.dp)
                    .border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp)),
            )
            Text(
                "Point at a 2FA QR code",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 64.dp),
            )
        } else if (asked) {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(Icons.Rounded.NoPhotography, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Camera access is off", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "Allow the camera to scan QR codes, or choose a QR image instead.",
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center,
                )
                MainButton("Allow camera", Modifier.fillMaxWidth()) { platform.externalScreenOpen = true; launcher.launch(Manifest.permission.CAMERA) }
            }
        }
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 16.dp, top = 16.dp)) {
            // The chevron uses onBackground; force white over the camera.
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(onBackground = Color.White)) { BackButton(onClose) }
        }
    }
}

@Suppress("DEPRECATION") // LocalLifecycleOwner moved to lifecycle-runtime-compose; same object.
@Composable
private fun CameraPreview(onResult: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val done = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
    }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            // Full HD frames: CameraX's own 640x480 is too coarse for a dense QR such as Aadhaar's Secure QR.
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    androidx.camera.core.resolutionselector.ResolutionSelector.Builder().setResolutionStrategy(
                        androidx.camera.core.resolutionselector.ResolutionStrategy(
                            android.util.Size(1920, 1080),
                            androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    ).build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { proxy ->
                val media = proxy.image
                if (media == null || done.get()) { proxy.close(); return@setAnalyzer }
                val input = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                scanner.process(input)
                    .addOnSuccessListener { codes ->
                        val text = codes.firstNotNullOfOrNull { it.rawValue }
                        if (text != null && done.compareAndSet(false, true)) onResult(text)
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            runCatching {
                provider.unbindAll()
                val camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                // A tap focuses there: a small, dense code held close needs it.
                previewView.setOnTouchListener { v, e ->
                    if (e.action == android.view.MotionEvent.ACTION_UP) {
                        val point = previewView.meteringPointFactory.createPoint(e.x, e.y)
                        runCatching { camera.cameraControl.startFocusAndMetering(androidx.camera.core.FocusMeteringAction.Builder(point).build()) }
                        v.performClick()
                    }
                    true
                }
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            executor.shutdown()
            scanner.close()
        }
    }

    AndroidView({ previewView }, Modifier.fillMaxSize())
}
