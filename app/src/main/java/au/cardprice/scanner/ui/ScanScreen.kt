package au.cardprice.scanner.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import au.cardprice.scanner.AppViewModel
import au.cardprice.scanner.camera.ScanRead
import au.cardprice.scanner.camera.SetCodeAnalyzer
import au.cardprice.scanner.camera.toScanRead
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import android.content.Context
import java.util.concurrent.Executors

@Composable
fun ScanScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    LaunchedEffect(Unit) { if (!hasCamera) permission.launch(Manifest.permission.CAMERA) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.scanPhoto(uri)
    }
    var torch by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "CARD PRICE", color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp, modifier = Modifier.weight(1f),
            )
            Text(
                "USD · TCGplayer", color = C.Muted, fontSize = 12.sp, fontFamily = Mono,
                modifier = Modifier.border(1.dp, C.Border, Sq).padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        // Manual search
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search by card name or set code", color = C.Muted) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = C.Muted) },
            shape = Sq,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); vm.search(query) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = C.Accent, unfocusedBorderColor = C.Border,
                focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface,
                cursorColor = C.Accent, focusedTextColor = C.Text, unfocusedTextColor = C.Text,
            ),
        )

        // Camera
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(Sq6).background(C.Camera),
        ) {
            if (hasCamera) {
                CameraPreview(vm, torch) { imageCapture = it }
            } else {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Camera access is off. You can still search by name or pick a photo.",
                        color = C.Text, textAlign = TextAlign.Center,
                    )
                    OutlinedButton(
                        onClick = { permission.launch(Manifest.permission.CAMERA) },
                        shape = Sq, border = BorderStroke(1.dp, C.Accent),
                    ) { Text("Allow camera", color = C.Accent) }
                }
            }
            if (hasCamera) {
                ScanGuide(Modifier.fillMaxSize())
                Text(
                    "Fit the card in the frame, then tap the green button",
                    color = Color(0xFFC9CED8), fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            StatusChip(vm, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
        }

        vm.error?.let {
            Text(it, color = C.Down, fontSize = 13.sp, modifier = Modifier.clickable { vm.clearError() })
        }

        // Controls
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SquareIconButton(Icons.Filled.Image, "Pick a photo from gallery") {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            Box(
                Modifier.size(76.dp).clip(CircleShape)
                    .clickable(enabled = !vm.loading) {
                        if (!vm.shutter()) {
                            val ic = imageCapture
                            if (ic == null) {
                                vm.showError("Camera isn't ready. Search by name or pick a photo instead.")
                            } else {
                                vm.startStill()
                                readStill(ctx, ic) { vm.onStillRead(it) }
                            }
                        }
                    }
                    .semantics { contentDescription = "Check price of scanned card" }
                    .border(4.dp, C.Accent, CircleShape).padding(10.dp)
                    .clip(CircleShape).background(C.Accent),
            )
            SquareIconButton(
                if (torch) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                if (torch) "Turn off flash" else "Turn on flash",
            ) { torch = !torch }
        }
    }
}

