package com.aicloset.app.ui.closet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.ui.theme.statusBadgeColors
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GarmentEditSheet(
    garment: GarmentEntity,
    currencySymbol: String,
    isRetagging: Boolean,
    onDismiss: () -> Unit,
    onSave: (GarmentEntity) -> Unit,
    onLogWear: (GarmentEntity) -> Unit,
    onDelete: (GarmentEntity) -> Unit,
    onRetagWithAi: (GarmentEntity) -> Unit,
    onOpenBrush: (GarmentEntity) -> Unit,
    onStyleAroundThis: (GarmentEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(garment.id, garment.name) { mutableStateOf(garment.name) }
    var category by remember(garment.id, garment.category) { mutableStateOf(GarmentCategory.fromStringOrDefault(garment.category)) }
    var subcategory by remember(garment.id, garment.subcategory) { mutableStateOf(garment.subcategory) }
    var primaryColor by remember(garment.id, garment.primaryColor) { mutableStateOf(garment.primaryColor) }
    var secondaryColor by remember(garment.id, garment.secondaryColor) { mutableStateOf(garment.secondaryColor.orEmpty()) }
    var material by remember(garment.id, garment.material) { mutableStateOf(garment.material) }
    var formality by remember(garment.id, garment.formality) { mutableStateOf(GarmentFormality.fromStringOrDefault(garment.formality)) }
    var fit by remember(garment.id, garment.fit) { mutableStateOf(GarmentFit.fromStringOrDefault(garment.fit)) }
    var seasons by remember(garment.id, garment.seasons) {
        mutableStateOf(
            garment.seasons.mapNotNull { GarmentSeason.fromStringOrNull(it) }.toSet()
                .ifEmpty { setOf(GarmentSeason.SPRING, GarmentSeason.AUTUMN) }
        )
    }
    var status by remember(garment.id, garment.status) { mutableStateOf(GarmentStatus.fromStringOrDefault(garment.status)) }
    var section by remember(garment.id, garment.closetSection) {
        mutableStateOf(ClosetSection.fromStringOrDefault(garment.closetSection))
    }
    var useOriginalImage by remember(garment.id, garment.useOriginalImage) { mutableStateOf(garment.useOriginalImage) }
    var capsuleTag by remember(garment.id, garment.capsuleTag) { mutableStateOf(garment.capsuleTag.orEmpty()) }
    var brand by remember(garment.id, garment.brand) { mutableStateOf(garment.brand.orEmpty()) }
    var priceText by remember(garment.id, garment.price) {
        mutableStateOf(garment.price?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
    }
    var maxWearsText by remember(garment.id, garment.maxWearsBeforeWash) { mutableStateOf(garment.maxWearsBeforeWash.toString()) }

    var categoryExpanded by remember { mutableStateOf(false) }
    var formalityExpanded by remember { mutableStateOf(false) }
    var fitExpanded by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val hasCutoutFile = garment.imagePath.isNotBlank() && File(garment.imagePath).exists()
    val hasOriginalFile = garment.originalImagePath.isNotBlank() && File(garment.originalImagePath).exists()
    val previewPath = if (useOriginalImage && hasOriginalFile) garment.originalImagePath else garment.imagePath

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewPath.isNotBlank() && File(previewPath).exists()) {
                        AsyncImage(
                            model = File(previewPath),
                            contentDescription = garment.name,
                            modifier = Modifier
                                .size(96.dp)
                                .padding(6.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Checkroom,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val (badgeBg, badgeFg) = statusBadgeColors(status)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(badgeBg)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = status.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = section.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Text(
                        text = garment.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Wears: ${garment.wearCount} / ${garment.maxWearsBeforeWash} before wash",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val parsedPrice = priceText.replace(",", ".").toDoubleOrNull()
                    if (parsedPrice != null && parsedPrice > 0 && garment.wearCount > 0) {
                        val cpw = parsedPrice / garment.wearCount.toDouble()
                        Text(
                            text = "Cost/wear: ${String.format(Locale.US, "%.2f", cpw)} $currencySymbol",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Cutout vs Original toggle + Touch-up Brush
            if (hasCutoutFile || hasOriginalFile) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !useOriginalImage,
                        onClick = { useOriginalImage = false },
                        label = { Text("Cutout") }
                    )
                    FilterChip(
                        selected = useOriginalImage,
                        onClick = { useOriginalImage = true },
                        enabled = hasOriginalFile,
                        label = { Text("Original") }
                    )
                    if (hasCutoutFile) {
                        OutlinedButton(
                            onClick = { onOpenBrush(garment) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Touch Up")
                        }
                    }
                }
            }

            // Quick actions: Log Wear + Toggle Laundry
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onLogWear(garment)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Checkroom, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log Wear")
                }

                val isInLaundry = status == GarmentStatus.IN_LAUNDRY
                OutlinedButton(
                    onClick = {
                        status = if (isInLaundry) GarmentStatus.CLEAN else GarmentStatus.IN_LAUNDRY
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.LocalLaundryService, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isInLaundry) "Mark Clean" else "To Laundry")
                }
            }

            // AI Actions: Style Around This + Re-Tag with AI
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onStyleAroundThis(garment)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = section == ClosetSection.ACTIVE
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Style Around")
                }

                OutlinedButton(
                    onClick = { onRetagWithAi(garment) },
                    modifier = Modifier.weight(1f),
                    enabled = !isRetagging && hasCutoutFile
                ) {
                    if (isRetagging) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Tagging…")
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-Tag AI")
                    }
                }
            }

            // Closet Section selector (Active / Seasonal Box / Wishlist)
            Text(
                text = "Closet Section",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClosetSection.entries.forEach { sec ->
                    FilterChip(
                        selected = section == sec,
                        onClick = { section = sec },
                        label = { Text(sec.displayName) }
                    )
                }
            }

            // Status selector
            Text(
                text = "Status",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GarmentStatus.entries.forEach { option ->
                    FilterChip(
                        selected = status == option,
                        onClick = { status = option },
                        label = { Text(option.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Item Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = category.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        GarmentCategory.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayName) },
                                onClick = {
                                    category = option
                                    maxWearsText = option.defaultMaxWears.toString()
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = subcategory,
                    onValueChange = { subcategory = it },
                    label = { Text("Subcategory") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = primaryColor,
                    onValueChange = { primaryColor = it },
                    label = { Text("Primary Color") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = secondaryColor,
                    onValueChange = { secondaryColor = it },
                    label = { Text("Secondary Color") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = material,
                    onValueChange = { material = it },
                    label = { Text("Material") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxWearsText,
                    onValueChange = { text -> maxWearsText = text.filter { it.isDigit() } },
                    label = { Text("Max Wears") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.7f)
                )
            }

            // Optional brand, price, capsule tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it },
                    label = { Text("Brand (opt.)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Price ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(0.85f)
                )
            }

            OutlinedTextField(
                value = capsuleTag,
                onValueChange = { capsuleTag = it },
                label = { Text("Capsule / Box Tag (opt.)") },
                placeholder = { Text("e.g. Work, Summer Trip, Winter Box") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = formalityExpanded,
                    onExpandedChange = { formalityExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = formality.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Formality") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = formalityExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = formalityExpanded,
                        onDismissRequest = { formalityExpanded = false }
                    ) {
                        GarmentFormality.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayName) },
                                onClick = {
                                    formality = option
                                    formalityExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = fitExpanded,
                    onExpandedChange = { fitExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = fit.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Fit") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = fitExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = fitExpanded,
                        onDismissRequest = { fitExpanded = false }
                    ) {
                        GarmentFit.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayName) },
                                onClick = {
                                    fit = option
                                    fitExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Text(
                text = "Seasons",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GarmentSeason.entries.forEach { season ->
                    val selected = season in seasons
                    FilterChip(
                        selected = selected,
                        onClick = {
                            seasons = if (selected && seasons.size > 1) {
                                seasons - season
                            } else {
                                seasons + season
                            }
                        },
                        label = { Text(season.displayName) }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = { showDeleteDialog = true },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }

                Spacer(Modifier.weight(1f))

                OutlinedButton(onClick = onDismiss) {
                    Text("Cancel")
                }

                Button(
                    onClick = {
                        val updatedMaxWears = maxWearsText.toIntOrNull()?.coerceAtLeast(1)
                            ?: category.defaultMaxWears
                        val updatedWearCount = if (
                            status == GarmentStatus.CLEAN &&
                            garment.status == GarmentStatus.IN_LAUNDRY.name
                        ) {
                            0
                        } else {
                            garment.wearCount
                        }
                        onSave(
                            garment.copy(
                                name = name.trim().ifBlank { garment.name },
                                category = category.name,
                                subcategory = subcategory.trim().lowercase().ifBlank { garment.subcategory },
                                primaryColor = primaryColor.trim().ifBlank { garment.primaryColor },
                                secondaryColor = secondaryColor.trim().ifBlank { null },
                                material = material.trim().ifBlank { garment.material },
                                formality = formality.name,
                                fit = fit.name,
                                seasons = seasons.map { it.name },
                                status = status.name,
                                wearCount = updatedWearCount,
                                maxWearsBeforeWash = updatedMaxWears,
                                useOriginalImage = useOriginalImage,
                                closetSection = section.name,
                                capsuleTag = capsuleTag.trim().ifBlank { null },
                                brand = brand.trim().ifBlank { null },
                                price = priceText.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it >= 0.0 }
                            )
                        )
                        onDismiss()
                    }
                ) {
                    Text("Save")
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete garment?") },
            text = {
                Text("This removes \"${garment.name}\" and deletes its local cutout and original photo from your device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(garment)
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
