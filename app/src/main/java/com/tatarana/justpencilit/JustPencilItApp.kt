package com.tatarana.justpencilit

import android.app.Application
import android.content.Context
import com.tatarana.justpencilit.audio.MemoRecorder
import com.tatarana.justpencilit.data.AppDatabase
import com.tatarana.justpencilit.data.AudioStore
import com.tatarana.justpencilit.data.MemoRepository
import com.tatarana.justpencilit.sync.PairingStore
import com.tatarana.justpencilit.sync.SyncManager
import com.tatarana.justpencilit.sync.relay.RelaySyncTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class JustPencilItApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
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
    val memoRepository = MemoRepository(
        memoDao = database.audioMemoDao(),
        sectionDao = database.snapshotSectionDao(),
        audioStore = audioStore,
    )
    val recorder = MemoRecorder(appContext, memoRepository, audioStore, appScope)
    val pairingStore = PairingStore(appContext)

    // Pelo relay na Cloudflare — ver docs/SYNC_PROTOCOL.md.
    val syncManager = SyncManager(memoRepository, RelaySyncTransport(pairingStore), audioStore, pairingStore)
}

val Context.appContainer: AppContainer
    get() = (applicationContext as JustPencilItApp).container
