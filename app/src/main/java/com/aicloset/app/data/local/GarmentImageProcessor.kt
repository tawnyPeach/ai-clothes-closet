package com.aicloset.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ProcessedGarmentImages(
    val cutoutPath: String,
    val originalPath: String,
    val cutoutPngBytes: ByteArray,
    val usedSegmentation: Boolean
)

class GarmentImageProcessor(private val context: Context) {

    private val garmentsDir: File
        get() = File(context.filesDir, "garments").apply { if (!exists()) mkdirs() }

    private val cameraCacheDir: File
        get() = File(context.cacheDir, "camera_captures").apply { if (!exists()) mkdirs() }

    private val segmenter by lazy {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
        SubjectSegmentation.getClient(options)
    }

    fun createTempCameraCaptureUri(): Pair<Uri, File> {
        val file = File(cameraCacheDir, "capture_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    suspend fun processGarmentUri(uri: Uri): ProcessedGarmentImages = withContext(Dispatchers.IO) {
        val decoded = decodeSampledBitmap(uri, MAX_DIMENSION_PX)
            ?: throw IOException("Unable to decode the selected image.")
        val upright = applyExifOrientation(uri, decoded)
        val resized = resizeToMaxDimension(upright, MAX_DIMENSION_PX)

        val id = UUID.randomUUID().toString()
        val originalFile = File(garmentsDir, "orig_$id.png")
        val cutoutFile = File(garmentsDir, "cutout_$id.png")

        savePng(resized, originalFile)

        val segmented = runSubjectSegmentation(resized)
        val usedSegmentation = segmented != null
        val finalBitmap = if (segmented != null) {
            trimTransparentMargins(segmented, paddingPx = CUTOUT_PADDING_PX)
        } else {
            resized
        }

        val pngBytes = encodePngBytes(finalBitmap)
        FileOutputStream(cutoutFile).use { out ->
            out.write(pngBytes)
            out.flush()
        }

        // Release intermediate bitmaps promptly to avoid heap pressure during batch imports
        if (finalBitmap !== resized && finalBitmap !== segmented) {
            finalBitmap.recycle()
        }
        if (segmented != null && segmented !== resized && !segmented.isRecycled) {
            segmented.recycle()
        }
        if (upright !== decoded && upright !== resized && !upright.isRecycled) {
            upright.recycle()
        }
        if (decoded !== resized && !decoded.isRecycled) {
            decoded.recycle()
        }
        if (!resized.isRecycled) {
            resized.recycle()
        }

        ProcessedGarmentImages(
            cutoutPath = cutoutFile.absolutePath,
            originalPath = originalFile.absolutePath,
            cutoutPngBytes = pngBytes,
            usedSegmentation = usedSegmentation
        )
    }

    fun deleteGarmentFiles(vararg paths: String) {
        for (path in paths) {
            if (path.isNotBlank()) {
                runCatching {
                    val file = File(path)
                    if (file.exists()) file.delete()
                }
            }
        }
    }

    private suspend fun runSubjectSegmentation(bitmap: Bitmap): Bitmap? {
        return runCatching {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val result = segmenter.process(inputImage).await()
            val foreground = result.foregroundBitmap ?: return@runCatching null
            if (hasMeaningfulForeground(foreground)) {
                foreground
            } else {
                if (!foreground.isRecycled) foreground.recycle()
                null
            }
        }.getOrNull()
    }

    private fun hasMeaningfulForeground(bitmap: Bitmap): Boolean {
        val step = max(1, min(bitmap.width, bitmap.height) / 64)
        var opaqueCount = 0
        var totalSamples = 0
        for (y in 0 until bitmap.height step step) {
            for (x in 0 until bitmap.width step step) {
                totalSamples++
                if (Color.alpha(bitmap.getPixel(x, y)) > ALPHA_THRESHOLD) {
                    opaqueCount++
                }
            }
        }
        if (totalSamples == 0) return false
        val coverage = opaqueCount.toDouble() / totalSamples.toDouble()
        return coverage >= MIN_FOREGROUND_COVERAGE
    }

    private fun trimTransparentMargins(bitmap: Bitmap, paddingPx: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1

        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                if (Color.alpha(pixels[rowOffset + x]) > ALPHA_THRESHOLD) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) return bitmap

        val left = max(0, minX - paddingPx)
        val top = max(0, minY - paddingPx)
        val right = min(width, maxX + 1 + paddingPx)
        val bottom = min(height, maxY + 1 + paddingPx)
        val cropW = right - left
        val cropH = bottom - top

        if (cropW >= width - 4 && cropH >= height - 4) return bitmap
        return Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
    }

    private fun decodeSampledBitmap(uri: Uri, targetMaxPx: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: return null

        val srcW = boundsOptions.outWidth
        val srcH = boundsOptions.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while (max(srcW / sampleSize, srcH / sampleSize) > targetMaxPx * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun resizeToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val scale = maxDim.toFloat() / maxSide.toFloat()
        val targetW = max(1, (bitmap.width * scale).roundToInt())
        val targetH = max(1, (bitmap.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun savePng(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
    }

    private fun encodePngBytes(bitmap: Bitmap): ByteArray {
        return ByteArrayOutputStream().use { baos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
    }

    companion object {
        const val MAX_DIMENSION_PX = 1024
        private const val CUTOUT_PADDING_PX = 12
        private const val ALPHA_THRESHOLD = 20
        private const val MIN_FOREGROUND_COVERAGE = 0.015
    }
}
