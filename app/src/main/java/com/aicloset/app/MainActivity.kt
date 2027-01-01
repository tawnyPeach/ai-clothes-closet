package com.aicloset.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aicloset.app.ui.navigation.ClosetNavHost
import com.aicloset.app.ui.theme.AiClosetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as ClosetApplication).container
        setContent {
            AiClosetTheme {
                ClosetNavHost(appContainer = appContainer)
            }
        }
    }
}
