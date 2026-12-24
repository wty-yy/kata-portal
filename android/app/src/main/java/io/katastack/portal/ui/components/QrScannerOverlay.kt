package io.katastack.portal.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.katastack.portal.qr.PairingParser
import io.katastack.portal.qr.QrAnalyzer
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalTheme
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun QrScannerOverlay(
    isPairing: Boolean,
    pairingError: String?,
    onQrScanned: (String) -> Unit,
    onDismiss: () -> Unit,
    onManualEntry: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors

    BackHandler(onBack = onDismiss)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var invalidCodeWarning by remember { mutableStateOf<String?>(null) }
    val handledCode = remember { AtomicBoolean(false) }
    val isPairingAtomic = remember { AtomicBoolean(isPairing) }
    val currentOnQrScanned by rememberUpdatedState(onQrScanned)
    val currentStrings by rememberUpdatedState(strings)

    LaunchedEffect(isPairing) {
        isPairingAtomic.set(isPairing)
    }

    LaunchedEffect(pairingError) {
        if (!pairingError.isNullOrBlank()) {
            handledCode.set(false)
        }
    }

    LaunchedEffect(invalidCodeWarning) {
        if (invalidCodeWarning != null) {
            delay(2200)
            invalidCodeWarning = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (hasCameraPermission) {
            val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
            val previewView = remember {
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            }

            DisposableEffect(lifecycleOwner, previewView) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                val analyzer = QrAnalyzer(minIntervalMs = 150L) { rawText ->
                    if (isPairingAtomic.get() || handledCode.get()) return@QrAnalyzer
                    val parsed = PairingParser.parse(rawText)
                    if (parsed.isSuccess) {
                        if (handledCode.compareAndSet(false, true)) {
                            ContextCompat.getMainExecutor(context).execute {
                                currentOnQrScanned(rawText)
                            }
                        }
                    } else {
                        ContextCompat.getMainExecutor(context).execute {
                            invalidCodeWarning = currentStrings.qrInvalidCode
                        }
                    }
                }

                val listener = Runnable {
                    runCatching {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also {
                                it.setAnalyzer(analysisExecutor, analyzer)
                            }
                        cameraProvider.unbindAll()
                        boundCamera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                    }
                }
                cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

                onDispose {
                    runCatching {
                        if (cameraProviderFuture.isDone) {
                            cameraProviderFuture.get().unbindAll()
                        }
                    }
                    analysisExecutor.shutdown()
                    boundCamera = null
                }
            }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
            )

            QrReticleOverlay(
                accentColor = colors.onlineGreen,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Permission rationale state
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = strings.qrPermissionTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.qrPermissionBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.onlineGreen),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(strings.qrPermissionGrant, color = Color.White)
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onManualEntry,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(strings.qrManualFallback, color = Color.White)
                }
            }
        }

        // Top controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(40.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = strings.actionClose,
                    tint = Color.White,
                )
            }

            Text(
                text = strings.qrTitle,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )

            if (hasCameraPermission && boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                IconButton(
                    onClick = {
                        torchEnabled = !torchEnabled
                        boundCamera?.cameraControl?.enableTorch(torchEnabled)
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            if (torchEnabled) colors.onlineGreen.copy(alpha = 0.85f)
                            else Color.Black.copy(alpha = 0.45f),
                            CircleShape,
                        ),
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = if (torchEnabled) strings.qrFlashOff else strings.qrFlashOn,
                        tint = Color.White,
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(40.dp))
            }
        }

        // Bottom instructions, pairing status, and manual entry fallback
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = isPairing,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier.padding(bottom = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = colors.onlineGreen,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = strings.onboardingConnecting,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                    }
                }
            }

            val warningText = pairingError ?: invalidCodeWarning
            AnimatedVisibility(
                visible = !warningText.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.offlineRed.copy(alpha = 0.9f),
                    modifier = Modifier.padding(bottom = 14.dp),
                ) {
                    Text(
                        text = warningText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            if (hasCameraPermission) {
                Text(
                    text = strings.qrInstruction,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(10.dp))
                TextButton(onClick = onManualEntry) {
                    Text(
                        text = strings.qrManualFallback,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
            }
        }
    }
}

@Composable
private fun QrReticleOverlay(
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "qrScanLine")
    val lineProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanLineY",
    )

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        },
    ) {
        val boxSide = (minOf(size.width, size.height) * 0.66f).coerceIn(220.dp.toPx(), 300.dp.toPx())
        val left = (size.width - boxSide) / 2f
        val top = (size.height - boxSide) / 2f - 28.dp.toPx()
        val cornerRad = 16.dp.toPx()

        // Dimmed outer scrim
        drawRect(color = Color.Black.copy(alpha = 0.58f))

        // Clear viewfinder cutout
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxSide, boxSide),
            cornerRadius = CornerRadius(cornerRad, cornerRad),
            blendMode = BlendMode.Clear,
        )

        // Subtle inner frame border
        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(left, top),
            size = Size(boxSide, boxSide),
            cornerRadius = CornerRadius(cornerRad, cornerRad),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
        )

        // Animated scan beam
        val beamY = top + 14.dp.toPx() + (boxSide - 28.dp.toPx()) * lineProgress
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    accentColor.copy(alpha = 0.9f),
                    Color.Transparent,
                ),
                startX = left + 12.dp.toPx(),
                endX = left + boxSide - 12.dp.toPx(),
            ),
            start = Offset(left + 12.dp.toPx(), beamY),
            end = Offset(left + boxSide - 12.dp.toPx(), beamY),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Crisp 4 corner brackets
        val strokeW = 3.5.dp.toPx()
        val arm = 24.dp.toPx()
        val right = left + boxSide
        val bottom = top + boxSide

        // Top-left
        drawLine(accentColor, Offset(left, top + arm), Offset(left, top), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(left, top), Offset(left + arm, top), strokeW, StrokeCap.Round)
        // Top-right
        drawLine(accentColor, Offset(right - arm, top), Offset(right, top), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right, top), Offset(right, top + arm), strokeW, StrokeCap.Round)
        // Bottom-left
        drawLine(accentColor, Offset(left, bottom - arm), Offset(left, bottom), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(left, bottom), Offset(left + arm, bottom), strokeW, StrokeCap.Round)
        // Bottom-right
        drawLine(accentColor, Offset(right - arm, bottom), Offset(right, bottom), strokeW, StrokeCap.Round)
        drawLine(accentColor, Offset(right, bottom), Offset(right, bottom - arm), strokeW, StrokeCap.Round)
    }
}
