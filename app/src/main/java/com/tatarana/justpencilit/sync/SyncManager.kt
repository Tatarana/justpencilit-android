package com.tatarana.justpencilit.sync

import android.os.Build
import android.util.Log
import com.tatarana.justpencilit.data.AudioStore
import com.tatarana.justpencilit.data.MemoRepository
import com.tatarana.justpencilit.data.ShareRepository
import com.tatarana.justpencilit.data.ShelfRepository
import com.tatarana.justpencilit.sync.relay.RelaySyncTransport
import com.tatarana.justpencilit.data.SyncState
import com.tatarana.justpencilit.sync.relay.RelayHttpException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Running : SyncStatus
    data object Unreachable : SyncStatus
    data class Done(val pushed: Int, val at: Long) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

/**
 * Orquestra uma rodada de sincronização: 1) descarrega a caixa de entrada
 * no iPad (fitas novas, edições e exclusões), 2) puxa o snapshot e aplica. Toda a lógica fica aqui; o
 * [SyncTransport] só carrega bytes.
 */
class SyncManager(
    private val repository: MemoRepository,
    private val transport: SyncTransport,
    private val audioStore: AudioStore,
    private val pairing: PairingStore,
    private val shelf: ShelfRepository,
    private val shares: ShareRepository,
) {
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    /** A tela e o WorkManager podem pedir ao mesmo tempo: só uma rodada por vez. */
    private val mutex = Mutex()

    /** Devolve como terminou (ou o status atual, se já havia uma rodada em andamento). */
    suspend fun syncNow(): SyncStatus {
        if (!mutex.tryLock()) return _status.value
        try {
            if (!transport.isReachable()) {
                _status.value = SyncStatus.Unreachable
                return _status.value
            }
            _status.value = SyncStatus.Running
            _status.value = runRound()
            return _status.value
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun runRound(): SyncStatus = try {
        if (!pairing.announced) {
            transport.announce(DeviceInfoDto(deviceId = pairing.deviceId, deviceName = Build.MODEL))
            pairing.announced = true
        }
        val pending = repository.pendingUploads()
        if (pending.isNotEmpty()) {
            val manifest = InboxManifest(
                deviceId = pairing.deviceId,
                deviceName = Build.MODEL,
                sentAt = System.currentTimeMillis(),
                items = pending.map { it.toInboxItem() },
            )
            val files = pending
                .filter { it.syncState == SyncState.LOCAL_ONLY }
                .associate { it.audioFileName to audioStore.file(it.audioFileName) }
            transport.pushInbox(manifest, files)
            pending.forEach { repository.markSynced(it) }
        }
        pushShares()
        pullAndApply()
            ?: run {
                // Cadernos guardados offline: baixa as páginas que faltam.
                shelf.prefetchPinned()
                SyncStatus.Done(pushed = pending.size, at = System.currentTimeMillis())
            }
    } catch (e: TransportUnavailableException) {
        // Sem internet ou relay fora do ar: nada de errado, tenta na próxima.
        SyncStatus.Unreachable
    } catch (e: RelayHttpException) {
        if (e.isRateLimited) {
            SyncStatus.Unreachable // limite de pedidos: o WorkManager tenta de novo, com espera
        } else {
            Log.w("SyncManager", "Relay recusou", e)
            SyncStatus.Failed(
                if (e.isPairingRevoked) "O iPad desfez o pareamento. Leia o QR de novo." else "O servidor recusou (${e.status})."
            )
        }
    } catch (e: Exception) {
        Log.w("SyncManager", "Sincronização falhou", e)
        SyncStatus.Failed(e.message ?: "Erro desconhecido")
    }

    /** Fase 3: o que foi compartilhado de outros apps. Cada um sai daqui depois de subir. */
    private suspend fun pushShares() {
        for (item in shares.pending()) {
            val dto = ShareItemDto(
                kind = item.kind,
                id = item.id,
                createdAt = item.createdAt,
                deviceId = pairing.deviceId,
                deviceName = Build.MODEL,
                text = item.text,
                imageKey = item.imageFileName?.let { RelaySyncTransport.shareImageKey(item.id) },
                width = item.width.takeIf { it > 0 },
                height = item.height.takeIf { it > 0 },
                sectionId = item.sectionId,
            )
            transport.pushShare(dto, shares.imageFile(item))
            shares.markSent(item)
        }
    }

    /** `null` se correu bem; senão, o status de erro. */
    private suspend fun pullAndApply(): SyncStatus? {
        val pulled = transport.pullSnapshot(pairing.lastSnapshotVersion) ?: return null // nada novo
        if (pulled.snapshot.protocolVersion > SNAPSHOT_MAX_VERSION) {
            return SyncStatus.Failed("O iPad está com uma versão mais nova do JustPencilIt. Atualize a Caderneta.")
        }
        if (pulled.snapshot.generatedAt > (pairing.lastSnapshotAt ?: Long.MIN_VALUE)) {
            repository.applySnapshot(pulled.snapshot)
            shelf.applyPages(pulled.snapshot.pages)
            pairing.lastSnapshotAt = pulled.snapshot.generatedAt
        }
        // Só depois de aplicar: se algo falhar no meio, a próxima rodada baixa de novo.
        pairing.lastSnapshotVersion = pulled.version
        return null
    }
}
