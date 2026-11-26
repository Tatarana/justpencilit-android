package com.tatarana.justpencilit.ui.memo

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tatarana.justpencilit.JustPencilItApp
import com.tatarana.justpencilit.data.AudioMemo
import com.tatarana.justpencilit.data.AudioStore
import com.tatarana.justpencilit.data.MemoRepository
import com.tatarana.justpencilit.data.SnapshotSection
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class MemoDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: MemoRepository,
    private val audioStore: AudioStore,
) : ViewModel() {
    private val memoId: String = checkNotNull(savedStateHandle[ARG_MEMO_ID])

    val memo: StateFlow<AudioMemo?> = repository.memo(memoId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sections: StateFlow<List<SnapshotSection>> = repository.sections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun audioFile(memo: AudioMemo): File = audioStore.file(memo.audioFileName)

    fun rename(title: String) {
        viewModelScope.launch { repository.rename(memoId, title) }
    }

    fun tag(sectionId: String?) {
        viewModelScope.launch { repository.tag(memoId, sectionId) }
    }

    fun delete(onDeleted: () -> Unit) {
        val current = memo.value ?: return
        viewModelScope.launch {
            repository.delete(current)
            onDeleted()
        }
    }

    companion object {
        const val ARG_MEMO_ID = "memoId"

        val Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as JustPencilItApp).container
                MemoDetailViewModel(createSavedStateHandle(), c.memoRepository, c.audioStore)
            }
        }
    }
}
