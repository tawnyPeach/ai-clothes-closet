package com.aicloset.app.ui.closet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class FashionColorSwatch(
    val name: String,
    val argbHex: Long
)

object FashionColorPalette {
    val swatches: List<FashionColorSwatch> = listOf(
        FashionColorSwatch("Black", 0xFF1A1A1C),
        FashionColorSwatch("Charcoal", 0xFF3E4044),
        FashionColorSwatch("Grey", 0xFF8A8D91),
        FashionColorSwatch("Warm Grey", 0xFF96908A),
        FashionColorSwatch("Taupe", 0xFF8E8377),
        FashionColorSwatch("Greige", 0xFFA8A095),
        FashionColorSwatch("Stone", 0xFFBFB8AE),
        FashionColorSwatch("White", 0xFFFAF9F7),
        FashionColorSwatch("Off-White", 0xFFF2EFE9),
        FashionColorSwatch("Cream", 0xFFEDE4D3),
        FashionColorSwatch("Beige", 0xFFD9C7B0),
        FashionColorSwatch("Camel", 0xFFB88B5D),
        FashionColorSwatch("Brown", 0xFF6B4C35),
        FashionColorSwatch("Espresso", 0xFF3C281E),
        FashionColorSwatch("Navy", 0xFF1E2A44),
        FashionColorSwatch("Denim", 0xFF3B5A7E),
        FashionColorSwatch("Blue", 0xFF2F69B3),
        FashionColorSwatch("Light Blue", 0xFF9BBBE0),
        FashionColorSwatch("Olive", 0xFF5D6644),
        FashionColorSwatch("Sage", 0xFF8F9E8B),
        FashionColorSwatch("Forest Green", 0xFF2D4739),
        FashionColorSwatch("Khaki", 0xFFA39873),
        FashionColorSwatch("Burgundy", 0xFF6D2332),
        FashionColorSwatch("Terracotta", 0xFFB55D43)
    )
}

fun replaceColorInGarmentName(
    currentName: String,
    oldColor: String,
    newColor: String
): String {
    val trimmedName = currentName.trim()
    val trimmedOld = oldColor.trim()
    val trimmedNew = newColor.trim()
    if (trimmedName.isEmpty() || trimmedNew.isEmpty()) return currentName
    if (trimmedOld.isEmpty()) return currentName

    val pattern = Regex("\\b${Regex.escape(trimmedOld)}\\b", RegexOption.IGNORE_CASE)
    return if (pattern.containsMatchIn(trimmedName)) {
        pattern.replaceFirst(trimmedName, trimmedNew)
    } else {
        currentName
    }
}

@Composable
fun FashionColorSwatchRow(
    selectedColor: String,
    onSelectColor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FashionColorPalette.swatches.forEach { swatch ->
            val selected = selectedColor.trim().equals(swatch.name, ignoreCase = true)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .widthIn(min = 42.dp)
                    .clickable { onSelectColor(swatch.name) }
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.argbHex))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                    )
                }
                Text(
                    text = swatch.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = if (selected) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
