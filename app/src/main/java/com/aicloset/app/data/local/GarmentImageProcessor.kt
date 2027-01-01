package com.aicloset.app.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.aicloset.app.domain.model.BrushMode
import com.aicloset.app.domain.model.BrushStroke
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
        val rawLoaded = loadAndResizeBitmap(uri)
            ?: throw IOException("Unable to decode the selected image.")
        val resized = ensureSoftwareArgb8888(rawLoaded)
        if (resized !== rawLoaded && !rawLoaded.isRecycled) {
            rawLoaded.recycle()
        }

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
        if (finalBitmap !== resized && finalBitmap !== segmented && !finalBitmap.isRecycled) {
            finalBitmap.recycle()
        }
        if (segmented != null && segmented !== resized && !segmented.isRecycled) {
            segmented.recycle()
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

    suspend fun readImageBytes(path: String): ByteArray = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) throw IOException("Image file not found on device.")
        file.readBytes()
    }

    suspend fun saveTouchedUpCutout(
        originalPath: String,
        existingCutoutPath: String,
        strokes: List<BrushStroke>
    ): String = withContext(Dispatchers.IO) {
        val cutoutFile = File(existingCutoutPath)
        val originalFile = File(originalPath)
        val baseSource = if (cutoutFile.exists()) cutoutFile else originalFile
        if (!baseSource.exists()) throw IOException("Garment image not found.")

        val decodedCutout = BitmapFactory.decodeFile(
            baseSource.absolutePath,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        ) ?: throw IOException("Unable to decode garment cutout for editing.")

        val mutable = decodedCutout.copy(Bitmap.Config.ARGB_8888, true)
        if (mutable !== decodedCutout && !decodedCutout.isRecycled) {
            decodedCutout.recycle()
        }

        val width = mutable.width
        val height = mutable.height
        val canvas = Canvas(mutable)

        val scaledOriginal: Bitmap? = if (
            originalFile.exists() && strokes.any { it.mode == BrushMode.RESTORE }
        ) {
            val rawOrig = BitmapFactory.decodeFile(
                originalFile.absolutePath,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            )
            if (rawOrig != null && (rawOrig.width != width || rawOrig.height != height)) {
                val scaled = Bitmap.createScaledBitmap(rawOrig, width, height, true)
                rawOrig.recycle()
                scaled
            } else {
                rawOrig
            }
        } else {
            null
        }

        val restoreShader = scaledOriginal?.let {
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val minDim = min(width, height).toFloat().coerceAtLeast(1f)

        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            if (stroke.mode == BrushMode.RESTORE && restoreShader == null) continue
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (stroke.radiusFraction * minDim * 2f).coerceAtLeast(4f)
                if (stroke.mode == BrushMode.ERASE) {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    color = Color.TRANSPARENT
                } else {
                    shader = restoreShader
                }
            }

            if (stroke.points.size == 1) {
                val (nx, ny) = stroke.points.first()
                paint.style = Paint.Style.FILL
                canvas.drawCircle(nx * width, ny * height, paint.strokeWidth / 2f, paint)
            } else {
                val path = Path()
                val (startX, startY) = stroke.points.first()
                path.moveTo(startX * width, startY * height)
                for (i in 1 until stroke.points.size) {
                    val (nx, ny) = stroke.points[i]
                    path.lineTo(nx * width, ny * height)
                }
                canvas.drawPath(path, paint)
            }
        }

        val newCutoutFile = File(garmentsDir, "cutout_${UUID.randomUUID()}.png")
        savePng(mutable, newCutoutFile)
        mutable.recycle()
        scaledOriginal?.recycle()

        // Delete old cutout so Coil cache keys update cleanly to the new filename.
        if (cutoutFile.exists() && cutoutFile.absolutePath != originalFile.absolutePath) {
            runCatching { cutoutFile.delete() }
        }
        newCutoutFile.absolutePath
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

    private fun loadAndResizeBitmap(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching { decodeWithImageDecoder(uri) }.getOrNull()
            if (decoded != null) {
                val resized = resizeToMaxDimension(decoded, MAX_DIMENSION_PX)
                if (resized !== decoded && !decoded.isRecycled) {
                    decoded.recycle()
                }
                return resized
            }
        }

        val fallback = decodeWithBitmapFactory(uri, MAX_DIMENSION_PX) ?: return null
        val upright = applyExifOrientation(uri, fallback)
        if (upright !== fallback && !fallback.isRecycled) {
            fallback.recycle()
        }
        val resized = resizeToMaxDimension(upright, MAX_DIMENSION_PX)
        if (resized !== upright && !upright.isRecycled) {
            upright.recycle()
        }
        return resized
    }

    private fun decodeWithImageDecoder(uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val srcW = info.size.width
            val srcH = info.size.height
            val (targetW, targetH) = computeScaledDimensions(srcW, srcH, MAX_DIMENSION_PX)
            if (targetW < srcW || targetH < srcH) {
                decoder.setTargetSize(targetW, targetH)
            }
        }
    }

    private fun decodeWithBitmapFactory(uri: Uri, targetMaxPx: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val opened = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
            true
        } ?: false
        if (!opened) return null

        val srcW = boundsOptions.outWidth
        val srcH = boundsOptions.outHeight
        if (srcW > 0 && srcH > 0) {
            val sampleSize = computeInSampleSize(srcW, srcH, targetMaxPx)
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
            if (sampled != null) return sampled
        }

        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }

    private fun ensureSoftwareArgb8888(bitmap: Bitmap): Bitmap {
        val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        if (!isHardware && bitmap.config == Bitmap.Config.ARGB_8888) {
            return bitmap
        }
        return bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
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
        val (targetW, targetH) = computeScaledDimensions(bitmap.width, bitmap.height, maxDim)
        if (targetW == bitmap.width && targetH == bitmap.height) return bitmap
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

        internal fun computeScaledDimensions(
            srcWidth: Int,
            srcHeight: Int,
            maxDim: Int
        ): Pair<Int, Int> {
            val maxSide = max(srcWidth, srcHeight)
            if (maxSide <= maxDim || srcWidth <= 0 || srcHeight <= 0 || maxDim <= 0) {
                return srcWidth to srcHeight
            }
            val scale = maxDim.toFloat() / maxSide.toFloat()
            val targetW = max(1, (srcWidth * scale).roundToInt())
            val targetH = max(1, (srcHeight * scale).roundToInt())
            return targetW to targetH
        }

        internal fun computeInSampleSize(
            srcWidth: Int,
            srcHeight: Int,
            targetMaxPx: Int
        ): Int {
            if (srcWidth <= 0 || srcHeight <= 0 || targetMaxPx <= 0) return 1
            var sampleSize = 1
            while (max(srcWidth / sampleSize, srcHeight / sampleSize) > targetMaxPx * 2) {
                sampleSize *= 2
            }
            return sampleSize
        }
    }
}
