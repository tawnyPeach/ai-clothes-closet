package com.aicloset.app.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aicloset.app.ClosetApplication
import com.aicloset.app.MainActivity
import com.aicloset.app.data.local.displayImagePath
import com.aicloset.app.domain.model.UserSettings
import com.aicloset.app.domain.model.WidgetOutfitSnapshot
import com.aicloset.app.widget.MorningOutfitWidget
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

class MorningWidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as ClosetApplication).container
        val settings = container.settingsDataStore.getCurrentSettings()
        if (!settings.morningWidgetAutoRefresh) {
            return Result.success()
        }

        val todayEpochDay = LocalDate.now().toEpochDay()
        val freshWeather = runCatching {
            container.weatherService.fetchCurrentWeather(
                latitude = settings.latitude,
                longitude = settings.longitude,
                locationLabel = settings.cityName
            )
        }.getOrNull()

        val weatherLine = freshWeather?.let {
            "${String.format(Locale.US, "%.0f°C", it.temperatureC)} · ${it.conditionLabel}"
        } ?: "Ready to wear"

        val plannedForToday = container.database.outfitHistoryDao().getPlannedForDay(todayEpochDay)
        val existingSnapshot = container.settingsDataStore.getWidgetOutfitSnapshot()

        val updatedSnapshot: WidgetOutfitSnapshot? = when {
            plannedForToday != null -> {
                val items = container.database.garmentDao().getByIds(plannedForToday.itemIds)
                if (items.isNotEmpty()) {
                    WidgetOutfitSnapshot(
                        dateEpochDay = todayEpochDay,
                        locationLabel = freshWeather?.locationLabel ?: settings.cityName,
                        weatherLine = weatherLine,
                        outfitName = plannedForToday.outfitName,
                        itemIds = items.map { it.id },
                        itemNames = items.take(3).map { it.name },
                        primaryImagePath = items.firstOrNull()?.displayImagePath(),
                        imagePaths = items.take(3).map { it.displayImagePath() },
                        isWornToday = false
                    )
                } else null
            }
            existingSnapshot != null -> {
                val wearable = container.database.garmentDao().getWearableGarments()
                val wearableById = wearable.associateBy { it.id }
                val existingStillClean = existingSnapshot.itemIds.isNotEmpty() &&
                    existingSnapshot.itemIds.all { it in wearableById }

                if (existingStillClean) {
                    val items = existingSnapshot.itemIds.mapNotNull { wearableById[it] }
                    existingSnapshot.copy(
                        dateEpochDay = todayEpochDay,
                        locationLabel = freshWeather?.locationLabel ?: settings.cityName,
                        weatherLine = weatherLine,
                        primaryImagePath = items.firstOrNull()?.displayImagePath() ?: existingSnapshot.primaryImagePath,
                        imagePaths = items.take(3).map { it.displayImagePath() },
                        isWornToday = if (existingSnapshot.dateEpochDay == todayEpochDay) existingSnapshot.isWornToday else false
                    )
                } else {
                    pickCleanSavedOutfitSnapshot(container, todayEpochDay, freshWeather?.locationLabel ?: settings.cityName, weatherLine)
                        ?: existingSnapshot.copy(
                            dateEpochDay = todayEpochDay,
                            locationLabel = freshWeather?.locationLabel ?: settings.cityName,
                            weatherLine = weatherLine,
                            isWornToday = false
                        )
                }
            }
            else -> pickCleanSavedOutfitSnapshot(
                container = container,
                todayEpochDay = todayEpochDay,
                locationLabel = freshWeather?.locationLabel ?: settings.cityName,
                weatherLine = weatherLine
            )
        }

        if (updatedSnapshot != null) {
            container.settingsDataStore.saveWidgetOutfitSnapshot(updatedSnapshot)
        }
        MorningOutfitWidget.refreshAll(applicationContext)

        if (settings.morningNotificationEnabled && updatedSnapshot != null) {
            postMorningNotification(applicationContext, updatedSnapshot)
        }
        return Result.success()
    }

    private suspend fun pickCleanSavedOutfitSnapshot(
        container: com.aicloset.app.AppContainer,
        todayEpochDay: Long,
        locationLabel: String,
        weatherLine: String
    ): WidgetOutfitSnapshot? {
        val wearableIds = container.database.garmentDao().getWearableGarments().map { it.id }.toSet()
        val savedOutfits = container.database.outfitHistoryDao().getAllSavedOutfitsSnapshot()
        val candidate = savedOutfits.firstOrNull { outfit ->
            outfit.itemIds.isNotEmpty() && outfit.itemIds.all { it in wearableIds }
        } ?: return null
        val items = container.database.garmentDao().getByIds(candidate.itemIds)
        if (items.isEmpty()) return null
        return WidgetOutfitSnapshot(
            dateEpochDay = todayEpochDay,
            locationLabel = locationLabel,
            weatherLine = weatherLine,
            outfitName = candidate.name,
            itemIds = items.map { it.id },
            itemNames = items.take(3).map { it.name },
            primaryImagePath = items.firstOrNull()?.displayImagePath(),
            imagePaths = items.take(3).map { it.displayImagePath() },
            isWornToday = false
        )
    }

    private fun postMorningNotification(context: Context, snapshot: WidgetOutfitSnapshot) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Morning Outfit Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily weather and outfit reminder from MyWardrobe."
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle("${snapshot.locationLabel} · ${snapshot.weatherLine}")
            .setContentText("Today's look: ${snapshot.outfitName}")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "morning_widget_refresh"
        private const val CHANNEL_ID = "morning_outfit_channel"
        private const val NOTIFICATION_ID = 2051
    }
}

object MorningWidgetScheduler {
    private const val UNIQUE_WORK_NAME = "morning_widget_refresh"

    fun syncSchedule(context: Context, settings: UserSettings) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!settings.morningWidgetAutoRefresh) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val now = LocalDateTime.now()
        val targetHour = settings.morningRefreshHour.coerceIn(5, 11)
        var nextRun = now.withHour(targetHour).withMinute(0).withSecond(0).withNano(0)
        if (!nextRun.isAfter(now)) {
            nextRun = nextRun.plusDays(1)
        }
        val initialDelayMinutes = Duration.between(now, nextRun).toMinutes().coerceAtLeast(1L)

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<MorningWidgetRefreshWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
