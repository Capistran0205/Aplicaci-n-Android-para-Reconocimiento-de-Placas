package com.app.reconocimientodeplacas.ui.theme

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.app.reconocimientodeplacas.models.BoundingBox
import com.app.reconocimientodeplacas.viewmodel.DetectionState
import com.app.reconocimientodeplacas.viewmodel.PlacasViewModel
// Capa de presentación/vista. Usa Jetpack Compose
@Composable
fun PlacasScreen(vm: PlacasViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var lastBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        // ── Vista previa de la cámara ──
        CameraPreview(
            modifier = Modifier.fillMaxSize(),
            onImageCaptureReady = { imageCaptureRef = it }
        )

        // ── Overlay del bounding box de YOLO ──
        // ✅ Se extrae plateResult y se pasa plateResult.boundingBox al overlay
        if (state is DetectionState.Success) {
            val plateResult = (state as DetectionState.Success).result
            val bmp = lastBitmap
            if (bmp != null) {
                BoundingBoxOverlay(
                    modifier = Modifier.fillMaxSize(),
                    box = plateResult.boundingBox,          // ✅ se pasa el BoundingBox interno
                    imageWidth = bmp.width,
                    imageHeight = bmp.height
                )
            }
        }

        // ── Degradado inferior ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xF2000000))
                    )
                )
        )

        // ── Título superior ──
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
            color = Color(0xAA000000),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text(
                text = "🔍  Detector de Placas",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
        }

        // ── Panel inferior ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Card de resultado animada
            AnimatedVisibility(
                visible = state !is DetectionState.Idle,
                enter = slideInVertically { it } + fadeIn(),
                exit  = slideOutVertically { it } + fadeOut()
            ) {
                ResultCard(state = state)
            }

            // Botones
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        imageCaptureRef?.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bitmap = imageProxyToBitmap(image)
                                    image.close()
                                    lastBitmap = bitmap
                                    vm.detectPlate(bitmap)
                                }
                                override fun onError(e: ImageCaptureException) {
                                    Log.e("PlacasScreen", "Error captura: ${e.message}")
                                }
                            }
                        )
                    },
                    enabled = state !is DetectionState.Loading,
                    modifier = Modifier.weight(1f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (state is DetectionState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Analizando...", color = Color.Black, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color.Black)
                        Spacer(Modifier.width(8.dp))
                        Text("Detectar Placa", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }

                IconButton(
                    onClick = { vm.reset() },
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color(0xFF333333), RoundedCornerShape(16.dp))
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Limpiar", tint = Color.White)
                }
            }
        }
    }
}

// ── Dibuja el bounding box de YOLO sobre la pantalla ──
@Composable
fun BoundingBoxOverlay(
    modifier: Modifier,
    box: BoundingBox,
    imageWidth: Int,
    imageHeight: Int
) {
    Canvas(modifier = modifier) {
        val scaleX = size.width / imageWidth
        val scaleY = size.height / imageHeight

        val left   = box.x1 * scaleX
        val top    = box.y1 * scaleY
        val width  = (box.x2 - box.x1) * scaleX
        val height = (box.y2 - box.y1) * scaleY

        // Rectángulo verde de detección
        drawRect(
            color = Color(0xFF00E676),
            topLeft = Offset(left, top),
            size = Size(width, height),
            style = Stroke(width = 4f)
        )

        // Fondo semitransparente dentro del rectángulo
        drawRect(
            color = Color(0x2200E676),
            topLeft = Offset(left, top),
            size = Size(width, height)
        )
    }
}

@Composable
fun ResultCard(state: DetectionState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xEE111111)),
        elevation = CardDefaults.cardElevation(8.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            when (state) {
                is DetectionState.Success -> {
                    // ✅ state.result es PlateResult
                    val r = state.result
                    Text("PLACA DETECTADA", color = Color(0xFF888888),
                        fontSize = 11.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = r.plateText,                 // ✅ valor correcto
                        color = Color.White,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "YOLO: ${(r.confidence * 100).toInt()}%",
                            color = Color(0xFF00E676),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "✅ Formato válido",
                            color = Color(0xFF00E676),
                            fontSize = 13.sp
                        )
                    }
                    if (r.rawTexts.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "OCR: ${r.rawTexts.joinToString(" | ")}",
                            color = Color(0xFF444444),
                            fontSize = 11.sp
                        )
                    }
                }
                is DetectionState.Empty -> {
                    Text("⚠️  Sin resultado", color = Color(0xFFFFB300),
                        fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(state.message, color = Color(0xFF888888), fontSize = 13.sp)
                }
                is DetectionState.Error -> {
                    Text("❌  Error", color = Color(0xFFFF5252),
                        fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(state.message, color = Color(0xFF888888),
                        fontSize = 13.sp, textAlign = TextAlign.Start)
                }
                else -> {}
            }
        }
    }
}

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    onImageCaptureReady: (ImageCapture) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                onImageCaptureReady(imageCapture)
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        }
    )
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap {
    val buffer = image.planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    val rotation = image.imageInfo.rotationDegrees
    return if (rotation != 0) {
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    } else bitmap
}