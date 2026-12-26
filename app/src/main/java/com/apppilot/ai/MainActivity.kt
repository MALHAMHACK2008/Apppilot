package com.apppilot.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import com.apppilot.ai.ui.MainScreen
import com.apppilot.ai.ui.theme.AppPilotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppPilotTheme(darkTheme = isSystemInDarkTheme()) {
                MainScreen()
            }
        }
    }
}
