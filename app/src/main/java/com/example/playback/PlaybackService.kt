package com.example.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.data.MediaPreferencesRepository
import com.example.model.EqualizerConfig
import com.example.model.UhdEnhanceConfig
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val equalizerEngine = EqualizerEngine()

    private var currentEqConfig = EqualizerConfig()
    private var currentUhdConfig = UhdEnhanceConfig()
    private var backgroundPlayEnabled = true

    override fun onCreate() {
        super.onCreate()
        val prefs = MediaPreferencesRepository(applicationContext)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizerEngine.attachToAudioSession(audioSessionId, currentEqConfig)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.audioSessionId != 0) {
                    equalizerEngine.attachToAudioSession(player.audioSessionId, currentEqConfig)
                }
            }
        })

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .setCallback(ServiceSessionCallback())
            .build()

        serviceScope.launch {
            currentEqConfig = prefs.eqConfigFlow.first()
            currentUhdConfig = prefs.uhdConfigFlow.first()
            backgroundPlayEnabled = prefs.backgroundPlayFlow.first()
            applyUhdEffects(currentUhdConfig, rePrepareIfActive = false)
            if (player.audioSessionId != 0) {
                equalizerEngine.attachToAudioSession(player.audioSessionId, currentEqConfig)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null || !backgroundPlayEnabled || !currentPlayer.playWhenReady) {
            currentPlayer?.pause()
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        equalizerEngine.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun applyUhdEffects(config: UhdEnhanceConfig, rePrepareIfActive: Boolean) {
        currentUhdConfig = config
        val effects = UhdEnhanceGlEffect.buildEffects(config)
        if (!rePrepareIfActive || player.mediaItemCount == 0) {
            player.setVideoEffects(effects)
            return
        }

        val currentItem = player.currentMediaItem ?: return
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val shouldPlay = player.playWhenReady
        player.stop()
        player.setVideoEffects(effects)
        player.setMediaItem(currentItem, positionMs)
        player.prepare()
        player.playWhenReady = shouldPlay
    }

    private inner class ServiceSessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_SET_UHD_ENHANCE, Bundle.EMPTY))
                .add(SessionCommand(CMD_SET_EQ_CONFIG, Bundle.EMPTY))
                .add(SessionCommand(CMD_SET_BACKGROUND_PLAY, Bundle.EMPTY))
                .add(SessionCommand(CMD_GET_EQ_INFO, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_SET_UHD_ENHANCE -> {
                    val raw = args.getString(EXTRA_JSON)
                    if (!raw.isNullOrBlank()) {
                        runCatching { json.decodeFromString<UhdEnhanceConfig>(raw) }.onSuccess { cfg ->
                            applyUhdEffects(cfg, rePrepareIfActive = true)
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_SET_EQ_CONFIG -> {
                    val raw = args.getString(EXTRA_JSON)
                    if (!raw.isNullOrBlank()) {
                        runCatching { json.decodeFromString<EqualizerConfig>(raw) }.onSuccess { cfg ->
                            currentEqConfig = cfg
                            if (player.audioSessionId != 0) {
                                equalizerEngine.attachToAudioSession(player.audioSessionId, cfg)
                            } else {
                                equalizerEngine.applyConfig(cfg)
                            }
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_SET_BACKGROUND_PLAY -> {
                    backgroundPlayEnabled = args.getBoolean(EXTRA_BOOL, true)
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                CMD_GET_EQ_INFO -> {
                    if (player.audioSessionId != 0) {
                        equalizerEngine.attachToAudioSession(player.audioSessionId, currentEqConfig)
                    }
                    val infoJson = json.encodeToString(equalizerEngine.hardwareInfo)
                    val resultBundle = Bundle().apply { putString(EXTRA_JSON, infoJson) }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS, resultBundle))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    companion object {
        const val CMD_SET_UHD_ENHANCE = "com.example.luminaplay.SET_UHD_ENHANCE"
        const val CMD_SET_EQ_CONFIG = "com.example.luminaplay.SET_EQ_CONFIG"
        const val CMD_SET_BACKGROUND_PLAY = "com.example.luminaplay.SET_BACKGROUND_PLAY"
        const val CMD_GET_EQ_INFO = "com.example.luminaplay.GET_EQ_INFO"
        const val EXTRA_JSON = "extra_json"
        const val EXTRA_BOOL = "extra_bool"
    }
}
