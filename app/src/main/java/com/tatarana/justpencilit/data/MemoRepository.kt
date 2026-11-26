package com.tatarana.justpencilit.data

import com.tatarana.justpencilit.sync.SnapshotDto
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Único ponto de escrita das fitas. Regra de ouro da caderneta: o celular
 * só CRIA fitas e edita título/etiqueta delas — nunca mexe no conteúdo dos
 * cadernos do iPad. Isso é o que deixa a sincronização sem conflitos reais.
 */
class MemoRepository(
    private val memoDao: AudioMemoDao,
    private val sectionDao: SnapshotSectionDao,
    private val audioStore: AudioStore,
) {
    private val titleFormat = SimpleDateFormat("dd/MM 'às' HH:mm", Locale.forLanguageTag("pt-BR"))

    fun memos(): Flow<List<AudioMemo>> = memoDao.observeAll()
    fun memo(id: String): Flow<AudioMemo?> = memoDao.observe(id)
    fun pendingCount(): Flow<Int> = memoDao.observePendingCount()
    fun sections(): Flow<List<SnapshotSection>> = sectionDao.observeAll()

    fun newAudioFileName(): String = "${UUID.randomUUID().toString().uppercase()}.m4a"

    suspend fun createMemo(audioFileName: String, durationMs: Long): AudioMemo {
        val now = System.currentTimeMillis()
        val memo = AudioMemo(
            id = UUID.randomUUID().toString().uppercase(),
            title = "Ideia de ${titleFormat.format(Date(now))}",
            createdAt = now,
            durationMs = durationMs,
            audioFileName = audioFileName,
            transcript = null,
            transcriptionStatus = TranscriptionStatus.PENDING,
            coverColor = NotebookColor.forOrder(memoDao.count()),
            sectionId = null,
            syncState = SyncState.LOCAL_ONLY,
            updatedAt = now,
        )
        memoDao.insert(memo)
        return memo
    }

    suspend fun rename(id: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        editLocally(id) { it.copy(title = clean) }
    }

    suspend fun tag(id: String, sectionId: String?) {
        editLocally(id) { it.copy(sectionId = sectionId) }
    }

    /**
     * v0: apaga só aqui. Uma fita já entregue ao iPad continua lá — apagar
     * dos dois lados precisa de "lápide" no protocolo (ver docs/SYNC_PROTOCOL.md).
     */
    suspend fun delete(memo: AudioMemo) {
        memoDao.delete(memo)
        audioStore.delete(memo.audioFileName)
    }

    private suspend fun editLocally(id: String, change: (AudioMemo) -> AudioMemo) {
        val current = memoDao.get(id) ?: return
        val edited = change(current)
        memoDao.update(
            edited.copy(
                syncState = if (current.syncState == SyncState.SYNCED) SyncState.DIRTY else current.syncState,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    // ---- usado pelo SyncManager ----

    suspend fun pendingUploads(): List<AudioMemo> = memoDao.pending()

    suspend fun markSynced(memo: AudioMemo) = memoDao.markSynced(memo.id, memo.updatedAt)

    /**
     * Aplica o que veio do iPad. Por campo: transcrição é sempre do iPad;
     * título é do iPad, a não ser que tenha sido editado aqui e ainda não
     * enviado (DIRTY) — aí o daqui vence e sobe na próxima.
     */
    suspend fun applySnapshot(snapshot: SnapshotDto) {
        sectionDao.replaceAll(
            snapshot.sections.map {
                SnapshotSection(
                    id = it.id,
                    notebookId = it.notebookId,
                    notebookTitle = it.notebookTitle,
                    title = it.title,
                    order = it.order,
                    notebookColor = NotebookColor.fromRaw(it.notebookColor),
                )
            }
        )
        for (update in snapshot.memoUpdates) {
            val memo = memoDao.get(update.id) ?: continue
            memoDao.update(
                memo.copy(
                    transcript = update.transcript ?: memo.transcript,
                    transcriptionStatus = TranscriptionStatus.fromRaw(update.transcriptionStatus),
                    title = if (memo.syncState == SyncState.DIRTY) memo.title else (update.title ?: memo.title),
                )
            )
        }
    }
}
