package com.tatarana.justpencilit.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.tatarana.justpencilit.data.AppDatabase
import com.tatarana.justpencilit.data.AudioStore
import com.tatarana.justpencilit.data.MemoRepository
import com.tatarana.justpencilit.data.PageImageStore
import com.tatarana.justpencilit.data.ShareRepository
import com.tatarana.justpencilit.data.ShelfRepository
import com.tatarana.justpencilit.data.SyncState
import com.tatarana.justpencilit.data.TranscriptionStatus
import com.tatarana.justpencilit.sync.relay.RelayHttpException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * A lógica da sincronização e das fitas, com banco Room de verdade (em
 * memória) e um transporte falso no lugar do relay.
 */
@RunWith(RobolectricTestRunner::class)
// Application vazia: a do app sobe o WorkManager e o container inteiro.
@Config(sdk = [34], application = android.app.Application::class)
class SyncManagerTest {
    private lateinit var db: AppDatabase
    private lateinit var memos: MemoRepository
    private lateinit var shelf: ShelfRepository
    private lateinit var pairing: PairingStore
    private lateinit var audio: AudioStore
    private lateinit var transport: FakeTransport
    private lateinit var shares: ShareRepository
    private lateinit var sync: SyncManager
    private var localChanges = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        audio = AudioStore(context)
        memos = MemoRepository(db.audioMemoDao(), db.snapshotSectionDao(), audio) { localChanges++ }
        transport = FakeTransport()
        shelf = ShelfRepository(db.shelfDao(), PageImageStore(context), transport)
        pairing = PairingStore(context)
        shares = ShareRepository(context, db.shareDao())
        sync = SyncManager(memos, transport, audio, pairing, shelf, shares)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun newMemo(): String {
        val name = memos.newAudioFileName()
        audio.file(name).writeBytes(byteArrayOf(1, 2, 3))
        return memos.createMemo(name, durationMs = 5_000).id
    }

    private fun snapshot(version: String, generatedAt: Long, block: SnapshotDto.() -> SnapshotDto = { this }) =
        PulledSnapshot(SnapshotDto(protocolVersion = 1, generatedAt = generatedAt, sections = emptyList(), memoUpdates = emptyList()).block(), version)

    @Test
    fun `fita nova sobe com o áudio, uma vez, e vira no iPad`() = runTest {
        val id = newMemo()
        assertEquals(1, localChanges)

        assertTrue(sync.syncNow() is SyncStatus.Done)
        assertEquals(1, transport.announced.size)
        assertEquals(listOf(id), transport.pushed.single().items.map { it.id })
        assertTrue(transport.pushed.single().items.single().isNew)
        assertEquals(1, transport.pushedFiles.size)
        assertEquals(SyncState.SYNCED, db.audioMemoDao().get(id)!!.syncState)

        // Segunda rodada: nada pendente, e o celular não se apresenta de novo.
        sync.syncNow()
        assertEquals(1, transport.pushed.size)
        assertEquals(1, transport.announced.size)
    }

    @Test
    fun `renomear depois de enviar sobe só os dados`() = runTest {
        val id = newMemo()
        sync.syncNow()
        memos.rename(id, "Novo nome")
        assertEquals(SyncState.DIRTY, db.audioMemoDao().get(id)!!.syncState)

        sync.syncNow()
        val item = transport.pushed.last().items.single()
        assertFalse(item.isNew)
        assertEquals("Novo nome", item.title)
        assertNull(item.audioFileName)
    }

    @Test
    fun `apagar fita que o iPad não tem some na hora e a que ele tem vira exclusão pendente`() = runTest {
        val local = newMemo()
        memos.delete(db.audioMemoDao().get(local)!!)
        assertNull(db.audioMemoDao().get(local))

        val synced = newMemo()
        sync.syncNow()
        memos.delete(db.audioMemoDao().get(synced)!!)
        // Some da tela, mas a linha fica até a exclusão subir.
        assertTrue(memos.memos().first().none { it.id == synced })
        assertEquals(0, memos.pendingCountNow())

        sync.syncNow()
        assertTrue(transport.pushed.last().items.single().isDeleted)
        assertNull(db.audioMemoDao().get(synced))
    }

    @Test
    fun `snapshot aplica transcrição e apaga o que o iPad apagou`() = runTest {
        val kept = newMemo()
        val gone = newMemo()
        sync.syncNow()

        transport.snapshot = snapshot("v1", generatedAt = 10) {
            copy(
                memoUpdates = listOf(MemoUpdateDto(kept, title = "Título do iPad", transcript = "texto", transcriptionStatus = "done")),
                deletedMemoIds = listOf(gone),
            )
        }
        sync.syncNow()

        db.audioMemoDao().get(kept)!!.let {
            assertEquals("texto", it.transcript)
            assertEquals(TranscriptionStatus.DONE, it.transcriptionStatus)
            assertEquals("Título do iPad", it.title)
        }
        assertNull(db.audioMemoDao().get(gone))
        assertEquals("v1", pairing.lastSnapshotVersion)
    }

