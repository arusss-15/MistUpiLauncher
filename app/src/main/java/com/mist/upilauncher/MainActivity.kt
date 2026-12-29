package com.mist.upilauncher

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MistUpiTheme {
                MistUpiLauncherApp()
            }
        }
    }
}

@Composable
fun MistUpiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Color(0xFF050608),
            surface = Color(0xFF101318),
            primary = Color(0xFF38BDF8)
        ),
        content = content
    )
}

@Composable
fun MistUpiLauncherApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    var scannedTarget by remember { mutableStateOf<UpiTarget?>(null) }

    // GitHub Release Auto-Update state
    var availableUpdate by remember { mutableStateOf<ReleaseInfo?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
        availableUpdate = UpdateManager.checkForUpdate()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050608))
    ) {
        when {
            !hasCameraPermission -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Camera Permission Needed", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("Needed only to scan UPI QR codes locally.", color = Color.Gray, fontSize = 14.sp)
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Allow Camera")
                    }
                }
            }

            scannedTarget == null -> {
                ScannerScreen(onUpiDetected = { target -> scannedTarget = target })
            }

            else -> {
                AmountAndHandoffScreen(
                    target = scannedTarget!!,
                    onBack = { scannedTarget = null }
                )
            }
        }

        // Direct Update Dialog from GitHub Releases (arusss-15/MistUpiLauncher)
        availableUpdate?.let { release ->
            AlertDialog(
                onDismissRequest = {
                    if (!isDownloading) availableUpdate = null
                },
                containerColor = Color(0xFF101318),
                icon = {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8)
                    )
                },
                title = {
                    Text(
                        "Update Available (${release.versionTag})",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Current version: v${BuildConfig.VERSION_NAME}",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                        Text(
                            release.releaseNotes,
                            color = Color(0xFFE2E8F0),
                            fontSize = 14.sp
                        )
                        if (isDownloading) {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { downloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF38BDF8)
                            )
                            Text(
                                "Downloading update... ${(downloadProgress * 100).toInt()}%",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                        onClick = {
                            if (release.apkUrl.isNotBlank()) {
                                isDownloading = true
                                scope.launch {
                                    val apkFile = UpdateManager.downloadApk(
                                        context = context,
                                        apkUrl = release.apkUrl,
                                        onProgress = { downloadProgress = it }
                                    )
                                    isDownloading = false
                                    if (apkFile != null) {
                                        availableUpdate = null
                                        UpdateManager.installApk(context, apkFile)
                                    } else {
                                        UpdateManager.openReleasePage(context, release.htmlUrl)
                                    }
                                }
                            } else {
                                availableUpdate = null
                                UpdateManager.openReleasePage(context, release.htmlUrl)
                            }
                        }
                    ) {
                        Text(
                            if (isDownloading) "Downloading..." else "Update Now",
                            color = Color(0xFF04111D),
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    if (!isDownloading) {
                        TextButton(onClick = { availableUpdate = null }) {
                            Text("Later", color = Color(0xFF94A3B8))
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
fun ScannerScreen(onUpiDetected: (UpiTarget) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var alreadyScanned by remember { mutableStateOf(false) }

    val scanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
            scanner.close()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null && !alreadyScanned) {
                            val image = InputImage.fromMediaImage(
                                mediaImage,
                                imageProxy.imageInfo.rotationDegrees
                            )
                            scanner.process(image)
                                .addOnSuccessListener { barcodes ->
                                    for (barcode in barcodes) {
                                        val raw = barcode.rawValue ?: continue
                                        val parsed = UpiUtils.parseUpiQr(raw)
                                        if (parsed != null && !alreadyScanned) {
                                            alreadyScanned = true
                                            onUpiDetected(parsed)
                                            break
                                        }
                                    }
                                }
                                .addOnCompleteListener { imageProxy.close() }
                        } else {
                            imageProxy.close()
                        }
                    }

                    try {
                        cameraProvider.unbindAll()
                        camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis
                        )
                    } catch (_: Exception) {
                    }
                }, ContextCompat.getMainExecutor(ctx))

                previewView
            }
        )

        Box(
            modifier = Modifier
                .size(250.dp)
                .align(Alignment.Center)
                .border(2.dp, Color(0xCC38BDF8), RoundedCornerShape(28.dp))
                .background(Color(0x14000000), RoundedCornerShape(28.dp))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0x88101318))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Mist Upi Launcher",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = {
                    torchOn = !torchOn
                    camera?.cameraControl?.enableTorch(torchOn)
                }
            ) {
                Icon(
                    imageVector = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                    contentDescription = "Toggle Flash",
                    tint = if (torchOn) Color(0xFF38BDF8) else Color.White
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 52.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xAA101318))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(20.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text("Point at any UPI QR code", color = Color(0xFFE2E8F0), fontSize = 14.sp)
        }
    }
}

@Composable
fun AmountAndHandoffScreen(
    target: UpiTarget,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var amount by remember { mutableStateOf(target.amount) }
    var note by remember { mutableStateOf(target.note) }
    var showChooser by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050608))
            .padding(horizontal = 20.dp, vertical = 42.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x1FFFFFFF))
            ) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(target.pn, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(target.pa, color = Color(0xFF94A3B8), fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(36.dp))

        Text(
            text = if (amount.isBlank()) "₹0" else "₹$amount",
            color = Color.White,
            fontSize = 52.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("50", "100", "500").forEach { preset ->
                AssistChip(
                    onClick = {
                        val current = amount.toDoubleOrNull() ?: 0.0
                        val next = current + preset.toDouble()
                        amount = if (next % 1.0 == 0.0) next.toInt().toString() else next.toString()
                    },
                    label = { Text("+₹$preset") }
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Add a note (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.weight(1f))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf(".", "0", "⌫")
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .size(width = 92.dp, height = 56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0x18FFFFFF))
                            .clickable {
                                when (key) {
                                    "⌫" -> if (amount.isNotEmpty()) amount = amount.dropLast(1)
                                    "." -> if (!amount.contains(".")) amount = if (amount.isEmpty()) "0." else "$amount."
                                    else -> if (amount.length < 9) amount += key
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(key, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = { showChooser = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
        ) {
            Text("Continue to Pay", color = Color(0xFF04111D), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }

    if (showChooser) {
        val paymentUri = remember(amount, note) { target.buildUri(amount, note) }
        AlertDialog(
            onDismissRequest = { showChooser = false },
            containerColor = Color(0xFF101318),
            title = { Text("Choose UPI App", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KNOWN_UPI_APPS.forEach { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x16FFFFFF))
                                .clickable {
                                    showChooser = false
                                    UpiUtils.launchUpiApp(context, paymentUri, app.packageName)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(app.label, color = Color.White, fontWeight = FontWeight.Medium)
                            Text("→", color = Color(0xFF38BDF8))
                        }
                    }
                    TextButton(
                        onClick = {
                            showChooser = false
                            UpiUtils.launchUpiApp(context, paymentUri, null)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Use System Chooser", color = Color(0xFF94A3B8))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChooser = false }) { Text("Cancel") }
            }
        )
    }
}
