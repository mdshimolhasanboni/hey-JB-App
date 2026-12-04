package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.HeyJbTheme
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.navigation.HeyJbNavGraph

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as HeyJbApplication).container

        setContent {
            val config by container.settingsRepository.configFlow
                .collectAsStateWithLifecycle(initialValue = AssistantConfigSnapshot())

            HeyJbTheme(themeMode = config.themeMode) {
                HeyJbNavGraph()
            }
        }
    }
}
