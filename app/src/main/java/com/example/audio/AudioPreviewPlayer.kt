package com.example.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight lifecycle-safe audio preview player for generated Voice, Music, and SFX files.
 * Releases MediaPlayer immediately on completion or cleanup to avoid memory leaks.
 */
class AudioPreviewPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null

    private val _playingUri = MutableStateFlow<String?>(null)
    val playingUri: StateFlow<String?> = _playingUri.asStateFlow()

    fun togglePlay(uriString: String) {
        if (_playingUri.value == uriString) {
            stop()
            return
        }
        stop()
        try {
            val uri = Uri.parse(uriString)
            val player = MediaPlayer().apply {
                setDataSource(context.applicationContext, uri)
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingUri.value = uriString
        } catch (_: Exception) {
            stop()
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        mediaPlayer = null
        _playingUri.value = null
    }
}
