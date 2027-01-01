package com.aicloset.app.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.aicloset.app.ClosetApplication
import com.aicloset.app.data.ai.MissingApiKeyException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class BatchImportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val manifestPath = inputData.getString(KEY_MANIFEST_PATH) ?: return Result.failure(
            workDataOf(KEY_LAST_ERROR to "Missing staged import manifest.")
        )
        val manifestFile = File(manifestPath)
        if (!manifestFile.exists()) {
            return Result.failure(workDataOf(KEY_LAST_ERROR to "Import queue file not found."))
        }

        val stagedPaths = runCatching {
            Json.decodeFromString<List<String>>(manifestFile.readText())
        }.getOrElse {
            runCatching { manifestFile.delete() }
            return Result.failure(workDataOf(KEY_LAST_ERROR to "Invalid import queue manifest."))
        }
        val stagedFiles = stagedPaths.map { File(it) }.filter { it.exists() }
        if (stagedFiles.isEmpty()) {
            runCatching { manifestFile.delete() }
            return Result.failure(workDataOf(KEY_LAST_ERROR to "No staged images available to import."))
        }

        val container = (applicationContext as ClosetApplication).container
        ensureNotificationChannel(applicationContext)

        try {
            val uris = stagedFiles.map { Uri.fromFile(it) }
            val result = container.importGarmentsUseCase(uris) { progress ->
                if (progress.isRunning) {
                    val data = workDataOf(
                        KEY_CURRENT_INDEX to progress.currentIndex,
                        KEY_TOTAL_COUNT to progress.totalCount,
                        KEY_STAGE_MESSAGE to progress.stageMessage,
                        KEY_COMPLETED to progress.completedCount,
                        KEY_FAILED to progress.failedCount
                    )
                    setProgressAsync(data)
                    postProgressNotification(
                        context = applicationContext,
                        title = "Importing clothes (${progress.currentIndex}/${progress.totalCount})",
                        text = progress.stageMessage,
                        current = progress.completedCount + progress.failedCount,
                        max = progress.totalCount,
                        ongoing = true
                    )
                }
            }

            val summaryText = when {
                result.importedCount > 0 && result.failedCount == 0 ->
                    "Added ${result.importedCount} garment${if (result.importedCount == 1) "" else "s"} to your closet."
                result.importedCount > 0 && result.failedCount > 0 ->
                    "Added ${result.importedCount}, failed ${result.failedCount}: ${result.lastErrorMessage.orEmpty()}"
                result.failedCount > 0 ->
                    "Import failed: ${result.lastErrorMessage ?: "Unknown error"}"
                else -> "Import finished."
            }
            postProgressNotification(
                context = applicationContext,
                title = "AI Closet import complete",
                text = summaryText,
                current = 0,
                max = 0,
                ongoing = false
            )

            return Result.success(
                workDataOf(
                    KEY_IMPORTED to result.importedCount,
                    KEY_FAILED to result.failedCount,
                    KEY_LAST_ERROR to result.lastErrorMessage.orEmpty()
                )
            )
        } catch (ce: CancellationException) {
            postProgressNotification(
                context = applicationContext,
                title = "AI Closet import cancelled",
                text = "Background import stopped.",
                current = 0,
                max = 0,
                ongoing = false
            )
            throw ce
        } catch (missing: MissingApiKeyException) {
            postProgressNotification(
                context = applicationContext,
                title = "Gemini API key required",
                text = missing.message ?: "Add your key in Settings or use Add Manually (Offline).",
                current = 0,
                max = 0,
                ongoing = false
            )
            return Result.failure(
                workDataOf(
                    KEY_MISSING_API_KEY to true,
                    KEY_LAST_ERROR to (missing.message ?: "Missing Gemini API key.")
                )
            )
        } catch (error: Throwable) {
            val msg = error.message ?: "Background import failed."
            postProgressNotification(
                context = applicationContext,
                title = "AI Closet import failed",
                text = msg,
                current = 0,
                max = 0,
                ongoing = false
            )
            return Result.failure(workDataOf(KEY_LAST_ERROR to msg))
        } finally {
            container.imageProcessor.cleanupStagedImportFiles(stagedFiles)
            runCatching { if (manifestFile.exists()) manifestFile.delete() }
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Closet Imports",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Progress updates while cutting out and auto-tagging garments."
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun postProgressNotification(
        context: Context,
        title: String,
        text: String,
        current: Int,
        max: Int,
        ongoing: Boolean
    ) {
        if (!canPostNotifications(context)) return
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setAutoCancel(!ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (ongoing && max > 0) {
            builder.setProgress(max, current.coerceIn(0, max), false)
        } else {
            builder.setProgress(0, 0, false)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "batch_garment_import"
        private const val CHANNEL_ID = "closet_import_channel"
        private const val NOTIFICATION_ID = 2041

        const val KEY_MANIFEST_PATH = "manifest_path"
        const val KEY_CURRENT_INDEX = "current_index"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_STAGE_MESSAGE = "stage_message"
        const val KEY_COMPLETED = "completed_count"
        const val KEY_FAILED = "failed_count"
        const val KEY_IMPORTED = "imported_count"
        const val KEY_LAST_ERROR = "last_error"
        const val KEY_MISSING_API_KEY = "missing_api_key"

        fun enqueue(context: Context, stagedPaths: List<String>) {
            val queueDir = File(context.filesDir, "import_queue").apply { if (!exists()) mkdirs() }
            val manifestFile = File(queueDir, "manifest_${UUID.randomUUID()}.json")
            manifestFile.writeText(Json.encodeToString(stagedPaths))

            val data: Data = workDataOf(KEY_MANIFEST_PATH to manifestFile.absolutePath)
            val request = OneTimeWorkRequestBuilder<BatchImportWorker>()
                .setInputData(data)
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
