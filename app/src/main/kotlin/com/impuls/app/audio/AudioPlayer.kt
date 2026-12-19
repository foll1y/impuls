package com.impuls.app.audio

import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class AudioPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath: StateFlow<String?> = _playingPath.asStateFlow()

    fun toggle(path: String) {
        if (_playingPath.value == path) {
            stop()
            return
        }
        play(path)
    }

    fun play(path: String) {
        stop()
        val file = File(path)
        if (!file.exists()) return

        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener {
                    stop()
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingPath.value = path
        }.onFailure {
            stop()
        }
    }

    fun stop() {
        val player = mediaPlayer
        mediaPlayer = null
        _playingPath.value = null
        if (player != null) {
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
    }
}
