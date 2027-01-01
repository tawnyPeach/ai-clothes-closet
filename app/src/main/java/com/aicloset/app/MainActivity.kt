package com.aicloset.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import com.aicloset.app.ui.navigation.ClosetNavHost
import com.aicloset.app.ui.theme.AiClosetTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {

    private val sharedImageUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        val appContainer = (application as ClosetApplication).container
        setContent {
            AiClosetTheme {
                ClosetNavHost(
                    appContainer = appContainer,
                    sharedImageUriFlow = sharedImageUri.asStateFlow(),
                    onConsumeSharedUri = { sharedImageUri.value = null }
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
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val streamUri = IntentCompat.getParcelableExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java
            )
            if (streamUri != null) {
                sharedImageUri.value = streamUri
            }
        }
    }
}
