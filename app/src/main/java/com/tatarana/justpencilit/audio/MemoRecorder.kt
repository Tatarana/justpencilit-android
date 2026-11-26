package com.tatarana.justpencilit.audio

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.tatarana.justpencilit.data.AudioMemo
import com.tatarana.justpencilit.data.AudioStore
import com.tatarana.justpencilit.data.MemoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10

/**
 * Grava as fitas. Vive no AppContainer (não numa tela), pra gravação
 * continuar se a pessoa sair do app ou apagar a tela — o [RecordingService]
 * só existe pra dar ao Android o "primeiro plano" que o microfone exige.
 *
 * Formato: AAC mono 44,1 kHz em .m4a — o mesmo do AudioRecorderService do
 * iPad, então o AVAudioFile/SpeechAnalyzer de lá abre direto, sem conversão.
 */
class MemoRecorder(
    private val context: Context,
    private val repository: MemoRepository,
    private val audioStore: AudioStore,
    private val scope: CoroutineScope,
) {
    data class State(
        val isRecording: Boolean = false,
        val elapsedMs: Long = 0,
        /** Volume agora, 0..1 — anima o VU-meter. */
        val level: Float = 0f,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var fileName: String? = null
    private var startedAt = 0L
    private var meterJob: Job? = null

    /** Começa a gravar. Precisa da permissão RECORD_AUDIO já concedida. */
    fun start(): Boolean {
        if (recorder != null) return true

        val name = repository.newAudioFileName()
        val file = audioStore.file(name)
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(96_000)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            Log.w(TAG, "Não consegui começar a gravar", e)
            r.release()
            file.delete()
            return false
        }

        try {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java))
        } catch (e: Exception) {
            // Sem o serviço a gravação segue enquanto o app estiver na tela;
            // só não sobrevive a ir pro 2º plano. Melhor que não gravar.
            Log.w(TAG, "Serviço de gravação não subiu", e)
        }

        recorder = r
        fileName = name
        startedAt = SystemClock.elapsedRealtime()
        _state.value = State(isRecording = true)
        startMeter()
        return true
    }

    /** Para e guarda a fita. `onSaved(null)` se não deu (ex: gravação vazia). */
    fun stopAndSave(onSaved: (AudioMemo?) -> Unit = {}) {
        val r = recorder ?: return
        val name = fileName ?: return
        val duration = SystemClock.elapsedRealtime() - startedAt
        val ok = try {
            r.stop()
            true
        } catch (e: RuntimeException) {
            // O MediaRecorder lança isso quando parado antes de ter qualquer dado.
            false
        }
        cleanup(r)
        if (!ok) {
            audioStore.delete(name)
            onSaved(null)
            return
        }
        scope.launch { onSaved(repository.createMemo(name, duration)) }
    }

    /** Desiste: para e apaga o arquivo parcial. */
    fun cancel() {
        val r = recorder ?: return
        val name = fileName
        try {
            r.stop()
        } catch (_: RuntimeException) {
        }
        cleanup(r)
        name?.let(audioStore::delete)
    }

    private fun cleanup(r: MediaRecorder) {
        meterJob?.cancel()
        meterJob = null
        r.release()
        recorder = null
        fileName = null
        _state.value = State()
        context.stopService(Intent(context, RecordingService::class.java))
    }

    private fun startMeter() {
        meterJob?.cancel()
        meterJob = scope.launch {
            while (isActive) {
                val r = recorder ?: break
                val amplitude = try {
                    r.maxAmplitude
                } catch (_: IllegalStateException) {
                    0
                }
                // Amplitude (0..32767) → dBFS → 0..1, mesma curva do iPad
                // ((dB + 50) / 50): reage bem a voz sem saturar em silêncio.
                val level = if (amplitude <= 0) 0f else {
                    val db = 20 * log10(amplitude / 32767.0)
                    ((db + 50) / 50).toFloat().coerceIn(0f, 1f)
                }
                _state.value = _state.value.copy(
                    elapsedMs = SystemClock.elapsedRealtime() - startedAt,
                    level = level,
                )
                delay(80)
            }
        }
    }

    private companion object {
        const val TAG = "MemoRecorder"
    }
}
