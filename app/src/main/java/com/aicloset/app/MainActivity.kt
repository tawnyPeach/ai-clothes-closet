package com.aicloset.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aicloset.app.domain.model.AppThemeMode
import com.aicloset.app.domain.model.UserSettings
import com.aicloset.app.ui.navigation.ClosetNavHost
import com.aicloset.app.ui.theme.AiClosetTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private val sharedImageUri = MutableStateFlow<Uri?>(null)
    private val sharedMultipleUris = MutableStateFlow<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        val appContainer = (application as ClosetApplication).container
        setContent {
            val settings by appContainer.settingsDataStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = UserSettings())
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(useDarkTheme) {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            AiClosetTheme(
                darkTheme = useDarkTheme,
                studioPolishEnabled = settings.studioPolishEnabled
            ) {
                ClosetNavHost(
                    appContainer = appContainer,
                    sharedImageUriFlow = sharedImageUri.asStateFlow(),
                    onConsumeSharedUri = { sharedImageUri.value = null },
                    sharedMultipleUrisFlow = sharedMultipleUris.asStateFlow(),
                    onConsumeSharedMultipleUris = { sharedMultipleUris.value = emptyList() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> if (intent.type?.startsWith("image/") == true) {
                val streamUri = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (streamUri != null) {
                    sharedImageUri.value = streamUri
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> if (intent.type?.startsWith("image/") == true) {
                val uris = IntentCompat.getParcelableArrayListExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (!uris.isNullOrEmpty()) {
                    sharedMultipleUris.value = uris
                }
            }
        }
    }
}
