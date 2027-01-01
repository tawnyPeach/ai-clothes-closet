package com.aicloset.app.ui.stylist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.displayImagePath
import com.aicloset.app.domain.model.CanvasItemPlacement
import com.aicloset.app.ui.theme.LocalDarkTheme
import com.aicloset.app.ui.theme.StudioCardDark
import com.aicloset.app.ui.theme.StudioCardLight
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookbookCanvasDialog(
    initialTitle: String,
    initialPlacements: List<CanvasItemPlacement>,
    availableGarments: List<GarmentEntity>,
    onDismiss: () -> Unit,
    onShare: (title: String, placements: List<CanvasItemPlacement>) -> Unit,
    onSave: (title: String, placements: List<CanvasItemPlacement>) -> Unit
) {
    val garmentsById = remember(availableGarments) { availableGarments.associateBy { it.id } }
    var lookTitle by remember { mutableStateOf(initialTitle) }
    val placements = remember {
        mutableStateListOf<CanvasItemPlacement>().apply {
            addAll(initialPlacements)
        }
    }
    var selectedIndex by remember { mutableIntStateOf(if (placements.isNotEmpty()) 0 else -1) }
    var showAddStrip by remember { mutableStateOf(placements.isEmpty()) }
    val density = LocalDensity.current
    val darkTheme = LocalDarkTheme.current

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
                    title = { Text("Flat-Lay Lookbook") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { onShare(lookTitle, placements.toList()) },
                            enabled = placements.isNotEmpty()
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share outfit image")
                        }
                        IconButton(onClick = { showAddStrip = !showAddStrip }) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add garment")
                        }
                    }
                )

                OutlinedTextField(
                    value = lookTitle,
                    onValueChange = { lookTitle = it },
                    label = { Text("Look Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )

                Spacer(Modifier.height(8.dp))

                // Interactive drag/zoom/rotate studio board
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (darkTheme) StudioCardDark else StudioCardLight)
                ) {
                    val boardW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val boardH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val baseSizeDp = 128.dp
                    val baseSizePx = with(density) { baseSizeDp.toPx() }

                    if (placements.isEmpty()) {
                        Text(
                            text = "Tap pieces below to place them on your flat-lay board.\nDrag, pinch, or use sliders to arrange.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }

                    placements.forEachIndexed { idx, placement ->
                        val garment = garmentsById[placement.garmentId] ?: return@forEachIndexed
                        val isSelected = idx == selectedIndex
                        val imgPath = garment.displayImagePath()

                        Box(
                            modifier = Modifier
                                .zIndex(if (isSelected) 100f else placement.zIndex.toFloat())
                                .offset {
                                    IntOffset(
                                        x = (placement.xFraction * boardW - baseSizePx / 2f).roundToInt(),
                                        y = (placement.yFraction * boardH - baseSizePx / 2f).roundToInt()
                                    )
                                }
                                .size(baseSizeDp)
                                .graphicsLayer(
                                    scaleX = placement.scale,
                                    scaleY = placement.scale,
                                    rotationZ = placement.rotationDeg
                                )
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                    } else Modifier
                                )
                                .pointerInput(garment.id, idx) {
                                    detectTransformGestures { _, pan, zoom, rotation ->
                                        val cur = placements.getOrNull(idx) ?: return@detectTransformGestures
                                        selectedIndex = idx
                                        placements[idx] = cur.copy(
                                            xFraction = (cur.xFraction + pan.x / boardW).coerceIn(0.08f, 0.92f),
                                            yFraction = (cur.yFraction + pan.y / boardH).coerceIn(0.08f, 0.92f),
                                            scale = (cur.scale * zoom).coerceIn(0.45f, 2.5f),
                                            rotationDeg = cur.rotationDeg + rotation
                                        )
                                    }
                                }
                                .clickable { selectedIndex = idx },
                            contentAlignment = Alignment.Center
                        ) {
                            if (imgPath.isNotBlank() && File(imgPath).exists()) {
                                AsyncImage(
                                    model = File(imgPath),
                                    contentDescription = garment.name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Checkroom,
                                    contentDescription = garment.name,
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                    }
                }

                // Selected item controls
                val selectedPlacement = placements.getOrNull(selectedIndex)
                if (selectedPlacement != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = garmentsById[selectedPlacement.garmentId]?.name ?: "Selected item",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    placements.removeAt(selectedIndex)
                                    selectedIndex = placements.lastIndex
                                }
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove from canvas",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Size", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp))
                            Slider(
                                value = selectedPlacement.scale,
                                onValueChange = { placements[selectedIndex] = selectedPlacement.copy(scale = it) },
                                valueRange = 0.5f..2.2f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Rotate", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(56.dp))
                            Slider(
                                value = selectedPlacement.rotationDeg,
                                onValueChange = { placements[selectedIndex] = selectedPlacement.copy(rotationDeg = it) },
                                valueRange = -45f..45f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (showAddStrip) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableGarments.forEach { garment ->
                            val path = garment.displayImagePath()
                            Column(
                                modifier = Modifier
                                    .width(68.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable {
                                        val count = placements.size
                                        placements.add(
                                            CanvasItemPlacement(
                                                garmentId = garment.id,
                                                xFraction = (0.35f + (count % 3) * 0.15f).coerceIn(0.2f, 0.8f),
                                                yFraction = (0.28f + (count / 3) * 0.22f).coerceIn(0.2f, 0.8f),
                                                scale = 1f,
                                                rotationDeg = 0f,
                                                zIndex = count
                                            )
                                        )
                                        selectedIndex = placements.lastIndex
                                    }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier.size(52.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (path.isNotBlank() && File(path).exists()) {
                                        AsyncImage(
                                            model = File(path),
                                            contentDescription = garment.name,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Icon(Icons.Outlined.Checkroom, contentDescription = null)
                                    }
                                }
                                Text(
                                    text = garment.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { onSave(lookTitle, placements.toList()) },
                    enabled = placements.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Save Look to Lookbook")
                }
            }
        }
    }
}
