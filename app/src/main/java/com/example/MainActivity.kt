package com.example

import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MeepCoreScreen
import com.example.ui.theme.MeepCoreTheme
import com.example.viewmodel.MeepCoreViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MeepCoreViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            MeepCoreTheme(palette = uiState.palette) {
                MeepCoreScreen(
                    viewModel = viewModel,
                    uiState = uiState,
                )
            }
        }
    }
}
