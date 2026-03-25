package com.app.reconocimientodeplacas.viewmodel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.app.reconocimientodeplacas.models.BoundingBox
import com.app.reconocimientodeplacas.models.PlateResult
import com.app.reconocimientodeplacas.utils.PlateValidator
import com.app.reconocimientodeplacas.yolo.YoloDetector
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class DetectionState {
    object Idle    : DetectionState()
    object Loading : DetectionState()
    data class Success(val result: PlateResult)  : DetectionState()  // ✅ PlateResult
    data class Empty(val message: String)        : DetectionState()
    data class Error(val message: String)        : DetectionState()
}

class PlacasViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow<DetectionState>(DetectionState.Idle)
    val state: StateFlow<DetectionState> = _state

    private val yoloDetector = YoloDetector(application)
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /**
     * Pipeline completo:
     * 1. YOLO TFLite detecta la placa y devuelve bounding boxes
     * 2. Se recorta la región de la placa del bitmap
     * 3. ML Kit OCR lee el texto del recorte
     * 4. PlateValidator corrige y valida el formato
     */
    fun detectPlate(bitmap: Bitmap) {
        viewModelScope.launch {
            _state.value = DetectionState.Loading

            try {
                val result = withContext(Dispatchers.IO) {

                    // ── PASO 1: YOLO detecta la placa ──
                    val detections = yoloDetector.detect(bitmap)

                    if (detections.isEmpty()) {
                        return@withContext null to emptyList<String>()
                    }

                    // Tomar la detección con mayor confianza
                    val bestBox = detections.first()

                    // ── PASO 2: Recortar la región de la placa ──
                    val plateCrop = cropPlate(bitmap, bestBox)

                    // ── PASO 3: ML Kit OCR sobre el recorte ──
                    val image = InputImage.fromBitmap(plateCrop, 0)
                    val visionText = Tasks.await(recognizer.process(image))

                    val allTexts = visionText.textBlocks
                        .flatMap { block -> block.lines.map { it.text } }

                    // ── PASO 4: Validar y corregir formato ──
                    val plateText = PlateValidator.findPlateInTexts(allTexts)

                    if (plateText != null) {
                        PlateResult(                    // ✅ PlateResult, no BoundingBox
                            plateText = plateText,
                            confidence = bestBox.confidence,
                            boundingBox = bestBox,
                            rawTexts = allTexts
                        ) to allTexts
                    } else {
                        null to allTexts
                    }
                }

                val (plateResult, rawTexts) = result

                _state.value = if (plateResult != null) {
                    DetectionState.Success(plateResult)
                } else {
                    val msg = if (rawTexts.isEmpty())
                        "YOLO no encontró ninguna placa en la imagen"
                    else
                        "Placa detectada pero texto no válido: ${rawTexts.joinToString(", ")}"
                    DetectionState.Empty(msg)
                }

            } catch (e: Exception) {
                _state.value = DetectionState.Error("Error: ${e.message}")
            }
        }
    }

    /**
     * Recorta la región de la placa del bitmap original.
     * Agrega un pequeño margen para no cortar los bordes.
     */
    private fun cropPlate(bitmap: Bitmap, box: BoundingBox): Bitmap {
        val margin = 8
        val x1 = (box.x1 - margin).coerceAtLeast(0)
        val y1 = (box.y1 - margin).coerceAtLeast(0)
        val x2 = (box.x2 + margin).coerceAtMost(bitmap.width)
        val y2 = (box.y2 + margin).coerceAtMost(bitmap.height)

        val width  = (x2 - x1).coerceAtLeast(1)
        val height = (y2 - y1).coerceAtLeast(1)

        return Bitmap.createBitmap(bitmap, x1, y1, width, height)
    }

    fun reset() { _state.value = DetectionState.Idle }

    override fun onCleared() {
        super.onCleared()
        yoloDetector.close()
        recognizer.close()
    }
}