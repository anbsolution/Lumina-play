package com.example

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.LuminaApp
import com.example.ui.theme.LuminaPlayTheme
import com.example.viewmodel.LuminaViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: LuminaViewModel by viewModels()
    private var isInPipModeState by mutableStateOf(false)
    private var isFullscreenState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val darkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
            LuminaPlayTheme(darkTheme = darkTheme, dynamicColor = false) {
                LuminaApp(
                    viewModel = viewModel,
                    isInPipMode = isInPipModeState,
                    isFullscreen = isFullscreenState,
                    onToggleFullscreen = { toggleFullscreen() },
                    onEnterPip = { enterPipIfSupported() }
                )
            }
        }
        if (savedInstanceState == null) openIncomingMedia(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openIncomingMedia(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val snap = viewModel.playerState.value
        val bgEnabled = viewModel.backgroundPlayEnabled.value
        if (snap.isPlaying && snap.currentMediaType == com.example.model.MediaType.VIDEO && !bgEnabled) {
            enterPipIfSupported()
        }
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val snap = viewModel.playerState.value
            val w = snap.videoWidth.takeIf { it > 0 } ?: 16
            val h = snap.videoHeight.takeIf { it > 0 } ?: 9
            val ratio = Rational(w, h).let { r ->
                val v = r.toFloat()
                when {
                    v > 2.39f -> Rational(239, 100)
                    v < 0.42f -> Rational(100, 239)
                    else -> r
                }
            }
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(ratio)
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    private fun toggleFullscreen() {
        isFullscreenState = !isFullscreenState
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isFullscreenState) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun openIncomingMedia(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val mimeType = sequenceOf(
            intent.type,
            contentResolver.getType(uri),
            MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(MimeTypeMap.getFileExtensionFromUrl(uri.toString()))
        ).filterNotNull().firstOrNull {
            it.startsWith("audio/", ignoreCase = true) ||
                it.startsWith("video/", ignoreCase = true)
        } ?: return
        val mediaType = when {
            mimeType.startsWith("audio/", ignoreCase = true) -> com.example.model.MediaType.AUDIO
            else -> com.example.model.MediaType.VIDEO
        }
        viewModel.openExternalMedia(uri, mediaType)
    }
}
