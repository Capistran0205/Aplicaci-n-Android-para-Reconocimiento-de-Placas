package com.app.reconocimientodeplacas.yolo

import android.content.Context
import android.graphics.Bitmap
import com.app.reconocimientodeplacas.models.BoundingBox
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * YoloDetector — corre el modelo TFLite de YOLO on-device.
 *
 * Este modelo produce salida en formato [1, 5, 2100]:
 *   - 5 valores: [cx, cy, w, h, confidence]  (coordenadas normalizadas 0-1)
 *   - 2100 detecciones candidatas
 */
class YoloDetector(context: Context) {

    companion object {
        private const val MODEL_FILE  = "license_plate_best.tflite"
        private const val INPUT_SIZE  = 320
        private const val CONF_THRESH = 0.35f
        private const val IOU_THRESH  = 0.45f
        private const val MAX_RESULTS = 10
    }

    private val interpreter: Interpreter
    private val inputBuffer: ByteBuffer

    init {
        val options = Interpreter.Options().apply {
            setNumThreads(4)
        }
        interpreter = Interpreter(loadModelFile(context), options)

        // Buffer: 1 × 320 × 320 × 3 canales × 4 bytes (float32)
        inputBuffer = ByteBuffer.allocateDirect(1 * INPUT_SIZE * INPUT_SIZE * 3 * 4)
        inputBuffer.order(ByteOrder.nativeOrder())
    }

    fun detect(bitmap: Bitmap): List<BoundingBox> {
        val scaledBitmap = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)

        inputBuffer.rewind()
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        scaledBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        for (pixel in pixels) {
            inputBuffer.putFloat(((pixel shr 16) and 0xFF) / 255.0f) // R
            inputBuffer.putFloat(((pixel shr 8)  and 0xFF) / 255.0f) // G
            inputBuffer.putFloat((pixel          and 0xFF) / 255.0f) // B
        }

        // Salida del modelo: [1, 5, 2100]
        // 5 = [cx, cy, w, h, confidence]
        // 2100 = número de detecciones candidatas
        val outputBuffer = Array(1) { Array(5) { FloatArray(2100) } }

        interpreter.run(inputBuffer, outputBuffer)

        return parseDetections(outputBuffer[0], bitmap.width, bitmap.height)
    }

    private fun parseDetections(
        output: Array<FloatArray>,
        origWidth: Int,
        origHeight: Int
    ): List<BoundingBox> {
        val boxes = mutableListOf<BoundingBox>()

        // output[0]=cx, [1]=cy, [2]=w, [3]=h, [4]=confidence
        val cxArr   = output[0]
        val cyArr   = output[1]
        val wArr    = output[2]
        val hArr    = output[3]
        val confArr = output[4]

        for (i in 0 until 2100) {
            val conf = confArr[i]
            if (conf < CONF_THRESH) continue

            val cx = cxArr[i]
            val cy = cyArr[i]
            val w  = wArr[i]
            val h  = hArr[i]

            // Convertir cx,cy,w,h normalizados → píxeles
            val x1 = ((cx - w / 2f) * origWidth).toInt().coerceIn(0, origWidth)
            val y1 = ((cy - h / 2f) * origHeight).toInt().coerceIn(0, origHeight)
            val x2 = ((cx + w / 2f) * origWidth).toInt().coerceIn(0, origWidth)
            val y2 = ((cy + h / 2f) * origHeight).toInt().coerceIn(0, origHeight)

            if (x2 > x1 && y2 > y1) {
                boxes.add(BoundingBox(x1, y1, x2, y2, conf))
            }
        }

        return boxes
            .sortedByDescending { it.confidence }
            .take(MAX_RESULTS)
            .let { nonMaxSuppression(it) }
    }

    private fun nonMaxSuppression(boxes: List<BoundingBox>): List<BoundingBox> {
        val result = mutableListOf<BoundingBox>()
        val suppressed = BooleanArray(boxes.size)

        for (i in boxes.indices) {
            if (suppressed[i]) continue
            result.add(boxes[i])
            for (j in i + 1 until boxes.size) {
                if (!suppressed[j] && iou(boxes[i], boxes[j]) > IOU_THRESH) {
                    suppressed[j] = true
                }
            }
        }
        return result
    }

    private fun iou(a: BoundingBox, b: BoundingBox): Float {
        val interX1 = maxOf(a.x1, b.x1)
        val interY1 = maxOf(a.y1, b.y1)
        val interX2 = minOf(a.x2, b.x2)
        val interY2 = minOf(a.y2, b.y2)

        val interArea = maxOf(0, interX2 - interX1) * maxOf(0, interY2 - interY1)
        val aArea = (a.x2 - a.x1) * (a.y2 - a.y1)
        val bArea = (b.x2 - b.x1) * (b.y2 - b.y1)

        return if (aArea + bArea - interArea == 0) 0f
        else interArea.toFloat() / (aArea + bArea - interArea).toFloat()
    }

    private fun loadModelFile(context: Context): ByteBuffer {
        val assetFileDescriptor = context.assets.openFd(MODEL_FILE)
        val inputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        return fileChannel.map(
            FileChannel.MapMode.READ_ONLY,
            assetFileDescriptor.startOffset,
            assetFileDescriptor.declaredLength
        )
    }

    fun close() {
        interpreter.close()
    }
}