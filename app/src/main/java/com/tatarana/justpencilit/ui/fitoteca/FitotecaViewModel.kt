package com.tatarana.justpencilit.ui.fitoteca

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tatarana.justpencilit.JustPencilItApp
import com.tatarana.justpencilit.audio.MemoRecorder
import com.tatarana.justpencilit.data.AudioMemo
import com.tatarana.justpencilit.data.MemoRepository
import com.tatarana.justpencilit.data.ShareRepository
import com.tatarana.justpencilit.sync.PairingStore
import com.tatarana.justpencilit.sync.SyncManager
import com.tatarana.justpencilit.sync.SyncScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FitotecaViewModel(
    private val repository: MemoRepository,
    private val recorder: MemoRecorder,
    private val syncManager: SyncManager,
    pairing: PairingStore,
    shares: ShareRepository,
    private val scheduler: SyncScheduler,
) : ViewModel() {

    val memos: StateFlow<List<AudioMemo>> = repository.memos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingCount: StateFlow<Int> = repository.pendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val recording: StateFlow<MemoRecorder.State> = recorder.state

    val pendingShares: StateFlow<Int> = shares.pendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val isPaired: StateFlow<Boolean> = pairing.info
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, pairing.isPaired)

    fun startRecording(): Boolean = recorder.start()

    fun stopAndSave(onSaved: (AudioMemo?) -> Unit) = recorder.stopAndSave(onSaved)

    fun discardRecording() = recorder.cancel()

    /** Toda vez que a fitoteca aparece, sincroniza pelo relay (não faz nada se não houver iPad pareado). */
    fun syncInBackground() {
        viewModelScope.launch {
            syncManager.syncNow()
            scheduler.followUpIfWaiting(repository)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as JustPencilItApp).container
                FitotecaViewModel(c.memoRepository, c.recorder, c.syncManager, c.pairingStore, c.shareRepository, c.syncScheduler)
            }
        }
    }
}
