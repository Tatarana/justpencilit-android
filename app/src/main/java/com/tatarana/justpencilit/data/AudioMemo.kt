package com.tatarana.justpencilit.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Mesmos valores crus do `TranscriptionStatus` do iPad. */
enum class TranscriptionStatus(val raw: String) {
    PENDING("pending"),
    TRANSCRIBING("transcribing"),
    DONE("done"),
    FAILED("failed");

    companion object {
        fun fromRaw(raw: String?): TranscriptionStatus = entries.firstOrNull { it.raw == raw } ?: PENDING
    }
}

/**
 * Onde esta fita está em relação ao iPad.
 *
 * - [LOCAL_ONLY]: gravada aqui, o iPad ainda nem sabe que existe (vai com o áudio).
 * - [DIRTY]: o iPad já tem, mas o título/etiqueta mudou aqui depois (vai só o metadado).
 * - [SYNCED]: nada pendente.
 */
enum class SyncState { LOCAL_ONLY, DIRTY, SYNCED }

/**
 * Um memo de voz — o espelho do `AudioMemo` do iPad. A transcrição NÃO é
 * feita no celular: quem transcreve é o iPad (SpeechAnalyzer, no aparelho),
 * e o texto volta pra cá na sincronização seguinte.
 */
@Entity(tableName = "audio_memos")
data class AudioMemo(
    /** UUID em maiúsculas, mesmo formato do `uuidString` do iOS. */
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val durationMs: Long,
    val audioFileName: String,
    val transcript: String?,
    val transcriptionStatus: TranscriptionStatus,
    val coverColor: NotebookColor,
    /** Id de uma seção do iPad (ver [SnapshotSection]); só uma etiqueta. */
    val sectionId: String?,
    val syncState: SyncState,
    /** Muda a cada edição local — usado pra não marcar como sincronizado
     *  algo que foi editado DURANTE um envio. */
    val updatedAt: Long,
    /**
     * Apagada aqui, mas o iPad ainda não ficou sabendo. Some da tela na hora;
     * a linha só é removida de vez depois que a exclusão sobe.
     */
    val deletedAt: Long? = null,
)
