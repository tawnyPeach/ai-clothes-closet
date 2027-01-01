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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class GarmentColorTelemetry(
    val primaryHex: String,
    val primaryR: Int,
    val primaryG: Int,
    val primaryB: Int,
    val primaryCoveragePct: Int,
    val primarySummary: String,
    val secondaryHex: String? = null,
    val secondaryCoveragePct: Int = 0,
    val secondarySummary: String? = null
) {
    fun formatForPrompt(): String = buildString {
        append("Primary measured fabric pixel cluster (~$primaryCoveragePct%): $primaryHex (R=$primaryR, G=$primaryG, B=$primaryB) — $primarySummary.")
        if (secondaryHex != null && secondarySummary != null) {
            append(" Secondary prominent cluster (~$secondaryCoveragePct%): $secondaryHex — $secondarySummary.")
        }
    }
}

data class GarmentTaggingPayload(
    val cutoutOnGreyJpegBytes: ByteArray,
    val originalJpegBytes: ByteArray?,
    val colorTelemetry: GarmentColorTelemetry?
)

data class ProcessedGarmentImages(
    val cutoutPath: String,
    val originalPath: String,
    val cutoutPngBytes: ByteArray,
    val taggingPayload: GarmentTaggingPayload,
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
        val ext = when (context.contentResolver.getType(uri)?.lowercase(Locale.US)) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/jpeg", "image/jpg" -> "jpg"
            else -> "img"
        }
        val stagedFile = File(importQueueDir, "staged_${UUID.randomUUID()}.$ext")
        openUriInputStream(uri)?.use { input ->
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

    suspend fun prepareTaggingPayloadFromFiles(
        cutoutPath: String,
        originalPath: String
    ): GarmentTaggingPayload = withContext(Dispatchers.IO) {
        val cutoutFile = File(cutoutPath).takeIf { cutoutPath.isNotBlank() && it.exists() }
        val origFile = File(originalPath).takeIf { originalPath.isNotBlank() && it.exists() }
        val primarySource = cutoutFile ?: origFile
            ?: throw IOException("Garment image not found on device.")

        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val cutoutBitmap = BitmapFactory.decodeFile(primarySource.absolutePath, opts)
            ?: throw IOException("Unable to decode garment image for tagging.")
        val originalBitmap = if (
            origFile != null && origFile.absolutePath != primarySource.absolutePath
        ) {
            BitmapFactory.decodeFile(origFile.absolutePath, opts)
        } else {
            null
        }

        try {
            buildTaggingPayload(cutoutBitmap, originalBitmap)
        } finally {
            if (!cutoutBitmap.isRecycled) cutoutBitmap.recycle()
            if (originalBitmap != null && !originalBitmap.isRecycled) originalBitmap.recycle()
        }
    }

    /**
     * Copies exact unmodified RGB channels from [originalPath] onto the alpha mask of [cutoutPath]
     * so garments previously washed out by v2.1.0 studio lighting math regain their true colors.
     * Returns the new cutout path if pixels changed, or null if the cutout already matches original RGB.
     */
    suspend fun restoreTrueColorsFromOriginal(
        cutoutPath: String,
        originalPath: String
    ): String? = withContext(Dispatchers.IO) {
        if (cutoutPath.isBlank() || originalPath.isBlank()) return@withContext null
        val cutoutFile = File(cutoutPath)
        val originalFile = File(originalPath)
        if (!cutoutFile.exists() || !originalFile.exists()) return@withContext null
        if (cutoutFile.canonicalPath == originalFile.canonicalPath) return@withContext null

        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val cutoutBmp = BitmapFactory.decodeFile(cutoutFile.absolutePath, opts) ?: return@withContext null
        val origBmp = BitmapFactory.decodeFile(originalFile.absolutePath, opts) ?: run {
            cutoutBmp.recycle()
            return@withContext null
        }

        try {
            if (cutoutBmp.width != origBmp.width || cutoutBmp.height != origBmp.height) {
                return@withContext null
            }

            val width = cutoutBmp.width
            val height = cutoutBmp.height
            val cutoutPixels = IntArray(width * height)
            val origPixels = IntArray(width * height)
            cutoutBmp.getPixels(cutoutPixels, 0, width, 0, 0, width, height)
            origBmp.getPixels(origPixels, 0, width, 0, 0, width, height)

            var opaqueCount = 0
            var changedCount = 0
            for (i in cutoutPixels.indices) {
                val cPx = cutoutPixels[i]
                val alpha = Color.alpha(cPx)
                if (alpha <= ALPHA_THRESHOLD) continue
                opaqueCount++

                val oPx = origPixels[i]
                val oR = Color.red(oPx)
                val oG = Color.green(oPx)
                val oB = Color.blue(oPx)
                if (
                    abs(Color.red(cPx) - oR) >= 3 ||
                    abs(Color.green(cPx) - oG) >= 3 ||
                    abs(Color.blue(cPx) - oB) >= 3
                ) {
                    changedCount++
                }
                cutoutPixels[i] = Color.argb(alpha, oR, oG, oB)
            }

            if (opaqueCount == 0 || changedCount * 100 < opaqueCount) {
                return@withContext null
            }

            val restored = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            restored.setPixels(cutoutPixels, 0, width, 0, 0, width, height)
            val newCutoutFile = File(garmentsDir, "cutout_${UUID.randomUUID()}.png")
            savePng(restored, newCutoutFile)
            restored.recycle()

            if (cutoutFile.exists() && cutoutFile.canonicalPath != originalFile.canonicalPath) {
                runCatching { cutoutFile.delete() }
            }
            newCutoutFile.absolutePath
        } finally {
            if (!cutoutBmp.isRecycled) cutoutBmp.recycle()
            if (!origBmp.isRecycled) origBmp.recycle()
        }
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

        // Preserve exact untouched garment colors — never apply white-balance or exposure shifts.
        savePng(alignedOriginal, originalFile)
        val pngBytes = encodePngBytes(croppedCutout)
        FileOutputStream(cutoutFile).use { out ->
            out.write(pngBytes)
            out.flush()
        }

        val taggingPayload = buildTaggingPayload(
            cutout = croppedCutout,
            original = if (usedSegmentation) alignedOriginal else null
        )

        // Release intermediate bitmaps promptly to avoid heap pressure during batch imports
        val toRecycle = linkedSetOf(croppedCutout, alignedOriginal, segmented, resized)
        for (bmp in toRecycle) {
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }

        ProcessedGarmentImages(
            cutoutPath = cutoutFile.absolutePath,
            originalPath = originalFile.absolutePath,
            cutoutPngBytes = pngBytes,
            taggingPayload = taggingPayload,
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

    private fun buildTaggingPayload(
        cutout: Bitmap,
        original: Bitmap?
    ): GarmentTaggingPayload {
        val colorTelemetry = extractColorTelemetry(cutout)
        val cutoutOnGrey = compositeOntoNeutralGrey(cutout, TAGGING_MAX_DIMENSION_PX)
        val cutoutJpegBytes = encodeJpegBytes(cutoutOnGrey, TAGGING_CUTOUT_JPEG_QUALITY)
        if (!cutoutOnGrey.isRecycled) cutoutOnGrey.recycle()

        val originalJpegBytes = original?.let { orig ->
            val resizedOrig = resizeToMaxDimension(orig, TAGGING_MAX_DIMENSION_PX)
            val bytes = encodeJpegBytes(resizedOrig, TAGGING_ORIGINAL_JPEG_QUALITY)
            if (resizedOrig !== orig && !resizedOrig.isRecycled) {
                resizedOrig.recycle()
            }
            bytes
        }

        return GarmentTaggingPayload(
            cutoutOnGreyJpegBytes = cutoutJpegBytes,
            originalJpegBytes = originalJpegBytes,
            colorTelemetry = colorTelemetry
        )
    }

    private fun extractColorTelemetry(bitmap: Bitmap): GarmentColorTelemetry? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return analyzeArgbColorTelemetry(pixels, width, height)
    }

    private fun compositeOntoNeutralGrey(source: Bitmap, maxDim: Int): Bitmap {
        val (targetW, targetH) = computeScaledDimensions(source.width, source.height, maxDim)
        val w = targetW.coerceAtLeast(1)
        val h = targetH.coerceAtLeast(1)
        val canvasBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(TAGGING_NEUTRAL_GREY_BG)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, Rect(0, 0, w, h), paint)
        return canvasBitmap
    }

    private fun encodeJpegBytes(bitmap: Bitmap, quality: Int): ByteArray {
        return ByteArrayOutputStream().use { baos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            baos.toByteArray()
        }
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

    private fun openUriInputStream(uri: Uri): InputStream? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return null
            val file = File(path)
            return if (file.exists()) FileInputStream(file) else null
        }
        return context.contentResolver.openInputStream(uri)
    }

    private fun decodeWithImageDecoder(uri: Uri): Bitmap {
        val filePath = if (uri.scheme.equals("file", ignoreCase = true)) uri.path else null
        val source = if (filePath != null) {
            ImageDecoder.createSource(File(filePath))
        } else {
            ImageDecoder.createSource(context.contentResolver, uri)
        }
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
        val opened = openUriInputStream(uri)?.use { stream ->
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
            val sampled = openUriInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
            if (sampled != null) return sampled
        }

        return openUriInputStream(uri)?.use { stream ->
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
            openUriInputStream(uri)?.use { stream ->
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
        private const val TAGGING_MAX_DIMENSION_PX = 768
        private const val TAGGING_CUTOUT_JPEG_QUALITY = 92
        private const val TAGGING_ORIGINAL_JPEG_QUALITY = 88
        // Neutral mid-grey (#C8CCD0) provides crisp contrast for both white/cream and black/navy garments.
        private val TAGGING_NEUTRAL_GREY_BG = (0xFF shl 24) or (200 shl 16) or (204 shl 8) or 208
        internal const val CUTOUT_PADDING_PX = 36
        internal const val ALPHA_THRESHOLD = 20
        private const val MIN_FOREGROUND_COVERAGE = 0.015

        private class ColorBin {
            var count: Int = 0
            var sumR: Long = 0L
            var sumG: Long = 0L
            var sumB: Long = 0L

            fun add(r: Int, g: Int, b: Int) {
                count++
                sumR += r
                sumG += g
                sumB += b
            }

            fun meanR(): Double = sumR.toDouble() / count.coerceAtLeast(1)
            fun meanG(): Double = sumG.toDouble() / count.coerceAtLeast(1)
            fun meanB(): Double = sumB.toDouble() / count.coerceAtLeast(1)
        }

        private fun rgbDistance(r1: Double, g1: Double, b1: Double, r2: Double, g2: Double, b2: Double): Double {
            val dr = r1 - r2
            val dg = g1 - g2
            val db = b1 - b2
            return sqrt(dr * dr + dg * dg + db * db)
        }

        private fun formatHexRgb(r: Int, g: Int, b: Int): String =
            String.format(Locale.US, "#%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

        internal fun analyzeArgbColorTelemetry(
            argbPixels: IntArray,
            width: Int,
            height: Int
        ): GarmentColorTelemetry? {
            if (width <= 0 || height <= 0 || argbPixels.size < width * height) return null
            val step = max(1, min(width, height) / 72)

            fun pixelAlpha(x: Int, y: Int): Int = (argbPixels[y * width + x] ushr 24) and 0xFF

            val interiorSamples = ArrayList<Int>()
            val allOpaqueSamples = ArrayList<Int>()

            for (y in 0 until height step step) {
                for (x in 0 until width step step) {
                    val px = argbPixels[y * width + x]
                    val a = (px ushr 24) and 0xFF
                    if (a < 240) continue
                    allOpaqueSamples.add(px)

                    if (a >= 245) {
                        val upOk = (y - step < 0) || pixelAlpha(x, y - step) >= 240
                        val downOk = (y + step >= height) || pixelAlpha(x, y + step) >= 240
                        val leftOk = (x - step < 0) || pixelAlpha(x - step, y) >= 240
                        val rightOk = (x + step >= width) || pixelAlpha(x + step, y) >= 240
                        if (upOk && downOk && leftOk && rightOk) {
                            interiorSamples.add(px)
                        }
                    }
                }
            }

            val samples = if (interiorSamples.size >= 40) interiorSamples else allOpaqueSamples
            if (samples.isEmpty()) return null

            val bins = HashMap<Int, ColorBin>()
            for (px in samples) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val key = ((r / 16) shl 8) or ((g / 16) shl 4) or (b / 16)
                val bin = bins.getOrPut(key) { ColorBin() }
                bin.add(r, g, b)
            }

            val seedPrimary = bins.values.maxByOrNull { it.count } ?: return null
            val pSeedR = seedPrimary.meanR()
            val pSeedG = seedPrimary.meanG()
            val pSeedB = seedPrimary.meanB()

            val remainingBins = ArrayList<ColorBin>()
            var pCount = 0
            var pSumR = 0L
            var pSumG = 0L
            var pSumB = 0L

            for (bin in bins.values) {
                val dist = rgbDistance(bin.meanR(), bin.meanG(), bin.meanB(), pSeedR, pSeedG, pSeedB)
                if (dist <= 30.0) {
                    pCount += bin.count
                    pSumR += bin.sumR
                    pSumG += bin.sumG
                    pSumB += bin.sumB
                } else {
                    remainingBins.add(bin)
                }
            }

            if (pCount == 0) return null
            val primaryR = (pSumR.toDouble() / pCount).roundToInt().coerceIn(0, 255)
            val primaryG = (pSumG.toDouble() / pCount).roundToInt().coerceIn(0, 255)
            val primaryB = (pSumB.toDouble() / pCount).roundToInt().coerceIn(0, 255)
            val primaryCoverage = ((pCount.toDouble() / samples.size.toDouble()) * 100.0).roundToInt().coerceIn(1, 100)

            var secondaryHex: String? = null
            var secondaryCoverage = 0
            var secondarySummary: String? = null

            val seedSecondary = remainingBins.maxByOrNull { it.count }
            if (seedSecondary != null) {
                val sSeedR = seedSecondary.meanR()
                val sSeedG = seedSecondary.meanG()
                val sSeedB = seedSecondary.meanB()
                var sCount = 0
                var sSumR = 0L
                var sSumG = 0L
                var sSumB = 0L
                for (bin in remainingBins) {
                    if (rgbDistance(bin.meanR(), bin.meanG(), bin.meanB(), sSeedR, sSeedG, sSeedB) <= 30.0) {
                        sCount += bin.count
                        sSumR += bin.sumR
                        sSumG += bin.sumG
                        sSumB += bin.sumB
                    }
                }
                val sCov = ((sCount.toDouble() / samples.size.toDouble()) * 100.0).roundToInt()
                if (sCount > 0 && sCov >= 12) {
                    val secR = (sSumR.toDouble() / sCount).roundToInt().coerceIn(0, 255)
                    val secG = (sSumG.toDouble() / sCount).roundToInt().coerceIn(0, 255)
                    val secB = (sSumB.toDouble() / sCount).roundToInt().coerceIn(0, 255)
                    val secDist = rgbDistance(
                        primaryR.toDouble(), primaryG.toDouble(), primaryB.toDouble(),
                        secR.toDouble(), secG.toDouble(), secB.toDouble()
                    )
                    if (secDist >= 42.0) {
                        secondaryHex = formatHexRgb(secR, secG, secB)
                        secondaryCoverage = sCov
                        secondarySummary = describeRgbTone(secR, secG, secB)
                    }
                }
            }

            return GarmentColorTelemetry(
                primaryHex = formatHexRgb(primaryR, primaryG, primaryB),
                primaryR = primaryR,
                primaryG = primaryG,
                primaryB = primaryB,
                primaryCoveragePct = primaryCoverage,
                primarySummary = describeRgbTone(primaryR, primaryG, primaryB),
                secondaryHex = secondaryHex,
                secondaryCoveragePct = secondaryCoverage,
                secondarySummary = secondarySummary
            )
        }

        internal fun describeRgbTone(r: Int, g: Int, b: Int): String {
            val rf = r.coerceIn(0, 255) / 255.0
            val gf = g.coerceIn(0, 255) / 255.0
            val bf = b.coerceIn(0, 255) / 255.0
            val maxC = max(rf, max(gf, bf))
            val minC = min(rf, min(gf, bf))
            val delta = maxC - minC

            val lumaPct = ((0.299 * r + 0.587 * g + 0.114 * b) / 2.55).roundToInt().coerceIn(0, 100)
            val satPct = if (maxC <= 0.0) 0 else ((delta / maxC) * 100.0).roundToInt().coerceIn(0, 100)
            val hue = when {
                delta < 1e-6 -> 0.0
                maxC == rf -> 60.0 * (((gf - bf) / delta) % 6.0)
                maxC == gf -> 60.0 * (((bf - rf) / delta) + 2.0)
                else -> 60.0 * (((rf - gf) / delta) + 4.0)
            }.let { if (it < 0.0) it + 360.0 else it }

            val rMinusB = r - b
            val baseDescription = when {
                lumaPct <= 16 -> when {
                    satPct < 14 && abs(r - b) < 10 && abs(g - b) < 10 -> "near-black neutral"
                    b > r && b >= g -> "very dark cool navy/blue undertone (B>R)"
                    r > b + 6 && g >= b -> "very dark espresso/brown undertone (R>B)"
                    g >= r && g > b -> "very dark forest/olive green undertone"
                    else -> "very dark tinted shade"
                }
                lumaPct >= 86 -> when {
                    satPct <= 4 && abs(r - b) <= 6 -> "crisp white neutral"
                    r > b + 6 -> "warm off-white / cream / ecru undertone (R>B)"
                    b > r + 6 -> "cool ice/light-blue white undertone"
                    else -> "soft off-white neutral"
                }
                satPct <= 24 -> when {
                    r > b + 8 && r >= g && g >= b -> {
                        if (lumaPct >= 66) {
                            "warm stone / sand / greige undertone (R>G>B, R-B=+$rMinusB)"
                        } else {
                            "warm grey-brown / taupe / greige undertone (R>G>B, R-B=+$rMinusB)"
                        }
                    }
                    b > r + 8 -> "cool slate / blue-grey undertone (B>R)"
                    g > r + 5 && g > b + 5 -> "muted sage / grey-green undertone"
                    else -> "neutral ${
                        when {
                            lumaPct < 36 -> "charcoal / dark grey"
                            lumaPct < 68 -> "medium grey"
                            else -> "light grey"
                        }
                    }"
                }
                else -> when {
                    hue < 18.0 || hue >= 340.0 -> when {
                        lumaPct < 32 -> "burgundy / maroon family"
                        lumaPct >= 68 -> "blush / dusty pink family"
                        else -> "red / rust / terracotta family"
                    }
                    hue < 48.0 -> when {
                        lumaPct < 32 -> "brown / espresso family"
                        lumaPct >= 68 -> "beige / sand / cream family"
                        else -> "camel / tan / rust-brown family"
                    }
                    hue < 75.0 -> when {
                        lumaPct < 42 -> "olive / dark khaki family"
                        else -> "khaki / mustard family"
                    }
                    hue < 165.0 -> when {
                        lumaPct < 32 -> "forest / dark green family"
                        satPct < 40 -> "sage / muted green family"
                        else -> "green family"
                    }
                    hue < 255.0 -> when {
                        lumaPct < 30 -> "navy / dark denim blue family"
                        lumaPct >= 68 -> "sky / light blue family"
                        else -> "denim / blue / teal family"
                    }
                    else -> when {
                        lumaPct < 36 -> "plum / dark purple family"
                        lumaPct >= 68 -> "lavender / mauve family"
                        else -> "purple / berry family"
                    }
                }
            }
            return "$baseDescription (lightness $lumaPct%, sat $satPct%)"
        }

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
