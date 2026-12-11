package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ocr.HighAccuracyOcrModelManager
import com.example.core.ocr.HighAccuracyOcrState
import com.example.core.ocr.NormalizedCropRect
import com.example.core.ocr.OcrBitmapPreprocessor
import com.example.core.ocr.OcrDocumentParser
import com.example.core.ocr.OcrScanTarget
import com.example.core.ocr.OcrTextRecognizer
import com.example.core.ocr.OfflineOcrEngine
import com.example.core.ocr.ParsedOcrResult
import com.example.ui.theme.LocalMamoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private enum class OcrDialogStage {
    CAPTURE,
    CROP_EDIT,
    REVIEW
}

@Composable
fun OfflineOcrScannerDialog(
    target: OcrScanTarget,
    onApplyResult: (parsed: ParsedOcrResult, sourceImageUri: Uri?) -> Unit,
    onDismiss: () -> Unit,
    recognizer: OcrTextRecognizer? = null,
    initialCapturedBitmap: Bitmap? = null,
    ocrModelManager: HighAccuracyOcrModelManager? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val ocrEngine = remember(context, recognizer) {
        recognizer ?: OfflineOcrEngine(context.applicationContext)
    }
    val modelManager = remember(context, ocrModelManager) {
        ocrModelManager ?: HighAccuracyOcrModelManager.shared(context.applicationContext)
    }
    val ocrModelState by modelManager.state.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted -> hasCameraPermission = granted }
    )

    LaunchedEffect(initialCapturedBitmap) {
        if (initialCapturedBitmap == null && !hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var stage by remember {
        mutableStateOf(if (initialCapturedBitmap != null) OcrDialogStage.CROP_EDIT else OcrDialogStage.CAPTURE)
    }
    var capturedBitmap by remember {
        mutableStateOf(initialCapturedBitmap?.copy(Bitmap.Config.ARGB_8888, false))
    }
    var cropRect by remember { mutableStateOf(defaultCropPresetForTarget(target)) }
    var enhanceContrast by remember { mutableStateOf(true) }
    var torchEnabled by remember { mutableStateOf(false) }
    var focusIndicator by remember { mutableStateOf<Offset?>(null) }

    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lastImageUri by remember { mutableStateOf<Uri?>(null) }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }

    var fieldsState by remember { mutableStateOf(EditableOcrFieldsState()) }
    var rawOcrText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
            capturedBitmap?.let { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            capturedBitmap = null
        }
    }

    LaunchedEffect(focusIndicator) {
        if (focusIndicator != null) {
            delay(1100L)
            focusIndicator = null
        }
    }

    fun replaceCapturedBitmap(newBitmap: Bitmap?, nextStage: OcrDialogStage) {
        val old = capturedBitmap
        capturedBitmap = newBitmap
        if (old != null && old !== newBitmap && !old.isRecycled) {
            old.recycle()
        }
        cropRect = defaultCropPresetForTarget(target)
        errorMessage = null
        torchEnabled = false
        runCatching { cameraRef?.cameraControl?.enableTorch(false) }
        stage = nextStage
    }

    fun applyParsedToFields(parsed: ParsedOcrResult) {
        rawOcrText = parsed.rawText
        fieldsState = EditableOcrFieldsState(
            title = parsed.suggestedTitle.orEmpty(),
            sku = parsed.suggestedSku.orEmpty(),
            barcode = parsed.suggestedBarcode.orEmpty(),
            quantity = parsed.suggestedQuantity?.let { formatCompactNumber(it) }.orEmpty(),
            unit = parsed.suggestedUnit.orEmpty(),
            purchasePrice = parsed.suggestedPurchasePrice?.let { formatCompactNumber(it) }.orEmpty(),
            retailPrice = parsed.suggestedRetailPrice?.let { formatCompactNumber(it) }.orEmpty(),
            expenseAmount = parsed.suggestedExpenseAmount?.let { formatCompactNumber(it) }.orEmpty(),
            currency = parsed.suggestedCurrency,
            orderedText = parsed.normalizedText,
            confidencePercent = parsed.confidencePercent,
            barcodeFromPixels = parsed.detectedBarcodeFromPixels,
            usingHighAccuracyModel = parsed.usingHighAccuracyModel
        )
    }

    fun runOcrOnCurrentCrop() {
        val source = capturedBitmap ?: return
        if (source.isRecycled) return
        isProcessing = true
        errorMessage = null
        scope.launch {
            var cropped: Bitmap? = null
            try {
                cropped = withContext(Dispatchers.Default) {
                    OcrBitmapPreprocessor.cropNormalized(source, cropRect)
                }
                ocrEngine.recognizeStructured(cropped, enhanceContrast)
                    .onSuccess { output ->
                        val parsed = OcrDocumentParser.parse(
                            rawText = output.text,
                            target = target,
                            detectedBarcodes = output.detectedBarcodes,
                            confidencePercent = output.confidencePercent,
                            usingHighAccuracyModel = output.usingHighAccuracyModel
                        )
                        applyParsedToFields(parsed)
                        stage = OcrDialogStage.REVIEW
                    }
                    .onFailure { err ->
                        errorMessage = err.localizedMessage ?: "تعذر استخراج النص من الصورة"
                    }
            } finally {
                if (cropped != null && cropped !== source && !cropped.isRecycled) {
                    cropped.recycle()
                }
                isProcessing = false
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            lastImageUri = uri
            isProcessing = true
            errorMessage = null
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    OcrBitmapPreprocessor.decodeBitmapFromUri(context, uri)
                }
                isProcessing = false
                if (bitmap == null) {
                    errorMessage = "تعذر قراءة الصورة المختارة."
                } else {
                    replaceCapturedBitmap(bitmap, OcrDialogStage.CROP_EDIT)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.DocumentScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(target.titleAr, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            val scrollState = rememberScrollState()
            LaunchedEffect(stage) {
                scrollState.scrollTo(0)
            }
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OcrStageStepHeader(currentStage = stage)

                if (stage != OcrDialogStage.REVIEW) {
                    OcrModelQualityInlineBanner(
                        state = ocrModelState,
                        onDownload = { modelManager.startDownload() },
                        onCancel = { modelManager.cancelDownload() },
                        onToggle = { enabled -> modelManager.setEnabled(enabled) }
                    )
                }

                when (stage) {
                    OcrDialogStage.CAPTURE -> {
                        Text(
                            text = target.hintAr,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasCameraPermission) {
                            val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
                            DisposableEffect(Unit) {
                                onDispose { cameraExecutor.shutdown() }
                            }

                            val hasFlash = cameraRef?.cameraInfo?.hasFlashUnit() == true
                            val guideColor = MaterialTheme.colorScheme.secondary

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        val previewView = PreviewView(ctx)
                                        previewViewRef = previewView
                                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                        providerFuture.addListener({
                                            val cameraProvider = providerFuture.get()
                                            val preview = Preview.Builder().build().also {
                                                it.surfaceProvider = previewView.surfaceProvider
                                            }
                                            val capture = ImageCapture.Builder()
                                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                                .build()
                                            imageCaptureRef = capture
                                            runCatching {
                                                cameraProvider.unbindAll()
                                                cameraRef = cameraProvider.bindToLifecycle(
                                                    lifecycleOwner,
                                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                                    preview,
                                                    capture
                                                )
                                            }
                                        }, ContextCompat.getMainExecutor(ctx))
                                        previewView
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Framing Guide Overlay + Tap-to-Focus
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(cameraRef, previewViewRef) {
                                            detectTapGestures { tap ->
                                                val cam = cameraRef ?: return@detectTapGestures
                                                val pv = previewViewRef ?: return@detectTapGestures
                                                if (pv.width > 0 && pv.height > 0) {
                                                    val factory = SurfaceOrientedMeteringPointFactory(
                                                        pv.width.toFloat(),
                                                        pv.height.toFloat()
                                                    )
                                                    val point = factory.createPoint(tap.x, tap.y)
                                                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                                        .build()
                                                    runCatching { cam.cameraControl.startFocusAndMetering(action) }
                                                    focusIndicator = tap
                                                }
                                            }
                                        }
                                ) {
                                    val guideRect = defaultCropPresetForTarget(target)
                                    val gLeft = guideRect.left * size.width
                                    val gTop = guideRect.top * size.height
                                    val gRight = guideRect.right * size.width
                                    val gBottom = guideRect.bottom * size.height
                                    val gW = gRight - gLeft
                                    val gH = gBottom - gTop

                                    val scrim = Color.Black.copy(alpha = 0.42f)
                                    drawRect(scrim, Offset.Zero, Size(size.width, gTop))
                                    drawRect(scrim, Offset(0f, gBottom), Size(size.width, size.height - gBottom))
                                    drawRect(scrim, Offset(0f, gTop), Size(gLeft, gH))
                                    drawRect(scrim, Offset(gRight, gTop), Size(size.width - gRight, gH))

                                    val cornerLen = 22.dp.toPx()
                                    val strokeW = 3.dp.toPx()
                                    // Top-Left corner
                                    drawLine(guideColor, Offset(gLeft, gTop), Offset(gLeft + cornerLen, gTop), strokeW, StrokeCap.Round)
                                    drawLine(guideColor, Offset(gLeft, gTop), Offset(gLeft, gTop + cornerLen), strokeW, StrokeCap.Round)
                                    // Top-Right corner
                                    drawLine(guideColor, Offset(gRight, gTop), Offset(gRight - cornerLen, gTop), strokeW, StrokeCap.Round)
                                    drawLine(guideColor, Offset(gRight, gTop), Offset(gRight, gTop + cornerLen), strokeW, StrokeCap.Round)
                                    // Bottom-Left corner
                                    drawLine(guideColor, Offset(gLeft, gBottom), Offset(gLeft + cornerLen, gBottom), strokeW, StrokeCap.Round)
                                    drawLine(guideColor, Offset(gLeft, gBottom), Offset(gLeft, gBottom - cornerLen), strokeW, StrokeCap.Round)
                                    // Bottom-Right corner
                                    drawLine(guideColor, Offset(gRight, gBottom), Offset(gRight - cornerLen, gBottom), strokeW, StrokeCap.Round)
                                    drawLine(guideColor, Offset(gRight, gBottom), Offset(gRight, gBottom - cornerLen), strokeW, StrokeCap.Round)

                                    focusIndicator?.let { pt ->
                                        drawCircle(
                                            color = Color.White,
                                            radius = 22.dp.toPx(),
                                            center = pt,
                                            style = Stroke(width = 2.dp.toPx())
                                        )
                                    }
                                }

                                // Torch / Flash button
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                ) {
                                    IconButton(
                                        enabled = hasFlash || cameraRef != null,
                                        onClick = {
                                            val next = !torchEnabled
                                            torchEnabled = next
                                            runCatching { cameraRef?.cameraControl?.enableTorch(next) }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("ocr_torch_toggle_btn")
                                    ) {
                                        Icon(
                                            imageVector = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                            contentDescription = if (torchEnabled) "إطفاء الفلاش" else "تشغيل الفلاش",
                                            tint = if (torchEnabled) guideColor else Color.White
                                        )
                                    }
                                }

                                Surface(
                                    color = Color.Black.copy(alpha = 0.58f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 8.dp)
                                ) {
                                    Text(
                                        text = "وجّه النص داخل الإطار • المس للتركيز",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }

                                if (isProcessing) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                            Text("جارٍ تجهيز الصورة...")
                                        }
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    enabled = !isProcessing && imageCaptureRef != null,
                                    onClick = {
                                        val capture = imageCaptureRef ?: return@Button
                                        isProcessing = true
                                        errorMessage = null
                                        capture.takePicture(
                                            cameraExecutor,
                                            object : ImageCapture.OnImageCapturedCallback() {
                                                override fun onCaptureSuccess(image: ImageProxy) {
                                                    val rawBmp = image.toBitmap()
                                                    val rot = image.imageInfo.rotationDegrees
                                                    image.close()
                                                    val upright = if (rot != 0) {
                                                        val r = OcrBitmapPreprocessor.rotateBitmap(rawBmp, rot)
                                                        if (r !== rawBmp) rawBmp.recycle()
                                                        r
                                                    } else {
                                                        rawBmp
                                                    }
                                                    scope.launch {
                                                        lastImageUri = null
                                                        isProcessing = false
                                                        replaceCapturedBitmap(upright, OcrDialogStage.CROP_EDIT)
                                                    }
                                                }

                                                override fun onError(exception: ImageCaptureException) {
                                                    scope.launch {
                                                        isProcessing = false
                                                        errorMessage = "فشل التقاط الصورة: ${exception.localizedMessage}"
                                                    }
                                                }
                                            }
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("ocr_capture_btn")
                                ) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("التقاط وقص")
                                }
                                OutlinedButton(
                                    enabled = !isProcessing,
                                    onClick = {
                                        galleryPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("ocr_gallery_btn")
                                ) {
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("من المعرض")
                                }
                            }
                        } else {
                            Text(
                                text = "لم يُمنح إذن الكاميرا. يمكنك منح الإذن أو اختيار صورة من المعرض مباشرة:",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("منح الكاميرا") }
                                Button(
                                    onClick = {
                                        galleryPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("ocr_gallery_btn")
                                ) { Text("صورة من المعرض") }
                            }
                        }
                    }

                    OcrDialogStage.CROP_EDIT -> {
                        val bmp = capturedBitmap
                        if (bmp == null || bmp.isRecycled) {
                            stage = OcrDialogStage.CAPTURE
                        } else {
                            OcrCropAndRotateStage(
                                bitmap = bmp,
                                cropRect = cropRect,
                                enhanceContrast = enhanceContrast,
                                isProcessing = isProcessing,
                                onCropRectChange = { cropRect = it },
                                onRotateLeft = {
                                    val rotated = OcrBitmapPreprocessor.rotateBitmap(bmp, -90)
                                    replaceCapturedBitmap(rotated, OcrDialogStage.CROP_EDIT)
                                },
                                onRotateRight = {
                                    val rotated = OcrBitmapPreprocessor.rotateBitmap(bmp, 90)
                                    replaceCapturedBitmap(rotated, OcrDialogStage.CROP_EDIT)
                                },
                                onToggleEnhance = { enhanceContrast = it },
                                onRunRecognition = { runOcrOnCurrentCrop() },
                                onRetake = { replaceCapturedBitmap(null, OcrDialogStage.CAPTURE) }
                            )
                        }
                    }

                    OcrDialogStage.REVIEW -> {
                        OcrStructuredReviewStage(
                            target = target,
                            fields = fieldsState,
                            canRecrop = capturedBitmap?.let { !it.isRecycled } == true,
                            onFieldsChange = { fieldsState = it },
                            onReparseFromOrderedText = {
                                val reparsed = OcrDocumentParser.parse(
                                    rawText = fieldsState.orderedText,
                                    target = target,
                                    detectedBarcodes = listOfNotNull(fieldsState.barcode.takeIf { it.isNotBlank() && fieldsState.barcodeFromPixels }),
                                    confidencePercent = fieldsState.confidencePercent,
                                    usingHighAccuracyModel = fieldsState.usingHighAccuracyModel
                                )
                                applyParsedToFields(reparsed)
                            },
                            onRecrop = {
                                errorMessage = null
                                stage = OcrDialogStage.CROP_EDIT
                            },
                            onRetake = { replaceCapturedBitmap(null, OcrDialogStage.CAPTURE) }
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            if (stage == OcrDialogStage.REVIEW) {
                Button(
                    onClick = {
                        val finalParsed = buildEditedParsedResult(
                            target = target,
                            rawText = rawOcrText,
                            fields = fieldsState
                        )
                        onApplyResult(finalParsed, lastImageUri)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier.testTag("ocr_apply_result_btn")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("اعتماد وتعبئة الحقول")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

@Composable
private fun OcrStageStepHeader(currentStage: OcrDialogStage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StageBadge(
            text = "1. التصوير",
            active = currentStage == OcrDialogStage.CAPTURE,
            completed = currentStage != OcrDialogStage.CAPTURE,
            modifier = Modifier.weight(1f)
        )
        StageBadge(
            text = "2. القص والتدوير",
            active = currentStage == OcrDialogStage.CROP_EDIT,
            completed = currentStage == OcrDialogStage.REVIEW,
            modifier = Modifier.weight(1f)
        )
        StageBadge(
            text = "3. المراجعة",
            active = currentStage == OcrDialogStage.REVIEW,
            completed = false,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StageBadge(
    text: String,
    active: Boolean,
    completed: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = when {
        active -> MaterialTheme.colorScheme.primary
        completed -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        active -> MaterialTheme.colorScheme.onPrimary
        completed -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(8.dp), modifier = modifier) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
        )
    }
}

private fun defaultCropPresetForTarget(target: OcrScanTarget): NormalizedCropRect {
    return when (target) {
        OcrScanTarget.PRODUCT -> NormalizedCropRect.PRODUCT_LABEL
        OcrScanTarget.PURCHASE_INVOICE, OcrScanTarget.EXPENSE -> NormalizedCropRect.RECEIPT_STRIP
        OcrScanTarget.NOTES -> NormalizedCropRect.FULL
    }
}

private fun formatCompactNumber(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        value.toString()
    }
}

internal fun buildEditedParsedResult(
    target: OcrScanTarget,
    rawText: String,
    fields: EditableOcrFieldsState
): ParsedOcrResult {
    val cleanOrdered = OcrDocumentParser.cleanOcrNoise(fields.orderedText)
    val lines = cleanOrdered.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
    val notesSummary = when (target) {
        OcrScanTarget.NOTES -> cleanOrdered
        else -> lines.joinToString(" | ").take(420)
    }
    return ParsedOcrResult(
        rawText = rawText.ifBlank { cleanOrdered },
        normalizedText = cleanOrdered,
        suggestedTitle = fields.title.trim().ifBlank { null },
        suggestedSku = fields.sku.trim().ifBlank { null },
        suggestedBarcode = fields.barcode.trim().ifBlank { null },
        suggestedQuantity = OcrDocumentParser.normalizeDigits(fields.quantity).trim().toDoubleOrNull(),
        suggestedRetailPrice = OcrDocumentParser.normalizeDigits(fields.retailPrice).trim().toDoubleOrNull(),
        suggestedPurchasePrice = OcrDocumentParser.normalizeDigits(fields.purchasePrice).trim().toDoubleOrNull(),
        suggestedExpenseAmount = OcrDocumentParser.normalizeDigits(fields.expenseAmount).trim().toDoubleOrNull(),
        suggestedCurrency = fields.currency,
        suggestedUnit = fields.unit.trim().ifBlank { null },
        suggestedNotes = notesSummary,
        confidencePercent = fields.confidencePercent,
        orderedLines = lines,
        detectedBarcodeFromPixels = fields.barcodeFromPixels,
        usingHighAccuracyModel = fields.usingHighAccuracyModel
    )
}

@Composable
private fun OcrModelQualityInlineBanner(
    state: HighAccuracyOcrState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val mamoColors = LocalMamoColors.current
    Surface(
        color = if (state.isActive) mamoColors.profitContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("ocr_dialog_model_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when {
                state.isDownloading -> {
                    val pct = (state.progressFraction * 100f).roundToInt().coerceIn(0, 100)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.currentStepLabelAr} ($pct%)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.size(32.dp).testTag("ocr_dialog_cancel_download_btn")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "إلغاء التحميل", modifier = Modifier.size(16.dp))
                        }
                    }
                    LinearProgressIndicator(
                        progress = { state.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                state.isDownloaded -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = if (state.isActive) mamoColors.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (state.isActive) "محرك الدقة العالية نشط" else "الوضع القياسي السريع",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FilterChip(
                            selected = state.isActive,
                            onClick = { onToggle(!state.isEnabled) },
                            label = { Text(if (state.isActive) "عالي الدقة" else "تفعيل الدقة") },
                            modifier = Modifier.testTag("ocr_dialog_toggle_best_chip")
                        )
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الوضع القياسي • تتوفر حزمة دقة عالية (~30 MB)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        TextButton(
                            onClick = onDownload,
                            modifier = Modifier.testTag("ocr_dialog_download_best_btn")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تحميل", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (state.errorMessage != null) {
                Text(
                    text = state.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
