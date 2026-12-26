package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.media3.common.util.UnstableApi
import com.example.amharicvideoeditor.ai.configureAppCheck
import com.example.amharicvideoeditor.ui.VideoEditorScreen
import com.example.amharicvideoeditor.ui.VideoEditorViewModel
import com.example.ui.theme.FidelCutTheme

@UnstableApi
class MainActivity : ComponentActivity() {

    private val editorViewModel: VideoEditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            FidelCutTheme {
                VideoEditorScreen(viewModel = editorViewModel)
            }
        }
    }
}
