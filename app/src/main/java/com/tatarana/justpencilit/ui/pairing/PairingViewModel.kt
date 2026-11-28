package com.tatarana.justpencilit.ui.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tatarana.justpencilit.BuildConfig
import com.tatarana.justpencilit.JustPencilItApp
import com.tatarana.justpencilit.sync.PairingInfo
import com.tatarana.justpencilit.sync.PairingStore
import com.tatarana.justpencilit.sync.SyncManager
import com.tatarana.justpencilit.sync.SyncScheduler
import com.tatarana.justpencilit.sync.SyncStatus
import com.tatarana.justpencilit.sync.TransportUnavailableException
import com.tatarana.justpencilit.sync.relay.PairingCode
import com.tatarana.justpencilit.sync.relay.RelayClient
import com.tatarana.justpencilit.sync.relay.RelayCrypto
import com.tatarana.justpencilit.sync.relay.RelayHttpException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface PairingAttempt {
    data object Idle : PairingAttempt
    data object Checking : PairingAttempt
    data class Error(val message: String) : PairingAttempt
}

class PairingViewModel(
    private val pairing: PairingStore,
    private val syncManager: SyncManager,
    private val scheduler: SyncScheduler,
) : ViewModel() {

    val info: StateFlow<PairingInfo?> = pairing.info
    val syncStatus: StateFlow<SyncStatus> = syncManager.status

    private val _attempt = MutableStateFlow<PairingAttempt>(PairingAttempt.Idle)
    val attempt: StateFlow<PairingAttempt> = _attempt.asStateFlow()

    /** Recebe o texto do QR (ou colado à mão), confere com o relay e guarda. */
    fun submit(text: String) {
        if (_attempt.value == PairingAttempt.Checking) return
        val code = try {
            PairingCode.parse(text, allowLocalHttp = BuildConfig.DEBUG)
        } catch (e: IllegalArgumentException) {
            _attempt.value = PairingAttempt.Error(e.message ?: "Código inválido.")
            return
        }
        _attempt.value = PairingAttempt.Checking
        viewModelScope.launch {
            _attempt.value = try {
                // Conferir antes de guardar: um QR velho (de uma caixa que o iPad
                // já apagou) falha aqui, e não na primeira sincronização.
                val token = RelayCrypto.deriveKeys(code.masterKey, code.mailboxId).token
                RelayClient(code.relayUrl, code.mailboxId, token).checkAccess()
                pairing.save(code)
                scheduler.schedulePeriodic()
                syncManager.syncNow()
                PairingAttempt.Idle
            } catch (e: TransportUnavailableException) {
                PairingAttempt.Error("Não deu pra falar com o servidor. Confira a internet e tente de novo.")
            } catch (e: RelayHttpException) {
                PairingAttempt.Error(
                    if (e.isRateLimited) "O servidor está ocupado. Tente de novo em um minuto."
                    else if (e.isPairingRevoked) "Esse código não vale mais. Gere um novo no iPad."
                    else "O servidor recusou o pareamento (${e.status})."
                )
            }
        }
    }

    fun scanFailed(message: String) {
        _attempt.value = PairingAttempt.Error(message)
    }

    fun syncNow() {
        viewModelScope.launch { syncManager.syncNow() }
    }

    fun forget() {
        pairing.clear()
        scheduler.cancelAll()
        _attempt.value = PairingAttempt.Idle
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as JustPencilItApp).container
                PairingViewModel(c.pairingStore, c.syncManager, c.syncScheduler)
            }
        }
    }
}
