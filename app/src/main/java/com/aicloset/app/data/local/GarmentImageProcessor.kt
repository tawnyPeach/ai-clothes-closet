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
import android.graphics.Rect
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

    private val importQueueDir: File
        get() = File(context.filesDir, "import_queue").apply { if (!exists()) mkdirs() }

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

    suspend fun stageUriForBackgroundImport(uri: Uri): File = withContext(Dispatchers.IO) {
        val stagedFile = File(importQueueDir, "staged_${UUID.randomUUID()}.img")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(stagedFile).use { output ->
                input.copyTo(output)
                output.flush()
            }
        } ?: throw IOException("Unable to read selected image for background import.")
        if (!stagedFile.exists() || stagedFile.length() == 0L) {
            runCatching { stagedFile.delete() }
            throw IOException("Selected image appears to be empty.")
        }
        stagedFile
    }

    fun cleanupStagedImportFiles(files: List<File>) {
        for (file in files) {
            runCatching { if (file.exists()) file.delete() }
        }
    }

    fun decodeImageDimensions(path: String): Pair<Int, Int>? {
        val file = File(path)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return if (opts.outWidth > 0 && opts.outHeight > 0) {
            opts.outWidth to opts.outHeight
        } else {
            null
        }
    }

    suspend fun resetCutoutFromOriginal(
        originalPath: String,
        existingCutoutPath: String
    ): String = withContext(Dispatchers.IO) {
        val originalFile = File(originalPath)
        if (!originalFile.exists()) throw IOException("Original photo not found on device.")
        val newCutoutFile = File(garmentsDir, "cutout_${UUID.randomUUID()}.png")
        originalFile.copyTo(newCutoutFile, overwrite = true)
        val oldCutout = File(existingCutoutPath)
        if (oldCutout.exists() && oldCutout.absolutePath != originalFile.absolutePath && oldCutout.absolutePath != newCutoutFile.absolutePath) {
            runCatching { oldCutout.delete() }
        }
        newCutoutFile.absolutePath
    }

    suspend fun processGarmentUri(
        uri: Uri,
        applyStudioPolish: Boolean = true
    ): ProcessedGarmentImages = withContext(Dispatchers.IO) {
        val rawLoaded = loadAndResizeBitmap(uri)
            ?: throw IOException("Unable to decode the selected image.")
        val resized = ensureSoftwareArgb8888(rawLoaded)
        if (resized !== rawLoaded && !rawLoaded.isRecycled) {
            rawLoaded.recycle()
        }

        val id = UUID.randomUUID().toString()
        val originalFile = File(garmentsDir, "orig_$id.png")
        val cutoutFile = File(garmentsDir, "cutout_$id.png")

        val segmented = runSubjectSegmentation(resized)
        val usedSegmentation = segmented != null

        // Crop BOTH original and cutout with the exact same foreground rect so touch-up Restore stays 1:1 aligned.
        val cropRect = segmented?.let { computeForegroundCropRect(it, CUTOUT_PADDING_PX) }
        val alignedOriginal = if (cropRect != null) {
            val safeRight = min(resized.width, cropRect.right)
            val safeBottom = min(resized.height, cropRect.bottom)
            val safeLeft = max(0, cropRect.left)
            val safeTop = max(0, cropRect.top)
            if (safeRight > safeLeft && safeBottom > safeTop) {
                Bitmap.createBitmap(resized, safeLeft, safeTop, safeRight - safeLeft, safeBottom - safeTop)
            } else {
                resized
            }
        } else {
            resized
        }

        val croppedCutout = if (segmented != null && cropRect != null) {
            Bitmap.createBitmap(segmented, cropRect.left, cropRect.top, cropRect.width(), cropRect.height())
        } else {
            segmented ?: resized
        }

        savePng(alignedOriginal, originalFile)

        val finalBitmap = if (applyStudioPolish) {
            val mutableCopy = if (croppedCutout.isMutable) {
                croppedCutout
            } else {
                croppedCutout.copy(Bitmap.Config.ARGB_8888, true) ?: croppedCutout
            }
            applyStudioLightingPolish(mutableCopy)
            mutableCopy
        } else {
            croppedCutout
        }

        val pngBytes = encodePngBytes(finalBitmap)
        FileOutputStream(cutoutFile).use { out ->
            out.write(pngBytes)
            out.flush()
        }

        // Release intermediate bitmaps promptly to avoid heap pressure during batch imports
        val toRecycle = linkedSetOf(finalBitmap, croppedCutout, alignedOriginal, segmented, resized)
        for (bmp in toRecycle) {
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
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

    private fun computeForegroundCropRect(bitmap: Bitmap, paddingPx: Int): Rect? {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val alphas = IntArray(pixels.size) { Color.alpha(pixels[it]) }
        val bounds = computeBoundingRect(
            alphaGrid = alphas,
            width = width,
            height = height,
            paddingPx = paddingPx,
            alphaThreshold = ALPHA_THRESHOLD
        ) ?: return null
        return Rect(bounds[0], bounds[1], bounds[2], bounds[3])
    }

    /**
     * Applies gentle gray-world white balance (blended at 30%), exposure lift for dark photos,
     * and mild contrast polish strictly to opaque garment pixels while preserving transparency.
     */
    private fun applyStudioLightingPolish(bitmap: Bitmap) {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var sumLuma = 0.0
        var count = 0L

        for (pixel in pixels) {
            if (Color.alpha(pixel) > 180) {
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                sumR += r
                sumG += g
                sumB += b
                sumLuma += 0.299 * r + 0.587 * g + 0.114 * b
                count++
            }
        }
        if (count < 64L) return

        val avgR = (sumR.toDouble() / count).coerceAtLeast(1.0)
        val avgG = (sumG.toDouble() / count).coerceAtLeast(1.0)
        val avgB = (sumB.toDouble() / count).coerceAtLeast(1.0)
        val avgGray = (avgR + avgG + avgB) / 3.0

        // Blend gray-world gains at 30% so vivid garment colors stay true while yellow casts soften
        val wbR = (1.0 + 0.30 * ((avgGray / avgR) - 1.0)).coerceIn(0.85, 1.18)
        val wbG = (1.0 + 0.30 * ((avgGray / avgG) - 1.0)).coerceIn(0.85, 1.18)
        val wbB = (1.0 + 0.30 * ((avgGray / avgB) - 1.0)).coerceIn(0.85, 1.18)

        val avgLuma = sumLuma / count
        val exposureGain = if (avgLuma < 115.0) {
            (1.0 + ((115.0 - avgLuma) / 255.0) * 0.45).coerceIn(1.0, 1.24)
        } else {
            1.0
        }
        val contrastFactor = 1.05

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val a = Color.alpha(pixel)
            if (a <= 180) continue

            val nr = (((Color.red(pixel) * wbR * exposureGain) - 128.0) * contrastFactor + 128.0)
                .roundToInt().coerceIn(0, 255)
            val ng = (((Color.green(pixel) * wbG * exposureGain) - 128.0) * contrastFactor + 128.0)
                .roundToInt().coerceIn(0, 255)
            val nb = (((Color.blue(pixel) * wbB * exposureGain) - 128.0) * contrastFactor + 128.0)
                .roundToInt().coerceIn(0, 255)

            pixels[i] = Color.argb(a, nr, ng, nb)
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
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
        internal const val CUTOUT_PADDING_PX = 36
        internal const val ALPHA_THRESHOLD = 20
        private const val MIN_FOREGROUND_COVERAGE = 0.015

        internal fun computeBoundingRect(
            alphaGrid: IntArray,
            width: Int,
            height: Int,
            paddingPx: Int,
            alphaThreshold: Int = ALPHA_THRESHOLD
        ): IntArray? {
            if (width <= 0 || height <= 0 || alphaGrid.size < width * height) return null
            var minX = width
            var minY = height
            var maxX = -1
            var maxY = -1

            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    if (alphaGrid[rowOffset + x] > alphaThreshold) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }

            if (maxX < minX || maxY < minY) return null

            val left = max(0, minX - paddingPx)
            val top = max(0, minY - paddingPx)
            val right = min(width, maxX + 1 + paddingPx)
            val bottom = min(height, maxY + 1 + paddingPx)
            val cropW = right - left
            val cropH = bottom - top

            if (cropW >= width - 4 && cropH >= height - 4) return null
            return intArrayOf(left, top, right, bottom)
        }

        fun buildStudioPromptForGarment(garment: GarmentEntity): String {
            val colorText = listOfNotNull(
                garment.primaryColor.takeIf { it.isNotBlank() },
                garment.secondaryColor?.takeIf { it.isNotBlank() }?.let { "and $it accents" }
            ).joinToString(" ")
            val detailParts = listOfNotNull(
                colorText.takeIf { it.isNotBlank() },
                garment.material.takeIf { it.isNotBlank() && !it.equals("TBD", ignoreCase = true) },
                garment.fit.lowercase().replace('_', ' ').takeIf { it.isNotBlank() }?.let { "$it fit" },
                garment.subcategory.ifBlank { garment.name }
            ).joinToString(" ")
            return "Professional e-commerce studio product photo of this exact garment ($detailParts). " +
                "Centered flat-lay / ghost-mannequin presentation, neatly smoothed and de-wrinkled, " +
                "removing hangers, hands, bed, floor, or background clutter. " +
                "Soft diffused daylight studio lighting with a clean solid neutral light-grey background (#ECEEF0) " +
                "and a subtle natural contact shadow beneath. Preserve the exact fabric texture, color, stitching, " +
                "buttons, logos, and proportions of the original item. No text, labels, watermarks, or mannequins."
        }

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
