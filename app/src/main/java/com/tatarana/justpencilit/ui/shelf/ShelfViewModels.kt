package com.tatarana.justpencilit.ui.shelf

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.tatarana.justpencilit.JustPencilItApp
import com.tatarana.justpencilit.data.PageSearchHit
import com.tatarana.justpencilit.data.ShelfNotebook
import com.tatarana.justpencilit.data.ShelfRepository
import com.tatarana.justpencilit.data.SnapshotPage
import com.tatarana.justpencilit.data.SnapshotSection
import com.tatarana.justpencilit.data.MemoRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A estante: cadernos recebidos do iPad e a busca no texto das páginas. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ShelfViewModel(private val shelf: ShelfRepository) : ViewModel() {
    val query = MutableStateFlow("")

    val notebooks: StateFlow<List<ShelfNotebook>?> = shelf.notebooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val results: StateFlow<List<PageSearchHit>> = query
        .debounce(200)
        .flatMapLatest { shelf.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setPinned(notebookId: String, pinned: Boolean) {
        viewModelScope.launch { shelf.setPinned(notebookId, pinned) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                ShelfViewModel((this[APPLICATION_KEY] as JustPencilItApp).container.shelfRepository)
            }
        }
    }
}

/** Uma seção com as páginas dela, na ordem do iPad. */
data class SectionPages(val section: SnapshotSection, val pages: List<SnapshotPage>)

/** Um caderno aberto: as páginas por seção, e o leitor de página. */
class NotebookViewModel(
    savedStateHandle: SavedStateHandle,
    val shelf: ShelfRepository,
    memos: MemoRepository,
) : ViewModel() {
    val notebookId: String = checkNotNull(savedStateHandle[ARG_NOTEBOOK_ID])

    val title: StateFlow<String> = shelf.notebooks()
        .map { list -> list.firstOrNull { it.notebookId == notebookId }?.notebookTitle ?: "" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** Todas as páginas do caderno, em ordem (seção, depois página). */
    val pages: StateFlow<List<SnapshotPage>?> = shelf.pages(notebookId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val sections: StateFlow<List<SectionPages>> = combine(memos.sections(), shelf.pages(notebookId)) { sections, pages ->
        val bySection = pages.groupBy { it.sectionId }
        sections.filter { it.notebookId == notebookId }
            .sortedBy { it.order }
            .map { SectionPages(it, bySection[it.id].orEmpty()) }
            .filter { it.pages.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sectionTitles: StateFlow<Map<String, String>> = memos.sections()
        .map { list -> list.associate { it.id to it.title } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    companion object {
        const val ARG_NOTEBOOK_ID = "notebookId"
        const val ARG_PAGE_ID = "pageId"

        val Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as JustPencilItApp).container
                NotebookViewModel(createSavedStateHandle(), c.shelfRepository, c.memoRepository)
            }
        }
    }
}
