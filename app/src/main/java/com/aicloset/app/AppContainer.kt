package com.aicloset.app

import android.content.Context
import com.aicloset.app.data.ai.GeminiStylistService
import com.aicloset.app.data.local.ClosetBackupManager
import com.aicloset.app.data.local.ClosetDatabase
import com.aicloset.app.data.local.GarmentImageProcessor
import com.aicloset.app.data.local.SettingsDataStore
import com.aicloset.app.data.remote.WeatherService
import com.aicloset.app.data.repository.ClosetRepository
import com.aicloset.app.domain.usecase.ImportGarmentsUseCase

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: ClosetDatabase by lazy {
        ClosetDatabase.getInstance(appContext)
    }

    val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val imageProcessor: GarmentImageProcessor by lazy {
        GarmentImageProcessor(appContext)
    }

    val weatherService: WeatherService by lazy {
        WeatherService()
    }

    val geminiStylistService: GeminiStylistService by lazy {
        GeminiStylistService()
    }

    val backupManager: ClosetBackupManager by lazy {
        ClosetBackupManager(
            context = appContext,
            database = database,
            settingsDataStore = settingsDataStore
        )
    }

    val closetRepository: ClosetRepository by lazy {
        ClosetRepository(
            appContext = appContext,
            garmentDao = database.garmentDao(),
            outfitHistoryDao = database.outfitHistoryDao(),
            settingsDataStore = settingsDataStore,
            imageProcessor = imageProcessor,
            weatherService = weatherService,
            geminiStylistService = geminiStylistService,
            backupManager = backupManager
        )
    }

    val importGarmentsUseCase: ImportGarmentsUseCase by lazy {
        ImportGarmentsUseCase(
            garmentDao = database.garmentDao(),
            settingsDataStore = settingsDataStore,
            imageProcessor = imageProcessor,
            geminiStylistService = geminiStylistService
        )
    }
}
