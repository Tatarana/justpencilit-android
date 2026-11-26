package com.tatarana.justpencilit.audio

import android.media.MediaPlayer
import android.util.Log
import java.io.File

/**
 * Tocador simples de uma fita. Criado e liberado pela tela de detalhe
 * (ver MemoDetailScreen), que também faz o polling da posição pra barra.
 */
class MemoPlayer(private val file: File) {
    private var player: MediaPlayer? = null

    var onCompletion: (() -> Unit)? = null

    val durationMs: Int get() = player?.duration ?: 0
    val positionMs: Int get() = player?.currentPosition ?: 0

    fun play(): Boolean {
        val p = ensurePlayer() ?: return false
        p.start()
        return true
    }

    fun pause() {
        player?.takeIf { it.isPlaying }?.pause()
    }

    fun seekTo(fraction: Float) {
        val p = ensurePlayer() ?: return
        p.seekTo((p.duration * fraction.coerceIn(0f, 1f)).toInt())
    }

    fun release() {
        player?.release()
        player = null
    }

    private fun ensurePlayer(): MediaPlayer? {
        player?.let { return it }
        if (!file.exists()) return null
        return try {
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { onCompletion?.invoke() }
            }.also { player = it }
        } catch (e: Exception) {
            Log.w("MemoPlayer", "Não consegui abrir ${file.name}", e)
            null
        }
    }
}
