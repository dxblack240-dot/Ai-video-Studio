package com.aistudio.aivideostudio.videopreview

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.CompositionPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lifecycle-safe wrapper around Media3 CompositionPlayer for real-time hardware preview
 * of the SSOT Composition on the main thread.
 */
@OptIn(ExperimentalApi::class, UnstableApi::class)
class StudioCompositionPlayerController(private val context: Context) {

    private var player: CompositionPlayer? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun getOrCreatePlayer(): CompositionPlayer {
        player?.let { return it }
        return CompositionPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    _isPlaying.value = playing
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    _isReady.value = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED
                }

                override fun onPlayerError(error: PlaybackException) {
                    _errorMessage.value = error.localizedMessage ?: "CompositionPlayer error"
                    _isPlaying.value = false
                    _isReady.value = false
                }
            })
            player = this
        }
    }

    fun prepareComposition(composition: Composition, playWhenReady: Boolean = false) {
        val activePlayer = getOrCreatePlayer()
        _errorMessage.value = null
        activePlayer.setComposition(composition)
        activePlayer.playWhenReady = playWhenReady
        activePlayer.prepare()
    }

    fun play() {
        player?.play()
    }

    fun pause() {
        player?.pause()
    }

    fun seekToUs(positionUs: Long) {
        player?.seekTo((positionUs / 1_000L).coerceAtLeast(0L))
    }

    fun currentPositionUs(): Long = (player?.currentPosition ?: 0L) * 1_000L

    fun release() {
        runCatching { player?.release() }
        player = null
        _isPlaying.value = false
        _isReady.value = false
    }
}
