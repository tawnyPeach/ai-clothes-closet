package com.aicloset.app.data.local

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.aicloset.app.domain.model.AppThemeMode
import com.aicloset.app.domain.model.DefaultLocations
import com.aicloset.app.domain.model.SupportedGeminiModels
import com.aicloset.app.domain.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupSettingsPayload(
    val selectedModel: String = SupportedGeminiModels.GEMINI_3_5_FLASH_LITE,
    val cityName: String = DefaultLocations.DEFAULT_CITY,
    val latitude: Double = DefaultLocations.DEFAULT_LATITUDE,
    val longitude: Double = DefaultLocations.DEFAULT_LONGITUDE,
    val styleNotes: String = "",
    val currencySymbol: String = "MAD",
    val themeMode: String = AppThemeMode.SYSTEM.name,
    val studioPolishEnabled: Boolean = true,
    val morningWidgetAutoRefresh: Boolean = true,
    val morningNotificationEnabled: Boolean = false,
    val morningRefreshHour: Int = 7
)

@Serializable
data class BackupGarmentPayload(
    val id: Long,
    val imageFileName: String,
    val originalImageFileName: String,
    val name: String,
    val category: String,
    val subcategory: String,
    val primaryColor: String,
    val secondaryColor: String? = null,
    val material: String,
    val formality: String,
    val seasons: List<String>,
    val fit: String,
    val status: String,
    val wearCount: Int,
    val maxWearsBeforeWash: Int,
    val lastWornAt: Long? = null,
    val createdAt: Long,
    val useOriginalImage: Boolean = false,
    val closetSection: String = "ACTIVE",
    val capsuleTag: String? = null,
    val brand: String? = null,
    val price: Double? = null,
    val totalWearCount: Int = 0
)

@Serializable
data class BackupSavedOutfitPayload(
    val id: Long,
    val name: String,
    val itemIds: List<Long>,
    val reasoning: String = "",
    val occasion: String = "",
    val isFavorite: Boolean = true,
    val canvasLayoutJson: String? = null,
    val createdAt: Long
)

@Serializable
data class BackupWearLogPayload(
    val id: Long,
    val dateEpochDay: Long,
    val outfitName: String,
    val itemIds: List<Long>,
    val weatherSummary: String? = null,
    val loggedAt: Long,
    val isPlanned: Boolean = false
)

@Serializable
data class BackupFeedbackPayload(
    val id: Long,
    val outfitName: String,
    val itemIds: List<Long>,
    val isPositive: Boolean,
    val reason: String? = null,
    val createdAt: Long
)

@Serializable
data class ClosetBackupManifest(
    val version: Int = 3,
    val exportedAtMillis: Long,
    val settings: BackupSettingsPayload,
    val garments: List<BackupGarmentPayload>,
    val savedOutfits: List<BackupSavedOutfitPayload> = emptyList(),
    val wearLogs: List<BackupWearLogPayload> = emptyList(),
    val styleFeedback: List<BackupFeedbackPayload> = emptyList()
)

data class BackupSummary(
    val garmentCount: Int,
    val savedOutfitCount: Int,
    val wearLogCount: Int,
    val imageFileCount: Int
)

