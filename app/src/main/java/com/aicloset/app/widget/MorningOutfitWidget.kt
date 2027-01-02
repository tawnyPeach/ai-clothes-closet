package com.aicloset.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.aicloset.app.ClosetApplication
import com.aicloset.app.MainActivity
import com.aicloset.app.R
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

    @Composable
    private fun WidgetBody(
        snapshot: WidgetOutfitSnapshot?,
        thumbnails: List<Bitmap>
    ) {
        val titleColor = ColorProvider(day = Color(0xFF141413), night = Color(0xFFF8F7F4))
        val subtleColor = ColorProvider(day = Color(0xFF6E6B64), night = Color(0xFFB5B2AC))
        val primaryPillText = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF141413))
        val wornPillText = ColorProvider(day = Color(0xFF1A3625), night = Color(0xFFAECEB6))
        val weatherPillText = ColorProvider(day = Color(0xFF141413), night = Color(0xFFF3F1EC))

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_glass_bg))
                .padding(14.dpGlance),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (snapshot == null) {
                Text(
                    text = "TODAY'S LOOK",
                    style = TextStyle(
                        color = subtleColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.SansSerif
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(4.dpGlance))
                Text(
                    text = "MyWardrobe",
                    style = TextStyle(
                        color = titleColor,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Serif
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(6.dpGlance))
                Text(
                    text = "Open Stylist to curate your weather-matched look for today.",
                    style = TextStyle(
                        color = subtleColor,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif
                    ),
                    maxLines = 2
                )
                Spacer(modifier = GlanceModifier.height(12.dpGlance))
                Box(
                    modifier = GlanceModifier
                        .height(36.dpGlance)
                        .background(ImageProvider(R.drawable.widget_pill_primary))
                        .clickable(actionStartActivity<MainActivity>())
                        .padding(horizontal = 18.dpGlance),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Open Stylist →",
                        style = TextStyle(
                            color = primaryPillText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.SansSerif
                        ),
                        maxLines = 1
                    )
                }
            } else {
                // Header row: eyebrow + Serif outfit title on left, frosted weather pill on right
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "MYWARDROBE · ${snapshot.locationLabel.substringBefore(",").uppercase()}",
                            style = TextStyle(
                                color = subtleColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.height(1.dpGlance))
                        Text(
                            text = snapshot.outfitName,
                            style = TextStyle(
                                color = titleColor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Serif
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(8.dpGlance))
                    Box(
                        modifier = GlanceModifier
                            .background(ImageProvider(R.drawable.widget_glass_pill))
                            .padding(horizontal = 10.dpGlance, vertical = 5.dpGlance),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = snapshot.weatherLine,
                            style = TextStyle(
                                color = weatherPillText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.height(10.dpGlance))

                // Center showcase: equal-width frosted studio garment tiles
                if (thumbnails.isNotEmpty()) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(actionStartActivity<MainActivity>()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        thumbnails.take(3).forEachIndexed { idx, bmp ->
                            if (idx > 0) {
                                Spacer(modifier = GlanceModifier.width(8.dpGlance))
                            }
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(74.dpGlance)
                                    .background(ImageProvider(R.drawable.widget_glass_tile))
                                    .padding(6.dpGlance),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    provider = ImageProvider(bmp),
                                    contentDescription = snapshot.itemNames.getOrNull(idx) ?: snapshot.outfitName,
                                    contentScale = ContentScale.Fit,
                                    modifier = GlanceModifier.fillMaxSize()
                                )
                            }
                        }
                    }
                } else if (snapshot.itemNames.isNotEmpty()) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .background(ImageProvider(R.drawable.widget_glass_tile))
                            .clickable(actionStartActivity<MainActivity>())
                            .padding(horizontal = 12.dpGlance, vertical = 10.dpGlance),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = snapshot.itemNames.joinToString(" · "),
                            style = TextStyle(
                                color = titleColor,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.SansSerif
                            ),
                            maxLines = 2
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.height(10.dpGlance))

                // Bottom action row: custom full-pill primary CTA + frosted Stylist → pill
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val primaryBg = if (snapshot.isWornToday) {
                        R.drawable.widget_pill_worn
                    } else {
                        R.drawable.widget_pill_primary
                    }
                    val primaryFg = if (snapshot.isWornToday) wornPillText else primaryPillText
                    Box(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .height(36.dpGlance)
                            .background(ImageProvider(primaryBg))
                            .clickable(actionRunCallback<WearWidgetOutfitAction>())
                            .padding(horizontal = 14.dpGlance),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (snapshot.isWornToday) "✓ Worn Today" else "Wear Today",
                            style = TextStyle(
                                color = primaryFg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = GlanceModifier.width(8.dpGlance))
                    Box(
                        modifier = GlanceModifier
                            .height(36.dpGlance)
                            .background(ImageProvider(R.drawable.widget_glass_pill))
                            .clickable(actionStartActivity<MainActivity>())
                            .padding(horizontal = 14.dpGlance),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Stylist →",
                            style = TextStyle(
                                color = weatherPillText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif
                            ),
                            maxLines = 1
                        )
                    }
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
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > 480) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        val maxSide = max(decoded.width, decoded.height)
        if (maxSide <= 240) return decoded
        val scale = 240f / maxSide.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        scaled
    }.getOrNull()

    private val Int.dpGlance: Dp
        get() = Dp(this.toFloat())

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
