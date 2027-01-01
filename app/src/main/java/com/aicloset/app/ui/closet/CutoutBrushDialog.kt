package com.aicloset.app.ui.closet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixOff
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.domain.model.BrushMode
import com.aicloset.app.domain.model.BrushStroke
import java.io.File
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CutoutBrushDialog(
    garment: GarmentEntity,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<BrushStroke>) -> Unit
) {
    var mode by remember { mutableStateOf(BrushMode.ERASE) }
    var radiusFraction by remember { mutableFloatStateOf(0.055f) }
    val strokes = remember { mutableStateListOf<BrushStroke>() }
    var activePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Touch Up Cutout") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                        }
                    }
                )

                Text(
                    text = "Paint with Erase to clear leftover background, or Restore to bring back clipped edges from the original photo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(Modifier.height(12.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                    // Faint original underneath helps guide Restore strokes
                    if (garment.originalImagePath.isNotBlank() && File(garment.originalImagePath).exists()) {
                        AsyncImage(
                            model = File(garment.originalImagePath),
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.22f),
                            contentScale = ContentScale.FillBounds
                        )
                    }

                    AsyncImage(
                        model = File(garment.imagePath),
                        contentDescription = garment.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(mode, radiusFraction, widthPx, heightPx) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activePoints = listOf(
                                            (offset.x / widthPx).coerceIn(0f, 1f) to
                                                (offset.y / heightPx).coerceIn(0f, 1f)
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pt = (change.position.x / widthPx).coerceIn(0f, 1f) to
                                            (change.position.y / heightPx).coerceIn(0f, 1f)
                                        activePoints = activePoints + pt
                                    },
                                    onDragEnd = {
                                        if (activePoints.isNotEmpty()) {
                                            strokes.add(
                                                BrushStroke(
                                                    points = activePoints,
                                                    radiusFraction = radiusFraction,
                                                    mode = mode
                                                )
                                            )
                                        }
                                        activePoints = emptyList()
                                    },
                                    onDragCancel = {
                                        activePoints = emptyList()
                                    }
                                )
                            }
                    ) {
                        val minDim = min(size.width, size.height)
                        val drawBrushStroke: (BrushStroke) -> Unit = { stroke ->
                            val strokeColor = if (stroke.mode == BrushMode.ERASE) {
                                Color(0xAAFF4444)
                            } else {
                                Color(0xAA2E9B4B)
                            }
                            val strokePx = (stroke.radiusFraction * minDim * 2f).coerceAtLeast(6f)
                            if (stroke.points.size == 1) {
                                val (nx, ny) = stroke.points.first()
                                drawCircle(
                                    color = strokeColor,
                                    radius = strokePx / 2f,
                                    center = Offset(nx * size.width, ny * size.height)
                                )
                            } else if (stroke.points.size > 1) {
                                val path = Path()
                                path.moveTo(stroke.points[0].first * size.width, stroke.points[0].second * size.height)
                                for (i in 1 until stroke.points.size) {
                                    path.lineTo(stroke.points[i].first * size.width, stroke.points[i].second * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = strokeColor,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        strokes.forEach(drawBrushStroke)
                        if (activePoints.isNotEmpty()) {
                            drawBrushStroke(
                                BrushStroke(activePoints, radiusFraction, mode)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = mode == BrushMode.ERASE,
                            onClick = { mode = BrushMode.ERASE },
                            label = { Text("Erase (Red)") },
                            leadingIcon = {
                                Icon(Icons.Outlined.AutoFixOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                        FilterChip(
                            selected = mode == BrushMode.RESTORE,
                            onClick = { mode = BrushMode.RESTORE },
                            label = { Text("Restore (Green)") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Brush Size", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = radiusFraction,
                            onValueChange = { radiusFraction = it },
                            valueRange = 0.02f..0.14f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { strokes.clear() },
                            enabled = strokes.isNotEmpty() && !isSaving,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reset")
                        }
                        Button(
                            onClick = { onSave(strokes.toList()) },
                            enabled = strokes.isNotEmpty() && !isSaving,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Apply Cutout")
                        }
                    }
                }
            }
        }
    }
}
