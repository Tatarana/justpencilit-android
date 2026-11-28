package com.tatarana.justpencilit

import android.app.Application
import android.content.Context
import com.tatarana.justpencilit.audio.MemoRecorder
import com.tatarana.justpencilit.data.AppDatabase
import com.tatarana.justpencilit.data.AudioStore
import com.tatarana.justpencilit.data.MemoRepository
import com.tatarana.justpencilit.data.PageImageStore
import com.tatarana.justpencilit.data.ShareRepository
import com.tatarana.justpencilit.data.ShelfRepository
import com.tatarana.justpencilit.sync.PairingStore
import com.tatarana.justpencilit.sync.SyncManager
import com.tatarana.justpencilit.sync.SyncScheduler
import com.tatarana.justpencilit.sync.relay.RelaySyncTransport
import com.tatarana.justpencilit.ui.shelf.ShelfLock
import com.tatarana.justpencilit.widget.RecordWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class JustPencilItApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (container.pairingStore.isPaired) container.syncScheduler.schedulePeriodic()
        // O widget acompanha a contagem de fitas que esperam pra ir pro iPad.
        container.appScope.launch {
            container.memoRepository.pendingCount().distinctUntilChanged().collect { count ->
                RecordWidgetProvider.refresh(this@JustPencilItApp, count)
            }
        }
    }
}

/**
 * Injeção de dependência manual: com um punhado de objetos, um container
 * simples é mais fácil de ler (e de depurar) do que Hilt/Koin. Se crescer
 * muito, aí vale trocar.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Escopo que vive o processo todo — gravação e sincronização não podem
     *  morrer só porque uma tela saiu de cena. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database = AppDatabase.build(appContext)
    val audioStore = AudioStore(appContext)
    val pairingStore = PairingStore(appContext)
    val syncScheduler = SyncScheduler(appContext)
    val memoRepository = MemoRepository(
        memoDao = database.audioMemoDao(),
        sectionDao = database.snapshotSectionDao(),
        audioStore = audioStore,
        // Mudou algo que precisa subir: agenda uma rodada assim que houver rede.
        onLocalChange = { if (pairingStore.isPaired) syncScheduler.requestSoon() },
    )
    val recorder = MemoRecorder(appContext, memoRepository, audioStore, appScope)
    val shelfLock = ShelfLock(appContext)

    // Pelo relay na Cloudflare — ver docs/SYNC_PROTOCOL.md.
    private val transport = RelaySyncTransport(pairingStore)
    val shelfRepository = ShelfRepository(database.shelfDao(), PageImageStore(appContext), transport)
    val shareRepository = ShareRepository(appContext, database.shareDao()) {
        if (pairingStore.isPaired) syncScheduler.requestSoon()
    }
    val syncManager = SyncManager(memoRepository, transport, audioStore, pairingStore, shelfRepository, shareRepository)
}

val Context.appContainer: AppContainer
    get() = (applicationContext as JustPencilItApp).container
