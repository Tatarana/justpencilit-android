package com.tatarana.justpencilit.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.text.Normalizer

/**
 * Estante de leitura (fase 2): cópia SÓ DE LEITURA de uma página de caderno
 * do iPad. A imagem não fica no banco — vem do relay quando a página é aberta
 * (ou antes, se o caderno estiver guardado offline); o texto do OCR do iPad
 * fica aqui, pra busca funcionar sem internet em todos os cadernos.
 */
@Entity(
    tableName = "snapshot_pages",
    indices = [Index("sectionId"), Index("notebookId")],
)
data class SnapshotPage(
    @PrimaryKey val id: String,
    val notebookId: String,
    val sectionId: String,
    val order: Int,
    /** Muda a cada edição no iPad; a imagem de cada revisão tem chave própria. */
    val rev: Long,
    /** Chave do pacote da imagem no relay (cifrado com essa chave como AAD). */
    val imageKey: String,
    val width: Int,
    val height: Int,
    /** Texto reconhecido pelo iPad (Live Text), para mostrar na busca. */
    val text: String?,
    /** [text] minúsculo e sem acentos, para buscar "acao" e achar "Ação". */
    val searchText: String,
) {
    /** Nome do arquivo da imagem no cache: muda junto com a revisão. */
    val imageFileName: String get() = "$id-$rev"
}

/** Caderno marcado para guardar todas as páginas no celular. */
@Entity(tableName = "pinned_notebooks")
data class PinnedNotebook(@PrimaryKey val notebookId: String)

/** Uma página encontrada na busca, com onde ela está. */
data class PageSearchHit(
    val id: String,
    val notebookId: String,
    val sectionId: String,
    val order: Int,
    val text: String?,
    val notebookTitle: String,
    val sectionTitle: String,
)

/** Um caderno da estante, montado a partir das seções e páginas recebidas. */
data class ShelfNotebook(
    val notebookId: String,
    val notebookTitle: String,
    val notebookColor: NotebookColor,
    val pageCount: Int,
    val pinned: Boolean,
)

@Dao
abstract class ShelfDao {
    @Query(
        """
        SELECT s.notebookId AS notebookId, s.notebookTitle AS notebookTitle, s.notebookColor AS notebookColor,
               (SELECT COUNT(*) FROM snapshot_pages p WHERE p.notebookId = s.notebookId) AS pageCount,
               EXISTS(SELECT 1 FROM pinned_notebooks n WHERE n.notebookId = s.notebookId) AS pinned
        FROM snapshot_sections s
        GROUP BY s.notebookId
        ORDER BY s.notebookTitle COLLATE NOCASE
        """
    )
    abstract fun observeNotebooks(): Flow<List<ShelfNotebook>>

    @Query(
        """
        SELECT p.* FROM snapshot_pages p
        JOIN snapshot_sections s ON s.id = p.sectionId
        WHERE p.notebookId = :notebookId
        ORDER BY s.`order`, p.`order`
        """
    )
    abstract fun observePages(notebookId: String): Flow<List<SnapshotPage>>

    @Query(
        """
        SELECT p.id, p.notebookId, p.sectionId, p.`order`, p.text,
               s.notebookTitle AS notebookTitle, s.title AS sectionTitle
        FROM snapshot_pages p JOIN snapshot_sections s ON s.id = p.sectionId
        WHERE p.searchText LIKE '%' || :normalizedQuery || '%' ESCAPE '\'
        ORDER BY s.notebookTitle COLLATE NOCASE, s.`order`, p.`order`
        LIMIT 200
        """
    )
    abstract fun search(normalizedQuery: String): Flow<List<PageSearchHit>>

    @Query("SELECT * FROM snapshot_pages WHERE notebookId IN (SELECT notebookId FROM pinned_notebooks)")
    abstract suspend fun pinnedPages(): List<SnapshotPage>

    @Query("SELECT * FROM snapshot_pages")
    abstract suspend fun allPages(): List<SnapshotPage>

    @Query("SELECT EXISTS(SELECT 1 FROM pinned_notebooks WHERE notebookId = :notebookId)")
    abstract suspend fun isPinned(notebookId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun pin(notebook: PinnedNotebook)

    @Query("DELETE FROM pinned_notebooks WHERE notebookId = :notebookId")
    abstract suspend fun unpin(notebookId: String)

    @Query("DELETE FROM snapshot_pages")
    abstract suspend fun deleteAllPages()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertPages(pages: List<SnapshotPage>)

    /** Caderno que sumiu do iPad (ou ficou protegido) deixa de estar guardado. */
    @Query("DELETE FROM pinned_notebooks WHERE notebookId NOT IN (SELECT notebookId FROM snapshot_sections)")
    abstract suspend fun unpinMissing()

    /** O snapshot do iPad é a verdade: troca todas as páginas de uma vez. */
    @Transaction
    open suspend fun replacePages(pages: List<SnapshotPage>) {
        deleteAllPages()
        insertPages(pages)
        unpinMissing()
    }
}

/** Minúsculas e sem acentos — o mesmo para o texto guardado e para a busca. */
fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()

/** Para o LIKE: escapa os curingas digitados pela pessoa. */
fun escapeLike(text: String): String =
    text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