    @Test
    fun `título editado aqui e ainda não enviado vence o do iPad`() = runTest {
        val id = newMemo()
        sync.syncNow()
        memos.rename(id, "Meu título") // DIRTY até a próxima rodada

        memos.applySnapshot(
            SnapshotDto(
                protocolVersion = 1, generatedAt = 10, sections = emptyList(),
                memoUpdates = listOf(MemoUpdateDto(id, title = "Do iPad", transcript = "texto", transcriptionStatus = "done")),
            )
        )
        db.audioMemoDao().get(id)!!.let {
            assertEquals("Meu título", it.title)
            assertEquals("texto", it.transcript) // a transcrição é sempre a do iPad
        }
    }

    @Test
    fun `mesmo ETag não aplica de novo e snapshot mais novo que o app pede atualização`() = runTest {
        transport.snapshot = snapshot("v1", generatedAt = 10)
        sync.syncNow()
        assertEquals("v1", pairing.lastSnapshotVersion)

        sync.syncNow()
        assertEquals("v1", transport.lastKnownVersion)

        transport.snapshot = PulledSnapshot(
            SnapshotDto(protocolVersion = SNAPSHOT_MAX_VERSION + 1, generatedAt = 20, sections = emptyList(), memoUpdates = emptyList()),
            "v2",
        )
        val status = sync.syncNow()
        assertTrue(status is SyncStatus.Failed && status.message.contains("Atualize a Caderneta"))
        // Não aplicou nem guardou a versão: quando o app for atualizado, baixa de novo.
        assertEquals("v1", pairing.lastSnapshotVersion)
    }

    @Test
    fun `sem rede ou no limite de pedidos não é erro mas pareamento desfeito é`() = runTest {
        newMemo()
        transport.failNextWith = TransportUnavailableException(IOException("sem rede"))
        assertEquals(SyncStatus.Unreachable, sync.syncNow())

        transport.failNextWith = RelayHttpException(429, "rate_limited")
        assertEquals(SyncStatus.Unreachable, sync.syncNow())

        transport.failNextWith = RelayHttpException(403, "forbidden")
        val status = sync.syncNow()
        assertTrue(status is SyncStatus.Failed && status.message.contains("desfez o pareamento"))

        // Nada se perdeu: a fita continua pendente.
        assertEquals(1, memos.pendingCountNow())
    }

    @Test
    fun `texto compartilhado sobe como post-it e sai do celular`() = runTest {
        shares.enqueueText("  https://exemplo.com/artigo  ", sectionId = "S")
        assertEquals(1, shares.pending().size)

        sync.syncNow()
        val sent = transport.shares.single()
        assertEquals("note", sent.kind)
        assertEquals("https://exemplo.com/artigo", sent.text)
        assertEquals("S", sent.sectionId)
        assertNull(sent.imageKey)
        assertTrue(shares.pending().isEmpty())
    }

    @Test
    fun `envio que falha fica guardado para a próxima`() = runTest {
        shares.enqueueText("ideia", sectionId = null)
        transport.failNextWith = null
        // A falha vem no primeiro envio (announce): nada sai do celular.
        transport.failNextWith = TransportUnavailableException(IOException("sem rede"))
        assertEquals(SyncStatus.Unreachable, sync.syncNow())
        assertEquals(1, shares.pending().size)
        sync.syncNow()
        assertTrue(shares.pending().isEmpty())
    }

    @Test
    fun `estante guarda as páginas, busca sem acento e baixa as dos cadernos offline`() = runTest {
        db.snapshotSectionDao().replaceAll(
            listOf(com.tatarana.justpencilit.data.SnapshotSection("S", "N", "Física", "Ondas", 0, com.tatarana.justpencilit.data.NotebookColor.BLUE))
        )
        val page = PageDto("P", "N", "S", 0, rev = 1, imageKey = "snapshot/pages/P-1.png", width = 300, height = 400, text = "Ação e reação")
        transport.images[page.imageKey] = byteArrayOf(9, 9, 9)
        transport.snapshot = snapshot("v1", generatedAt = 10) {
            copy(protocolVersion = 2, sections = listOf(SectionDto("S", "N", "Física", "Ondas", 0, "blue")), pages = listOf(page))
        }
        sync.syncNow()

        assertEquals(1, shelf.notebooks().first().single().pageCount)
        assertEquals("P", shelf.search("acao").first().single().id)
        assertTrue(shelf.search("x").first().isEmpty()) // curto demais

        shelf.setPinned("N", true)
        sync.syncNow() // a rodada baixa as páginas que faltam dos cadernos offline
        val stored = db.shelfDao().allPages().single()
        assertTrue(shelf.image(stored)!!.readBytes().contentEquals(byteArrayOf(9, 9, 9)))
    }
}
