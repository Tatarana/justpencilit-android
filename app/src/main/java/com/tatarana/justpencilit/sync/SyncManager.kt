package com.tatarana.justpencilit.sync

import android.os.Build
import android.util.Log
import com.tatarana.justpencilit.data.AudioStore
import com.tatarana.justpencilit.data.MemoRepository
import com.tatarana.justpencilit.data.SyncState
import com.tatarana.justpencilit.sync.relay.RelayHttpException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Running : SyncStatus
    data object Unreachable : SyncStatus
    data class Done(val pushed: Int, val at: Long) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

/**
 * Orquestra uma rodada de sincronização: 1) descarrega a caixa de entrada
 * no iPad, 2) puxa o snapshot e aplica. Toda a lógica fica aqui; o
 * [SyncTransport] só carrega bytes.
 */
class SyncManager(
    private val repository: MemoRepository,
    private val transport: SyncTransport,
    private val audioStore: AudioStore,
    private val pairing: PairingStore,
) {
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    suspend fun syncNow() {
        if (_status.value == SyncStatus.Running) return
        if (!transport.isReachable()) {
            _status.value = SyncStatus.Unreachable
            return
        }
        _status.value = SyncStatus.Running
        try {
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

            transport.pullSnapshot(pairing.lastSnapshotAt)?.let { snapshot ->
                repository.applySnapshot(snapshot)
                pairing.lastSnapshotAt = snapshot.generatedAt
            }
            _status.value = SyncStatus.Done(pushed = pending.size, at = System.currentTimeMillis())
        } catch (e: TransportUnavailableException) {
            // Sem internet ou relay fora do ar: nada de errado, tenta na próxima.
            _status.value = SyncStatus.Unreachable
        } catch (e: RelayHttpException) {
            Log.w("SyncManager", "Relay recusou", e)
            _status.value = SyncStatus.Failed(
                if (e.isPairingRevoked) "O iPad desfez o pareamento. Leia o QR de novo." else "O servidor recusou (${e.status})."
            )
        } catch (e: Exception) {
            Log.w("SyncManager", "Sincronização falhou", e)
            _status.value = SyncStatus.Failed(e.message ?: "Erro desconhecido")
        }
    }
}