@Composable
private fun StatusChip(vm: AppViewModel, modifier: Modifier) {
    val code = vm.detectedCode
    val found = code != null || vm.detectedName != null || vm.loading
    val (bg, fg) = if (found) C.Accent to C.OnAccent else C.Surface to C.Text
    Row(
        modifier.clip(Sq).background(bg).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            vm.loading -> {
                CircularProgressIndicator(Modifier.size(14.dp), color = fg, strokeWidth = 2.dp)
                Text("Checking price…", color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            code != null -> {
                Icon(Icons.Filled.Check, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                Text("Found", color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(code, color = fg, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
            }
            vm.detectedName != null -> {
                Icon(Icons.Filled.Check, contentDescription = null, tint = C.OnAccent, modifier = Modifier.size(16.dp))
                Text(
                    vm.detectedName ?: "", color = C.OnAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            else -> Text("Reading card…", color = fg, fontSize = 14.sp)
        }
    }
}

@Composable
fun SquareIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).border(1.dp, C.Border, Sq).background(C.Surface, Sq),
    ) { Icon(icon, contentDescription = label, tint = C.Text) }
}

/** Card-shaped frame with green corners and a box where the set code sits. */
@Composable
private fun ScanGuide(modifier: Modifier) {
    Canvas(modifier) {
        val h = minOf(344.dp.toPx(), size.height - 120.dp.toPx(), (size.width - 40.dp.toPx()) / 0.686f)
        val w = h * 0.686f
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2
        drawRoundRect(
            Color.White.copy(alpha = 0.18f), Offset(left, top), Size(w, h),
            CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx()),
        )
        val c = 28.dp.toPx()
        val sw = 3.dp.toPx()
        val col = C.Accent
        // corners
        drawLine(col, Offset(left, top), Offset(left + c, top), sw)
        drawLine(col, Offset(left, top), Offset(left, top + c), sw)
        drawLine(col, Offset(left + w, top), Offset(left + w - c, top), sw)
        drawLine(col, Offset(left + w, top), Offset(left + w, top + c), sw)
        drawLine(col, Offset(left, top + h), Offset(left + c, top + h), sw)
        drawLine(col, Offset(left, top + h), Offset(left, top + h - c), sw)
        drawLine(col, Offset(left + w, top + h), Offset(left + w - c, top + h), sw)
        drawLine(col, Offset(left + w, top + h), Offset(left + w, top + h - c), sw)
        // set code box (right side, just under the artwork)
        val bw = w * 0.47f
        val bh = h * 0.07f
        drawRoundRect(
            col, Offset(left + w * 0.94f - bw, top + h * 0.705f), Size(bw, bh),
            CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()),
        )
    }
}

@Composable
private fun CameraPreview(vm: AppViewModel, torch: Boolean, onCapture: (ImageCapture?) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var camera by remember { mutableStateOf<Camera?>(null) }

    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val analyzer = SetCodeAnalyzer { read ->
            ContextCompat.getMainExecutor(ctx).execute { vm.onRead(read) }
        }
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                // The set code is tiny, so read frames at high resolution (default is only 640x480).
                val sharp = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            android.util.Size(1920, 1440),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        )
                    ).build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(sharp)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build().also { it.setAnalyzer(executor, analyzer) }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> null
                }
                if (selector == null) {
                    vm.showError("No camera found. Use search or pick a photo instead.")
                } else {
                    provider.unbindAll()
                    camera = try {
                        provider.bindToLifecycle(owner, selector, preview, analysis, capture)
                            .also { onCapture(capture) }
                    } catch (e: Exception) {
                        // Some phones can't run 3 camera streams at once: drop the still camera.
                        provider.unbindAll()
                        onCapture(null)
                        provider.bindToLifecycle(owner, selector, preview, analysis)
                    }
                }
            } catch (e: Exception) {
                vm.showError("Couldn't start the camera.")
            }
        }, ContextCompat.getMainExecutor(ctx))

        onDispose {
            onCapture(null)
            try { future.get().unbindAll() } catch (_: Exception) {}
            analyzer.close()
            executor.shutdown()
        }
    }
    LaunchedEffect(camera, torch) {
        val cam = camera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) cam.cameraControl.enableTorch(torch)
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

/** Takes one full-resolution photo and reads the set code / card name from it. */
@OptIn(ExperimentalGetImage::class)
private fun readStill(ctx: Context, capture: ImageCapture, onResult: (ScanRead?) -> Unit) {
    val main = ContextCompat.getMainExecutor(ctx)
    capture.takePicture(main, object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            val media = image.image
            if (media == null) {
                image.close()
                onResult(null)
                return
            }
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees))
                .addOnSuccessListener { onResult(it.toScanRead()) }
                .addOnFailureListener { onResult(null) }
                .addOnCompleteListener {
                    image.close()
                    recognizer.close()
                }
        }

        override fun onError(exception: ImageCaptureException) {
            onResult(null)
        }
    })
}
