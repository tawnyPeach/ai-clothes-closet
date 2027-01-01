package com.aicloset.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import com.aicloset.app.ClosetApplication
import com.aicloset.app.MainActivity
import com.aicloset.app.domain.model.WidgetOutfitSnapshot
import java.io.File
import kotlin.math.max

class MorningOutfitWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContainer = (context.applicationContext as ClosetApplication).container
        val snapshot = appContainer.settingsDataStore.getWidgetOutfitSnapshot()
        val thumbBitmaps = snapshot?.resolvedImagePaths()
            ?.mapNotNull { loadWidgetThumbnail(it) }
            .orEmpty()

        provideContent {
            GlanceTheme {
                WidgetBody(snapshot = snapshot, thumbnails = thumbBitmaps)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun WidgetBody(
        snapshot: WidgetOutfitSnapshot?,
        thumbnails: List<Bitmap>
    ) {
        val cardBg = ColorProvider(day = Color(0xFFF5F2EC), night = Color(0xFF1D1F1B))
        val titleColor = ColorProvider(day = Color(0xFF1C1C1A), night = Color(0xFFECEAE4))
        val subtleColor = ColorProvider(day = Color(0xFF5C5A54), night = Color(0xFFB3B0A7))
        val studioTileBg = ColorProvider(day = Color(0xFFECEEF0), night = Color(0xFF282B2E))

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(cardBg)
                .cornerRadius(20.dpGlance)
                .padding(14.dpGlance),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (snapshot == null) {
                Text(
                    text = "AI Closet · Today's Outfit",
                    style = TextStyle(color = titleColor, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = GlanceModifier.height(6.dpGlance))
                Text(
                    text = "Open Stylist to generate your weather-matched look for today.",
                    style = TextStyle(color = subtleColor)
                )
                Spacer(modifier = GlanceModifier.height(10.dpGlance))
                Button(
                    text = "Open App",
                    onClick = actionStartActivity<MainActivity>()
                )
            } else {
                Text(
                    text = "${snapshot.locationLabel} · ${snapshot.weatherLine}",
                    style = TextStyle(color = subtleColor),
                    maxLines = 1
                )
                Text(
                    text = snapshot.outfitName,
                    style = TextStyle(color = titleColor, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                if (thumbnails.isNotEmpty()) {
                    Spacer(modifier = GlanceModifier.height(8.dpGlance))
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        thumbnails.take(3).forEachIndexed { idx, bmp ->
                            if (idx > 0) {
                                Spacer(modifier = GlanceModifier.width(8.dpGlance))
                            }
                            Box(
                                modifier = GlanceModifier
                                    .size(56.dpGlance)
                                    .background(studioTileBg)
                                    .cornerRadius(12.dpGlance)
                                    .padding(4.dpGlance),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    provider = ImageProvider(bmp),
                                    contentDescription = snapshot.itemNames.getOrNull(idx) ?: snapshot.outfitName,
                                    modifier = GlanceModifier.fillMaxSize()
                                )
                            }
                        }
                    }
                } else if (snapshot.itemNames.isNotEmpty()) {
                    Text(
                        text = snapshot.itemNames.joinToString(" · "),
                        style = TextStyle(color = subtleColor),
                        maxLines = 1
                    )
                }

                Spacer(modifier = GlanceModifier.height(10.dpGlance))

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        text = if (snapshot.isWornToday) "Worn Today ✓" else "Wear It",
                        onClick = actionRunCallback<WearWidgetOutfitAction>()
                    )
                    Spacer(modifier = GlanceModifier.width(8.dpGlance))
                    Button(
                        text = "Open",
                        onClick = actionStartActivity<MainActivity>()
                    )
                }
            }
        }
    }

    private fun loadWidgetThumbnail(path: String): Bitmap? = runCatching {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > 320) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        val maxSide = max(decoded.width, decoded.height)
        if (maxSide <= 160) return decoded
        val scale = 160f / maxSide.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        scaled
    }.getOrNull()

    private val Int.dpGlance
        get() = androidx.compose.ui.unit.Dp(this.toFloat())

    companion object {
        suspend fun refreshAll(context: Context) {
            runCatching {
                MorningOutfitWidget().updateAll(context.applicationContext)
            }
        }
    }
}

class WearWidgetOutfitAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val container = (context.applicationContext as ClosetApplication).container
        val snapshot = container.settingsDataStore.getWidgetOutfitSnapshot() ?: return
        if (snapshot.isWornToday || snapshot.itemIds.isEmpty()) return

        container.closetRepository.wearOutfit(
            outfitName = snapshot.outfitName,
            itemIds = snapshot.itemIds,
            weatherSummary = "${snapshot.locationLabel} · ${snapshot.weatherLine}"
        )
        container.settingsDataStore.saveWidgetOutfitSnapshot(
            snapshot.copy(isWornToday = true)
        )
        MorningOutfitWidget.refreshAll(context)
    }
}
