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
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.ui.theme.statusBadgeColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GarmentEditSheet(
    garment: GarmentEntity,
    onDismiss: () -> Unit,
    onSave: (GarmentEntity) -> Unit,
    onLogWear: (GarmentEntity) -> Unit,
    onDelete: (GarmentEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(garment.id) { mutableStateOf(garment.name) }
    var category by remember(garment.id) { mutableStateOf(GarmentCategory.fromStringOrDefault(garment.category)) }
    var subcategory by remember(garment.id) { mutableStateOf(garment.subcategory) }
    var primaryColor by remember(garment.id) { mutableStateOf(garment.primaryColor) }
    var secondaryColor by remember(garment.id) { mutableStateOf(garment.secondaryColor.orEmpty()) }
    var material by remember(garment.id) { mutableStateOf(garment.material) }
    var formality by remember(garment.id) { mutableStateOf(GarmentFormality.fromStringOrDefault(garment.formality)) }
    var fit by remember(garment.id) { mutableStateOf(GarmentFit.fromStringOrDefault(garment.fit)) }
    var seasons by remember(garment.id) {
        mutableStateOf(
            garment.seasons.mapNotNull { GarmentSeason.fromStringOrNull(it) }.toSet()
                .ifEmpty { setOf(GarmentSeason.SPRING, GarmentSeason.AUTUMN) }
        )
    }
    var status by remember(garment.id) { mutableStateOf(GarmentStatus.fromStringOrDefault(garment.status)) }
    var maxWearsText by remember(garment.id) { mutableStateOf(garment.maxWearsBeforeWash.toString()) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var formalityExpanded by remember { mutableStateOf(false) }
    var fitExpanded by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    AsyncImage(
                        model = File(garment.imagePath),
                        contentDescription = garment.name,
                        modifier = Modifier
                            .size(96.dp)
                            .padding(6.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val (badgeBg, badgeFg) = statusBadgeColors(status)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(badgeBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = status.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg
                        )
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
                    Icon(
                        imageVector = Icons.Outlined.Checkroom,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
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
                    Icon(
                        imageVector = Icons.Outlined.LocalLaundryService,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isInLaundry) "Mark Clean" else "To Laundry")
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
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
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
                                maxWearsBeforeWash = updatedMaxWears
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
