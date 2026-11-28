package com.tatarana.justpencilit.ui.shelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tatarana.justpencilit.data.SnapshotPage
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.theme.Paper

/** Um caderno da estante: as páginas em miniatura, por seção. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookScreen(
    onBack: () -> Unit,
    onOpenPage: (String) -> Unit,
    viewModel: NotebookViewModel = viewModel(factory = NotebookViewModel.Factory),
) {
    val title by viewModel.title.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            for (group in sections) {
                item(key = "header-${group.section.id}", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        group.section.title,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(group.pages, key = { it.id }) { page ->
                    MangaPanel(
                        Modifier
                            .padding(6.dp)
                            .clickable { onOpenPage(page.id) },
                        shadow = 3.dp,
                    ) {
                        PageImage(page, viewModel.shelf, maxSide = 400, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** Leitor: uma página por vez, deslizando para os lados; pinça ou toque duplo para ampliar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageViewerScreen(
    startPageId: String,
    onBack: () -> Unit,
    viewModel: NotebookViewModel = viewModel(factory = NotebookViewModel.Factory),
) {
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    val sectionTitles by viewModel.sectionTitles.collectAsStateWithLifecycle()
    val list = pages ?: return
    if (list.isEmpty()) {
        // O caderno sumiu da estante (apagado ou protegido no iPad) com o leitor aberto.
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val start = list.indexOfFirst { it.id == startPageId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { list.size }
    var zoomed by remember { mutableStateOf(false) }
    val current = list.getOrNull(pager.currentPage)

    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        current?.let { "${sectionTitles[it.sectionId] ?: ""} · ${pager.currentPage + 1} de ${list.size}" } ?: "",
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
            )
        },
    ) { padding ->
        HorizontalPager(
            state = pager,
            // Com a página ampliada, arrastar move a página em vez de trocar.
            userScrollEnabled = !zoomed,
            key = { list[it].id },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) { index ->
            ZoomablePage(list[index], viewModel, onZoomChange = { zoomed = it })
        }
    }
}

@Composable
private fun ZoomablePage(page: SnapshotPage, viewModel: NotebookViewModel, onZoomChange: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
        onZoomChange(scale > 1f)
    }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(page.id) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    offset = Offset.Zero
                    onZoomChange(scale > 1f)
                })
            }
            .transformable(transform),
        contentAlignment = Alignment.Center,
    ) {
        PageImage(
            page,
            viewModel.shelf,
            maxSide = 2048,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
