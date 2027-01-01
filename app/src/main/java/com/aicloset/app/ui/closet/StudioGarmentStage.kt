package com.aicloset.app.ui.closet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aicloset.app.ui.theme.LocalDarkTheme
import com.aicloset.app.ui.theme.LocalStudioPolish
import com.aicloset.app.ui.theme.StudioCardDark
import com.aicloset.app.ui.theme.StudioCardHighlightDark
import com.aicloset.app.ui.theme.StudioCardHighlightLight
import com.aicloset.app.ui.theme.StudioCardLight
import java.io.File

@Composable
fun StudioGarmentStage(
    imagePath: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    contentPadding: Dp = 10.dp,
    showShadow: Boolean = true,
    fallback: @Composable BoxScope.() -> Unit
) {
    val studioEnabled = LocalStudioPolish.current
    val darkTheme = LocalDarkTheme.current
    val hasImage = imagePath.isNotBlank() && File(imagePath).exists()

    val baseModifier = if (studioEnabled) {
        val centerColor = if (darkTheme) StudioCardHighlightDark else StudioCardHighlightLight
        val edgeColor = if (darkTheme) StudioCardDark else StudioCardLight
        modifier
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(centerColor, edgeColor)
                )
            )
    } else {
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
    }

    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center
    ) {
        if (hasImage) {
            if (studioEnabled && showShadow) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val shadowW = size.width * 0.56f
                    val shadowH = size.height * 0.085f
                    drawOval(
                        color = if (darkTheme) Color.Black.copy(alpha = 0.36f) else Color.Black.copy(alpha = 0.11f),
                        topLeft = Offset((size.width - shadowW) / 2f, size.height * 0.80f),
                        size = Size(shadowW, shadowH)
                    )
                }
            }
            AsyncImage(
                model = File(imagePath),
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentScale = ContentScale.Fit
            )
        } else {
            fallback()
        }
    }
}
