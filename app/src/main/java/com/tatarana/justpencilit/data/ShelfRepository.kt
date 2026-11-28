package com.tatarana.justpencilit.data

import com.tatarana.justpencilit.sync.PageDto
import com.tatarana.justpencilit.sync.SyncTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A estante de leitura (fase 2). Só lê o que o iPad publica: o celular nunca
 * edita uma página.
 */
class ShelfRepository(
    private val dao: ShelfDao,
    private val images: PageImageStore,
    private val transport: SyncTransport,
) {
    private val downloadLock = Mutex()

    fun notebooks(): Flow<List<ShelfNotebook>> = dao.observeNotebooks()
    fun pages(notebookId: String): Flow<List<SnapshotPage>> = dao.observePages(notebookId)

    fun search(query: String): Flow<List<PageSearchHit>> {
        val normalized = normalizeForSearch(query.trim())
        return if (normalized.length < 2) flowOf(emptyList()) else dao.search(escapeLike(normalized))
    }

    /** Guarda (ou deixa de guardar) todas as páginas do caderno no celular. */
    suspend fun setPinned(notebookId: String, pinned: Boolean) {
        if (pinned) dao.pin(PinnedNotebook(notebookId)) else dao.unpin(notebookId)
        withContext(Dispatchers.IO) {
            dao.allPages().filter { it.notebookId == notebookId }.forEach { images.move(it, pinned) }
        }
    }

    /** A imagem da página: do celular se já tiver, senão baixa do relay. `null` sem conexão. */
    suspend fun image(page: SnapshotPage): File? = withContext(Dispatchers.IO) {
        images.find(page) ?: runCatching {
            downloadLock.withLock {
                images.find(page) ?: transport.fetchPageImage(page.imageKey)?.let { bytes ->
                    images.save(page, bytes, pinned = dao.isPinned(page.notebookId))
                }
            }
        }.getOrNull()
    }

    // ---- usado pelo SyncManager ----

    suspend fun applyPages(pages: List<PageDto>) {
        val entities = pages.map {
            SnapshotPage(
                id = it.id,
                notebookId = it.notebookId,
                sectionId = it.sectionId,
                order = it.order,
                rev = it.rev,
                imageKey = it.imageKey,
                width = it.width,
                height = it.height,
                text = it.text,
                searchText = normalizeForSearch(it.text.orEmpty()),
            )
        }
        dao.replacePages(entities)
        withContext(Dispatchers.IO) { images.retainOnly(entities) }
    }

    /**
     * Baixa o que falta dos cadernos guardados offline. Para na primeira falha
     * de rede: o resto vem na próxima rodada.
     */
    suspend fun prefetchPinned() {
        for (page in dao.pinnedPages()) {
            if (images.find(page) != null) continue
            val bytes = transport.fetchPageImage(page.imageKey) ?: continue
            withContext(Dispatchers.IO) { images.save(page, bytes, pinned = true) }
        }
    }
}