class ClosetBackupManager(
    private val context: Context,
    private val database: ClosetDatabase,
    private val settingsDataStore: SettingsDataStore
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val garmentsDir: File
        get() = File(context.filesDir, "garments").apply { if (!exists()) mkdirs() }

    suspend fun exportToUri(destinationUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val garmentDao = database.garmentDao()
        val historyDao = database.outfitHistoryDao()

        val garments = garmentDao.getAllSnapshot()
        val savedOutfits = historyDao.getAllSavedOutfitsSnapshot()
        val wearLogs = historyDao.getAllWearLogsSnapshot()
        val feedback = historyDao.getAllFeedbackSnapshot()
        val currentSettings = settingsDataStore.getCurrentSettings()

        val filesToPack = LinkedHashMap<String, File>()
        val garmentPayloads = garments.map { item ->
            val cutoutFile = File(item.imagePath)
            val originalFile = File(item.originalImagePath)
            val cutoutName = cutoutFile.name.ifBlank { "cutout_${item.id}.png" }
            val originalName = originalFile.name.ifBlank { "orig_${item.id}.png" }
            if (cutoutFile.exists()) filesToPack[cutoutName] = cutoutFile
            if (originalFile.exists()) filesToPack[originalName] = originalFile

            BackupGarmentPayload(
                id = item.id,
                imageFileName = cutoutName,
                originalImageFileName = originalName,
                name = item.name,
                category = item.category,
                subcategory = item.subcategory,
                primaryColor = item.primaryColor,
                secondaryColor = item.secondaryColor,
                material = item.material,
                formality = item.formality,
                seasons = item.seasons,
                fit = item.fit,
                status = item.status,
                wearCount = item.wearCount,
                maxWearsBeforeWash = item.maxWearsBeforeWash,
                lastWornAt = item.lastWornAt,
                createdAt = item.createdAt,
                useOriginalImage = item.useOriginalImage,
                closetSection = item.closetSection,
                capsuleTag = item.capsuleTag,
                brand = item.brand,
                price = item.price,
                totalWearCount = item.effectiveTotalWearCount()
            )
        }

        // Deliberately omit geminiApiKey from exported backups for security.
        val manifest = ClosetBackupManifest(
            version = 3,
            exportedAtMillis = System.currentTimeMillis(),
            settings = BackupSettingsPayload(
                selectedModel = currentSettings.selectedModel,
                cityName = currentSettings.cityName,
                latitude = currentSettings.latitude,
                longitude = currentSettings.longitude,
                styleNotes = currentSettings.styleNotes,
                currencySymbol = currentSettings.currencySymbol,
                themeMode = currentSettings.themeMode.name,
                studioPolishEnabled = currentSettings.studioPolishEnabled,
                morningWidgetAutoRefresh = currentSettings.morningWidgetAutoRefresh,
                morningNotificationEnabled = currentSettings.morningNotificationEnabled,
                morningRefreshHour = currentSettings.morningRefreshHour
            ),
            garments = garmentPayloads,
            savedOutfits = savedOutfits.map {
                BackupSavedOutfitPayload(
                    id = it.id,
                    name = it.name,
                    itemIds = it.itemIds,
                    reasoning = it.reasoning,
                    occasion = it.occasion,
                    isFavorite = it.isFavorite,
                    canvasLayoutJson = it.canvasLayoutJson,
                    createdAt = it.createdAt
                )
            },
            wearLogs = wearLogs.map {
                BackupWearLogPayload(
                    id = it.id,
                    dateEpochDay = it.dateEpochDay,
                    outfitName = it.outfitName,
                    itemIds = it.itemIds,
                    weatherSummary = it.weatherSummary,
                    loggedAt = it.loggedAt,
                    isPlanned = it.isPlanned
                )
            },
            styleFeedback = feedback.map {
                BackupFeedbackPayload(
                    id = it.id,
                    outfitName = it.outfitName,
                    itemIds = it.itemIds,
                    isPositive = it.isPositive,
                    reason = it.reason,
                    createdAt = it.createdAt
                )
            }
        )

        val rawOut = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Unable to open backup destination.")

        ZipOutputStream(BufferedOutputStream(rawOut)).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(json.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            val buffer = ByteArray(8192)
            for ((name, file) in filesToPack) {
                zip.putNextEntry(ZipEntry("garments/$name"))
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        zip.write(buffer, 0, read)
                    }
                }
                zip.closeEntry()
            }
        }

        BackupSummary(
            garmentCount = garmentPayloads.size,
            savedOutfitCount = savedOutfits.size,
            wearLogCount = wearLogs.size,
            imageFileCount = filesToPack.size
        )
    }

    suspend fun restoreFromUri(sourceUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val rawIn = context.contentResolver.openInputStream(sourceUri)
            ?: throw IOException("Unable to open backup file.")

        val stagingDir = File(context.cacheDir, "restore_staging_${UUID.randomUUID()}").apply {
            mkdirs()
        }
        val stagedImagesDir = File(stagingDir, "garments").apply { mkdirs() }
        val canonicalStagePath = stagedImagesDir.canonicalPath
        val targetDir = garmentsDir

        try {
            var manifestJson: String? = null
            val stagedFiles = mutableListOf<File>()

            ZipInputStream(BufferedInputStream(rawIn)).use { zip ->
                val buffer = ByteArray(8192)
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val entryName = entry.name
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }

                    when {
                        entryName == MANIFEST_ENTRY -> {
                            val baos = ByteArrayOutputStream()
                            while (true) {
                                val read = zip.read(buffer)
                                if (read <= 0) break
                                baos.write(buffer, 0, read)
                            }
                            manifestJson = baos.toString(Charsets.UTF_8.name())
                        }
                        entryName.startsWith("garments/") -> {
                            val safeName = File(entryName).name
                            if (safeName.isNotBlank() && !safeName.contains("..")) {
                                val outFile = File(stagedImagesDir, safeName)
                                if (outFile.canonicalPath.startsWith(canonicalStagePath + File.separator)) {
                                    FileOutputStream(outFile).use { fos ->
                                        while (true) {
                                            val read = zip.read(buffer)
                                            if (read <= 0) break
                                            fos.write(buffer, 0, read)
                                        }
                                    }
                                    stagedFiles.add(outFile)
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }

            // Validate manifest strictly BEFORE modifying live filesDir/garments/ or Room DB.
            val rawManifest = manifestJson
                ?: throw IOException("Backup archive is missing $MANIFEST_ENTRY.")
            val manifest = runCatching {
                json.decodeFromString<ClosetBackupManifest>(rawManifest)
            }.getOrElse { error ->
                throw IOException("Invalid backup manifest: ${error.message}", error)
            }

            // Copy validated staged images into live garments directory
            var restoredImages = 0
            for (staged in stagedFiles) {
                val dest = File(targetDir, staged.name)
                staged.copyTo(dest, overwrite = true)
                restoredImages++
            }

            val referencedFileNames = mutableSetOf<String>()
            val garmentEntities = manifest.garments.map { g ->
                val safeCutout = File(g.imageFileName).name
                val safeOrig = File(g.originalImageFileName).name
                val cutoutFile = File(targetDir, safeCutout)
                val cutoutPath = if (safeCutout.isNotBlank() && cutoutFile.exists()) {
                    referencedFileNames.add(safeCutout)
                    cutoutFile.absolutePath
                } else ""
                val origFile = File(targetDir, safeOrig)
                val origPath = if (safeOrig.isNotBlank() && origFile.exists()) {
                    referencedFileNames.add(safeOrig)
                    origFile.absolutePath
                } else cutoutPath

                val safeTotalWears = maxOf(g.totalWearCount, g.wearCount)

                GarmentEntity(
                    id = g.id,
                    imagePath = cutoutPath,
                    originalImagePath = origPath,
                    name = g.name,
                    category = g.category,
                    subcategory = g.subcategory,
                    primaryColor = g.primaryColor,
                    secondaryColor = g.secondaryColor,
                    material = g.material,
                    formality = g.formality,
                    seasons = g.seasons,
                    fit = g.fit,
                    status = g.status,
                    wearCount = g.wearCount,
                    maxWearsBeforeWash = g.maxWearsBeforeWash,
                    lastWornAt = g.lastWornAt,
                    createdAt = g.createdAt,
                    useOriginalImage = g.useOriginalImage,
                    closetSection = g.closetSection,
                    capsuleTag = g.capsuleTag,
                    brand = g.brand,
                    price = g.price,
                    totalWearCount = safeTotalWears
                )
            }

            val savedOutfits = manifest.savedOutfits.map { o ->
                SavedOutfitEntity(
                    id = o.id,
                    name = o.name,
                    itemIds = o.itemIds,
                    reasoning = o.reasoning,
                    occasion = o.occasion,
                    isFavorite = o.isFavorite,
                    canvasLayoutJson = o.canvasLayoutJson,
                    createdAt = o.createdAt
                )
            }

            val wearLogs = manifest.wearLogs.map { l ->
                WearLogEntity(
                    id = l.id,
                    dateEpochDay = l.dateEpochDay,
                    outfitName = l.outfitName,
                    itemIds = l.itemIds,
                    weatherSummary = l.weatherSummary,
                    loggedAt = l.loggedAt,
                    isPlanned = l.isPlanned
                )
            }

            val feedback = manifest.styleFeedback.map { f ->
                StyleFeedbackEntity(
                    id = f.id,
                    outfitName = f.outfitName,
                    itemIds = f.itemIds,
                    isPositive = f.isPositive,
                    reason = f.reason,
                    createdAt = f.createdAt
                )
            }

            val garmentDao = database.garmentDao()
            val historyDao = database.outfitHistoryDao()

            database.withTransaction {
                garmentDao.deleteAll()
                historyDao.deleteAllSavedOutfits()
                historyDao.deleteAllWearLogs()
                historyDao.deleteAllFeedback()

                garmentDao.insertAll(garmentEntities)
                historyDao.insertSavedOutfits(savedOutfits)
                historyDao.insertWearLogs(wearLogs)
                historyDao.insertFeedbackList(feedback)
            }

            // Clean up stale orphaned files from before the restore.
            targetDir.listFiles()?.forEach { existing ->
                if (existing.isFile && existing.name !in referencedFileNames) {
                    runCatching { existing.delete() }
                }
            }

            // Preserve the user's current Gemini API key while restoring preferences.
            val existingKey = settingsDataStore.getCurrentSettings().geminiApiKey
            settingsDataStore.saveSettings(
                UserSettings(
                    geminiApiKey = existingKey,
                    selectedModel = manifest.settings.selectedModel,
                    cityName = manifest.settings.cityName,
                    latitude = manifest.settings.latitude,
                    longitude = manifest.settings.longitude,
                    styleNotes = manifest.settings.styleNotes,
                    currencySymbol = manifest.settings.currencySymbol,
                    themeMode = AppThemeMode.fromStringOrDefault(manifest.settings.themeMode),
                    studioPolishEnabled = manifest.settings.studioPolishEnabled,
                    morningWidgetAutoRefresh = manifest.settings.morningWidgetAutoRefresh,
                    morningNotificationEnabled = manifest.settings.morningNotificationEnabled,
                    morningRefreshHour = manifest.settings.morningRefreshHour.coerceIn(5, 11)
                )
            )

            BackupSummary(
                garmentCount = garmentEntities.size,
                savedOutfitCount = savedOutfits.size,
                wearLogCount = wearLogs.size,
                imageFileCount = restoredImages
            )
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    companion object {
        private const val MANIFEST_ENTRY = "backup.json"
    }
}
