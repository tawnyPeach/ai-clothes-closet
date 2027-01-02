package com.aicloset.app.ui.closet

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aicloset.app.data.local.GarmentEntity
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.local.effectiveTotalWearCount
import com.aicloset.app.domain.model.ClosetSection
import com.aicloset.app.domain.model.GarmentCategory
import com.aicloset.app.domain.model.GarmentFit
import com.aicloset.app.domain.model.GarmentFormality
import com.aicloset.app.domain.model.GarmentSeason
import com.aicloset.app.domain.model.GarmentStatus
import com.aicloset.app.ui.theme.EditorialIconCircleButton
import com.aicloset.app.ui.theme.EditorialStatusPill
import com.aicloset.app.ui.theme.statusBadgeColors
import com.aicloset.app.ui.theme.statusDotColor
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GarmentEditSheet(
    garment: GarmentEntity,
    currencySymbol: String,
    isRetagging: Boolean,
    isReplacingPhoto: Boolean,
    onPrepareCameraUri: () -> Uri,
    onDismiss: () -> Unit,
    onSave: (GarmentEntity) -> Unit,
    onLogWear: (GarmentEntity) -> Unit,
    onDelete: (GarmentEntity) -> Unit,
    onRetagWithAi: (GarmentEntity) -> Unit,
    onReplacePhoto: (GarmentEntity, Uri) -> Unit,
    onCopyStudioPrompt: (String) -> Unit,
    onOpenBrush: (GarmentEntity) -> Unit,
    onStyleAroundThis: (GarmentEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboardManager = LocalClipboardManager.current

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

    var showFullEditor by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var formalityExpanded by remember { mutableStateOf(false) }
    var fitExpanded by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val pickReplaceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onReplacePhoto(garment, uri)
    }

    val takeReplaceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) onReplacePhoto(garment, uri)
    }

    val hasCutoutFile = garment.imagePath.isNotBlank() && File(garment.imagePath).exists()
    val hasOriginalFile = garment.originalImagePath.isNotBlank() && File(garment.originalImagePath).exists()
    val previewPath = if (useOriginalImage && hasOriginalFile) garment.originalImagePath else garment.imagePath
    val totalWears = garment.effectiveTotalWearCount()
    val parsedPrice = priceText.replace(",", ".").toDoubleOrNull()
    val (badgeBg, badgeFg) = statusBadgeColors(status)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top dismiss row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = section.displayName.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                EditorialIconCircleButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Close",
                    size = 34.dp,
                    onClick = onDismiss
                )
            }

            // Hero Studio Stage with floating Brush button + Cutout | Original pill switcher
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(256.dp)
            ) {
                StudioGarmentStage(
                    imagePath = previewPath,
                    contentDescription = name,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = 16.dp,
                    modifier = Modifier.fillMaxWidth().height(256.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Checkroom,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                }

                if (hasCutoutFile) {
                    EditorialIconCircleButton(
                        icon = Icons.Outlined.Brush,
                        contentDescription = "Touch-up cutout brush",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                        tint = MaterialTheme.colorScheme.onBackground,
                        size = 40.dp,
                        onClick = { onOpenBrush(garment) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    )
                }

                if (hasCutoutFile || hasOriginalFile) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SegmentPillItem(
                                label = "Cutout",
                                selected = !useOriginalImage,
                                enabled = true,
                                onClick = { useOriginalImage = false }
                            )
                            SegmentPillItem(
                                label = "Original",
                                selected = useOriginalImage,
                                enabled = hasOriginalFile,
                                onClick = { useOriginalImage = true }
                            )
                        }
                    }
                }
            }

            // Editorial title + wears/CPW + tappable status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    val metaLine = buildString {
                        append("$totalWears lifetime wear${if (totalWears == 1) "" else "s"}")
                        if (parsedPrice != null && parsedPrice > 0 && totalWears > 0) {
                            val cpw = parsedPrice / totalWears.toDouble()
                            append(" · ${String.format(Locale.US, "%.0f", cpw)} $currencySymbol / wear")
                        }
                    }
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Since wash: ${garment.wearCount}/${garment.maxWearsBeforeWash}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                EditorialStatusPill(
                    text = status.displayName,
                    dotColor = statusDotColor(status),
                    containerColor = badgeBg,
                    contentColor = badgeFg,
                    onClick = {
                        status = if (status == GarmentStatus.IN_LAUNDRY) {
                            GarmentStatus.CLEAN
                        } else {
                            GarmentStatus.IN_LAUNDRY
                        }
                    }
                )
            }

            if (section == ClosetSection.WISHLIST && (hasCutoutFile || hasOriginalFile)) {
                Button(
                    onClick = { section = ClosetSection.ACTIVE },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Outlined.Checkroom, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Bought It — Move to Active Closet")
                }
            }

            // 2 Primary Full-Pill Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onLogWear(garment)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.Checkroom, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log Wear", maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        onStyleAroundThis(garment)
                        onDismiss()
                    },
                    enabled = section == ClosetSection.ACTIVE,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Style Around", maxLines = 1)
                }
            }

            // 1-Tap Color Swatch Row
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Color",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (secondaryColor.isNotBlank()) "$primaryColor · $secondaryColor" else primaryColor,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FashionColorSwatchRow(
                    selectedColor = primaryColor,
                    onSelectColor = { picked ->
                        name = replaceColorInGarmentName(name, primaryColor, picked)
                        primaryColor = picked
                    }
                )
            }

            // Hairline Key-Value Spec Rows
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SpecRow("Category", "${category.displayName} · $subcategory")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SpecRow("Material", material.ifBlank { "—" })
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SpecRow("Season", seasons.joinToString(", ") { it.displayName })
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SpecRow("Fit & Formality", "${fit.displayName} · ${formality.displayName}")
                if (brand.isNotBlank() || (parsedPrice != null && parsedPrice > 0)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val bp = listOfNotNull(
                        brand.takeIf { it.isNotBlank() },
                        parsedPrice?.takeIf { it > 0 }?.let { "${String.format(Locale.US, "%.0f", it)} $currencySymbol" }
                    ).joinToString(" · ")
                    SpecRow("Brand & Price", bp)
                }
                if (capsuleTag.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SpecRow("Capsule Tag", capsuleTag)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Secondary tool pills: Re-Tag AI, Replace Photo, Studio Prompt
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onRetagWithAi(garment) },
                    enabled = !isRetagging && (hasCutoutFile || hasOriginalFile),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (isRetagging) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Tagging…", style = MaterialTheme.typography.labelMedium)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-Tag AI", style = MaterialTheme.typography.labelMedium)
                    }
                }
                OutlinedButton(
                    onClick = { showPhotoSourceDialog = true },
                    enabled = !isReplacingPhoto,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (isReplacingPhoto) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Updating…", style = MaterialTheme.typography.labelMedium)
                    } else {
                        Icon(Icons.Outlined.AddAPhoto, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasCutoutFile || hasOriginalFile) "Replace Photo" else "Attach Photo", style = MaterialTheme.typography.labelMedium)
                    }
                }
                OutlinedButton(
                    onClick = {
                        val prompt = GarmentImageProcessor.buildStudioPromptForGarment(
                            garment.copy(
                                name = name,
                                subcategory = subcategory,
                                primaryColor = primaryColor,
                                secondaryColor = secondaryColor.ifBlank { null },
                                material = material,
                                fit = fit.name
                            )
                        )
                        clipboardManager.setText(AnnotatedString(prompt))
                        onCopyStudioPrompt("Copied studio photo prompt! Paste it in Gemini or Antigravity.")
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Studio Prompt", style = MaterialTheme.typography.labelMedium)
                }
            }

            // Expandable Full Tag Editor so zero fields are lost
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showFullEditor = !showFullEditor }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showFullEditor) "Hide Full Tag Editor" else "Edit All Details",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Icon(
                        imageVector = if (showFullEditor) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = showFullEditor) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Closet Section", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClosetSection.entries.forEach { sec ->
                            FilterChip(
                                selected = section == sec,
                                onClick = { section = sec },
                                shape = RoundedCornerShape(999.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                label = { Text(sec.displayName) }
                            )
                        }
                    }

                    Text("Status", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GarmentStatus.entries.forEach { option ->
                            FilterChip(
                                selected = status == option,
                                onClick = { status = option },
                                shape = RoundedCornerShape(999.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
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

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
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
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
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

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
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

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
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

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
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

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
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
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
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
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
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

                    Text("Seasons", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GarmentSeason.entries.forEach { season ->
                            val selected = season in seasons
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    seasons = if (selected && seasons.size > 1) seasons - season else seasons + season
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                label = { Text(season.displayName) }
                            )
                        }
                    }
                }
            }

            // Bottom Delete + Save Actions
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showDeleteDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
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
                    },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text("Save Changes")
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = { Text("Delete garment?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "This removes \"${garment.name}\" and deletes its local cutout and original photo from your device.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(garment)
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = {
                Text(
                    if (hasCutoutFile || hasOriginalFile) "Replace photo" else "Attach photo",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    "Choose a new photo. On-device ML Kit cuts out the background while keeping your photo's exact original colors untouched.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPhotoSourceDialog = false
                        pickReplaceLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) { Text("Gallery") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPhotoSourceDialog = false
                        val uri = onPrepareCameraUri()
                        pendingCameraUri = uri
                        takeReplaceLauncher.launch(uri)
                    }
                ) { Text("Camera") }
            }
        )
    }
}

@Composable
private fun SegmentPillItem(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = fg
        )
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
