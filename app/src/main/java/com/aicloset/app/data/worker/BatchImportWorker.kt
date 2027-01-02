package com.aicloset.app.data.worker

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.aicloset.app.ClosetApplication
import com.aicloset.app.MainActivity
import com.aicloset.app.data.ai.MissingApiKeyException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class BatchImportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo(
            title = "MyWardrobe background import",
            text = "Preparing garment photos…",
            current = 0,
            max = 0
        )

    override suspend fun doWork(): Result {
        val manifestPath = inputData.getString(KEY_MANIFEST_PATH) ?: return Result.failure(
            workDataOf(KEY_LAST_ERROR to "Missing staged import manifest.")
        )
        val manifestFile = File(manifestPath)
        if (!manifestFile.exists()) {
            return Result.failure(workDataOf(KEY_LAST_ERROR to "Import queue file not found."))
        }

        val stagedPaths = runCatching {
            readManifestPaths(manifestFile)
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

        // Promote to a dataSync Foreground Service so backgrounding or locking the phone doesn't stall/kill the batch.
        runCatching {
            setForeground(
                createForegroundInfo(
                    title = "Importing clothes (1/${stagedFiles.size})",
                    text = "Starting background import…",
                    current = 0,
                    max = stagedFiles.size
                )
            )
        }

        val remainingPaths = stagedFiles.map { it.absolutePath }.toMutableList()
        var shouldCleanupRemaining = false

        try {
            val uris = stagedFiles.map { Uri.fromFile(it) }
            val result = container.importGarmentsUseCase(
                uris = uris,
                onItemProcessed = { index, _ ->
                    val completedFile = stagedFiles.getOrNull(index)
                    if (completedFile != null) {
                        val absPath = completedFile.absolutePath
                        remainingPaths.remove(absPath)
                        runCatching { if (completedFile.exists()) completedFile.delete() }
                        runCatching {
                            if (remainingPaths.isEmpty()) {
                                if (manifestFile.exists()) manifestFile.delete()
                            } else {
                                writeManifestPaths(manifestFile, remainingPaths)
                            }
                        }
                    }
                },
                onProgress = { progress ->
                    if (progress.isRunning) {
                        val data = workDataOf(
                            KEY_CURRENT_INDEX to progress.currentIndex,
                            KEY_TOTAL_COUNT to progress.totalCount,
                            KEY_STAGE_MESSAGE to progress.stageMessage,
                            KEY_COMPLETED to progress.completedCount,
                            KEY_FAILED to progress.failedCount
                        )
                        setProgressAsync(data)
                        postNotification(
                            context = applicationContext,
                            notificationId = FOREGROUND_NOTIFICATION_ID,
                            title = "Importing clothes (${progress.currentIndex}/${progress.totalCount})",
                            text = progress.stageMessage,
                            current = progress.completedCount + progress.failedCount,
                            max = progress.totalCount,
                            ongoing = true
                        )
                    }
                }
            )

            shouldCleanupRemaining = true
            val summaryText = when {
                result.importedCount > 0 && result.failedCount == 0 ->
                    "Added ${result.importedCount} garment${if (result.importedCount == 1) "" else "s"} to your closet."
                result.importedCount > 0 && result.failedCount > 0 ->
                    "Added ${result.importedCount}, failed ${result.failedCount}: ${result.lastErrorMessage.orEmpty()}"
                result.failedCount > 0 ->
                    "Import failed: ${result.lastErrorMessage ?: "Unknown error"}"
                else -> "Import finished."
            }
            // Post final summary to a separate ID so stopping the Foreground Service doesn't dismiss it.
            postNotification(
                context = applicationContext,
                notificationId = COMPLETION_NOTIFICATION_ID,
                title = "MyWardrobe import complete",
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
            val cancelMarker = cancelMarkerFile(applicationContext)
            val stoppedByApp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                stopReason == WorkInfo.STOP_REASON_CANCELLED_BY_APP
            val userCancelled = cancelMarker.exists() || stoppedByApp

            if (userCancelled) {
                shouldCleanupRemaining = true
                runCatching { if (cancelMarker.exists()) cancelMarker.delete() }
                postNotification(
                    context = applicationContext,
                    notificationId = COMPLETION_NOTIFICATION_ID,
                    title = "MyWardrobe import cancelled",
                    text = "Background import stopped.",
                    current = 0,
                    max = 0,
                    ongoing = false
                )
            }
            // On OS preemption, keep remaining staged files + manifest so WorkManager resumes seamlessly.
            throw ce
        } catch (missing: MissingApiKeyException) {
            shouldCleanupRemaining = true
            postNotification(
                context = applicationContext,
                notificationId = COMPLETION_NOTIFICATION_ID,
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
            shouldCleanupRemaining = true
            val msg = error.message ?: "Background import failed."
            postNotification(
                context = applicationContext,
                notificationId = COMPLETION_NOTIFICATION_ID,
                title = "MyWardrobe import failed",
                text = msg,
                current = 0,
                max = 0,
                ongoing = false
            )
            return Result.failure(workDataOf(KEY_LAST_ERROR to msg))
        } finally {
            if (shouldCleanupRemaining) {
                val leftoverFiles = remainingPaths.map { File(it) }
                container.imageProcessor.cleanupStagedImportFiles(leftoverFiles)
                runCatching { if (manifestFile.exists()) manifestFile.delete() }
            }
        }
    }

    private fun createForegroundInfo(
        title: String,
        text: String,
        current: Int,
        max: Int
    ): ForegroundInfo {
        ensureNotificationChannel(applicationContext)
        val notification = buildNotification(
            context = applicationContext,
            title = title,
            text = text,
            current = current,
            max = max,
            ongoing = true
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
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

    private fun buildNotification(
        context: Context,
        title: String,
        text: String,
        current: Int,
        max: Int,
        ongoing: Boolean
    ): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setAutoCancel(!ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (ongoing && max > 0) {
            builder.setProgress(max, current.coerceIn(0, max), false)
        } else if (ongoing) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(0, 0, false)
        }

        return builder.build()
    }

    private fun postNotification(
        context: Context,
        notificationId: Int,
        title: String,
        text: String,
        current: Int,
        max: Int,
        ongoing: Boolean
    ) {
        if (!canPostNotifications(context)) return
        val notification = buildNotification(context, title, text, current, max, ongoing)
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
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
        private const val FOREGROUND_NOTIFICATION_ID = 2041
        private const val COMPLETION_NOTIFICATION_ID = 2042
        private const val STALE_QUEUE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

        const val KEY_MANIFEST_PATH = "manifest_path"
        const val KEY_CURRENT_INDEX = "current_index"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_STAGE_MESSAGE = "stage_message"
        const val KEY_COMPLETED = "completed_count"
        const val KEY_FAILED = "failed_count"
        const val KEY_IMPORTED = "imported_count"
        const val KEY_LAST_ERROR = "last_error"
        const val KEY_MISSING_API_KEY = "missing_api_key"

        private fun queueDir(context: Context): File =
            File(context.filesDir, "import_queue").apply { if (!exists()) mkdirs() }

        private fun cancelMarkerFile(context: Context): File =
            File(queueDir(context), ".cancel_requested")

        internal fun writeManifestPaths(file: File, paths: List<String>) {
            file.parentFile?.mkdirs()
            file.writeText(paths.joinToString("\n"), Charsets.UTF_8)
        }

        internal fun readManifestPaths(file: File): List<String> =
            file.readLines(Charsets.UTF_8)
                .map { it.trim() }
                .filter { it.isNotEmpty() }

        suspend fun enqueue(context: Context, stagedPaths: List<String>): UUID =
            withContext(Dispatchers.IO) {
                val appContext = context.applicationContext
                val dir = queueDir(appContext)
                runCatching {
                    val marker = cancelMarkerFile(appContext)
                    if (marker.exists()) marker.delete()
                }

                val workManager = WorkManager.getInstance(appContext)
                val existing = runCatching {
                    workManager.getWorkInfosForUniqueWork(UNIQUE_WORK_NAME).get()
                }.getOrDefault(emptyList())
                val hasActiveWork = existing.any { !it.state.isFinished }

                if (!hasActiveWork) {
                    val cutoff = System.currentTimeMillis() - STALE_QUEUE_MAX_AGE_MS
                    val stagedSet = stagedPaths.toSet()
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile && file.absolutePath !in stagedSet && file.lastModified() < cutoff) {
                            runCatching { file.delete() }
                        }
                    }
                }

                val manifestFile = File(dir, "manifest_${UUID.randomUUID()}.txt")
                writeManifestPaths(manifestFile, stagedPaths)

                val data: Data = workDataOf(KEY_MANIFEST_PATH to manifestFile.absolutePath)
                val request = OneTimeWorkRequestBuilder<BatchImportWorker>()
                    .setInputData(data)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()

                val policy = if (hasActiveWork) {
                    ExistingWorkPolicy.APPEND_OR_REPLACE
                } else {
                    ExistingWorkPolicy.REPLACE
                }
                workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, policy, request)
                request.id
            }

        fun cancel(context: Context) {
            val appContext = context.applicationContext
            runCatching { cancelMarkerFile(appContext).writeText("1", Charsets.UTF_8) }
            WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
