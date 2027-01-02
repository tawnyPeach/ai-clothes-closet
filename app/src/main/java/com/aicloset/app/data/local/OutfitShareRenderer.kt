package com.aicloset.app.data.local

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.aicloset.app.domain.model.CanvasItemPlacement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

object OutfitShareRenderer {

    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val MAX_CACHED_FILES = 10

    suspend fun renderOutfitCard(
        context: Context,
        title: String,
        subtitle: String?,
        garments: List<GarmentEntity>,
        placements: List<CanvasItemPlacement> = emptyList()
    ): Uri = withContext(Dispatchers.IO) {
        val shareDir = File(context.cacheDir, "shared_outfits").apply { if (!exists()) mkdirs() }
        pruneOldFiles(shareDir)

        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Editorial warm alabaster backdrop with subtle vertical gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, CARD_HEIGHT.toFloat(),
                intArrayOf(Color.parseColor("#F8F7F4"), Color.parseColor("#F2F0EB")),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // Subtle inner studio stage frame with 2px editorial hairline border
        val stageRect = RectF(60f, 185f, CARD_WIDTH - 60f, CARD_HEIGHT - 165f)
        val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#ECEEF0")
        }
        canvas.drawRoundRect(stageRect, 44f, 44f, stagePaint)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#E6E3DC")
        }
        canvas.drawRoundRect(stageRect, 44f, 44f, borderPaint)

        // Editorial serif header text
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#141413")
            textSize = 54f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cleanTitle = title.ifBlank { "Styled Outfit" }.take(34)
        canvas.drawText(cleanTitle, CARD_WIDTH / 2f, 108f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6E6B64")
            textSize = 29f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val cleanSub = subtitle?.takeIf { it.isNotBlank() }?.take(48)
            ?: "${garments.size} piece${if (garments.size == 1) "" else "s"} · Curated flat-lay"
        canvas.drawText(cleanSub, CARD_WIDTH / 2f, 152f, subPaint)

        val byId = garments.associateBy { it.id }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(32, 0, 0, 0)
        }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (placements.isNotEmpty()) {
            val sortedPlacements = placements.sortedBy { it.zIndex }
            val stageW = stageRect.width()
            val stageH = stageRect.height()
            val baseItemSize = 320f

            for (placement in sortedPlacements) {
                val garment = byId[placement.garmentId] ?: continue
                val bmp = decodeScaledGarment(garment.displayImagePath(), 640) ?: continue
                try {
                    val cx = stageRect.left + placement.xFraction.coerceIn(0.08f, 0.92f) * stageW
                    val cy = stageRect.top + placement.yFraction.coerceIn(0.08f, 0.92f) * stageH
                    val boxSize = baseItemSize * placement.scale.coerceIn(0.45f, 2.2f)
                    val fitScale = min(boxSize / bmp.width.toFloat(), boxSize / bmp.height.toFloat())
                    val drawW = bmp.width * fitScale
                    val drawH = bmp.height * fitScale

                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.rotate(placement.rotationDeg)
                    // Soft floor shadow under cutout
                    val shadowRect = RectF(-drawW * 0.36f, drawH * 0.34f, drawW * 0.36f, drawH * 0.48f)
                    canvas.drawOval(shadowRect, shadowPaint)
                    canvas.drawBitmap(
                        bmp,
                        null,
                        RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f),
                        bmpPaint
                    )
                    canvas.restore()
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        } else {
            val shown = garments.take(6)
            val count = shown.size
            if (count > 0) {
                val cols = when {
                    count == 1 -> 1
                    count <= 4 -> 2
                    else -> 3
                }
                val rows = ceil(count.toDouble() / cols.toDouble()).toInt()
                val cellW = stageRect.width() / cols
                val cellH = stageRect.height() / rows
                val pad = 34f

                shown.forEachIndexed { index, garment ->
                    val r = index / cols
                    val c = index % cols
                    val cellLeft = stageRect.left + c * cellW
                    val cellTop = stageRect.top + r * cellH
                    val bmp = decodeScaledGarment(garment.displayImagePath(), 560) ?: return@forEachIndexed
                    try {
                        val maxW = (cellW - pad * 2f).coerceAtLeast(80f)
                        val maxH = (cellH - pad * 2.4f).coerceAtLeast(80f)
                        val fitScale = min(maxW / bmp.width.toFloat(), maxH / bmp.height.toFloat())
                        val drawW = bmp.width * fitScale
                        val drawH = bmp.height * fitScale
                        val cx = cellLeft + cellW / 2f
                        val cy = cellTop + cellH / 2f - 10f

                        val shadowRect = RectF(
                            cx - drawW * 0.35f,
                            cy + drawH * 0.40f,
                            cx + drawW * 0.35f,
                            cy + drawH * 0.50f
                        )
                        canvas.drawOval(shadowRect, shadowPaint)
                        canvas.drawBitmap(
                            bmp,
                            null,
                            RectF(cx - drawW / 2f, cy - drawH / 2f, cx + drawW / 2f, cy + drawH / 2f),
                            bmpPaint
                        )
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            }
        }

        // Piece summary strip & subtle branding footer
        val itemNamesLine = garments.take(4).joinToString(" · ") { it.name }.take(64)
        val namesPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6E6B64")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        if (itemNamesLine.isNotBlank()) {
            canvas.drawText(itemNamesLine, CARD_WIDTH / 2f, CARD_HEIGHT - 108f, namesPaint)
        }

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#141413")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.22f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("MYWARDROBE", CARD_WIDTH / 2f, CARD_HEIGHT - 56f, brandPaint)

        val outFile = File(shareDir, "outfit_${UUID.randomUUID()}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            fos.flush()
        }
        bitmap.recycle()

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    fun shareOutfitPng(context: Context, uri: Uri, title: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Share Outfit Card")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun decodeScaledGarment(path: String, maxDim: Int): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim * 2) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        )
    }

    private fun pruneOldFiles(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.size > MAX_CACHED_FILES) {
            files.drop(MAX_CACHED_FILES).forEach { runCatching { it.delete() } }
        }
    }
}
