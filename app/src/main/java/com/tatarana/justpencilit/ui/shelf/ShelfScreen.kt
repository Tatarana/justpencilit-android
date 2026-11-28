package com.tatarana.justpencilit.ui.shelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.tatarana.justpencilit.appContainer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tatarana.justpencilit.data.PageSearchHit
import com.tatarana.justpencilit.data.ShelfNotebook
import com.tatarana.justpencilit.data.normalizeForSearch
import com.tatarana.justpencilit.ui.components.BuddyMood
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.components.PencilBuddy
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper

/**
 * Estante de leitura (fase 2): os cadernos do iPad, só para ler, com busca no
 * texto de todas as páginas — que funciona sem internet, porque o texto vem
 * junto com o snapshot. As imagens das páginas vêm quando você abre (ou antes,
 * nos cadernos guardados offline).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfScreen(
    onBack: () -> Unit,
    onOpenNotebook: (String) -> Unit,
    onOpenPage: (notebookId: String, pageId: String) -> Unit,
    viewModel: ShelfViewModel = viewModel(factory = ShelfViewModel.Factory),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val notebooks by viewModel.notebooks.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text("Estante", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Buscar em todos os cadernos") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            val list = notebooks
            when {
                query.trim().length >= 2 -> SearchResults(query, results, onOpenPage)
                list == null -> Unit
                list.isEmpty() || list.all { it.pageCount == 0 } -> EmptyShelf()
                else -> NotebookList(list.filter { it.pageCount > 0 }, onOpenNotebook, viewModel::setPinned)
            }
        }
    }
}

@Composable
private fun NotebookList(
    notebooks: List<ShelfNotebook>,
    onOpen: (String) -> Unit,
    onPin: (String, Boolean) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(notebooks, key = { it.notebookId }) { notebook ->
            MangaPanel(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(notebook.notebookId) },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // A lombada do caderno, na cor da capa.
                    MangaPanel(Modifier.size(width = 18.dp, height = 56.dp), color = notebook.notebookColor.color, shadow = 0.dp) {}
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(notebook.notebookTitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (notebook.pageCount == 1) "1 página" else "${notebook.pageCount} páginas",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink.copy(alpha = 0.7f),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(checked = notebook.pinned, onCheckedChange = { onPin(notebook.notebookId, it) })
                        Text("Offline", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item {
            Text(
                "\"Offline\" guarda todas as páginas do caderno no celular. Os outros baixam " +
                    "cada página quando você abre. A busca funciona sempre, em todos.",
                style = MaterialTheme.typography.bodySmall,
                color = Ink.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        item { LockToggle() }
    }
}

/** Ligar/desligar a trava da estante (ver [ShelfLock]). */
@Composable
private fun LockToggle() {
    val context = LocalContext.current
    val lock = context.appContainer.shelfLock
    val enabled by lock.enabled.collectAsStateWithLifecycle()
    val available = remember { canLockShelf(context) }

    MangaPanel(Modifier.fillMaxWidth().padding(top = 8.dp), shadow = 2.dp) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Trancar a estante", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (available) "Pede digital, rosto ou senha pra abrir os cadernos. As fitas continuam livres."
                    else "Configure uma digital ou senha no celular pra poder trancar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink.copy(alpha = 0.7f),
                )
            }
            Switch(checked = enabled, onCheckedChange = lock::setEnabled, enabled = available || enabled)
        }
    }
}

@Composable
private fun SearchResults(query: String, hits: List<PageSearchHit>, onOpenPage: (String, String) -> Unit) {
    if (hits.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
            Text("Nada encontrado.", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(hits, key = { it.id }) { hit ->
            MangaPanel(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPage(hit.notebookId, hit.id) },
                shadow = 3.dp,
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "${hit.notebookTitle} › ${hit.sectionTitle} · página ${hit.order + 1}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(snippet(hit.text.orEmpty(), query), style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                }
            }
        }
    }
}

@Composable
private fun EmptyShelf() {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        MangaPanel {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PencilBuddy(mood = BuddyMood.CURIOUS, height = 80.dp)
                Spacer(Modifier.height(8.dp))
                Text("Estante vazia", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Os cadernos do iPad aparecem aqui, só pra ler, depois que o iPad publicar " +
                        "as páginas. Cadernos protegidos no iPad não vêm pro celular.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/**
 * Um trecho do texto em volta da primeira ocorrência, com ela em negrito.
 * A comparação ignora acentos e maiúsculas, como a busca.
 */
internal fun snippet(text: String, query: String, radius: Int = 60): AnnotatedString {
    // Normaliza caractere por caractere para os índices baterem com o original.
    val aligned = text.map { c -> normalizeForSearch(c.toString()).firstOrNull() ?: c }.joinToString("")
    val needle = normalizeForSearch(query.trim())
    val at = if (needle.isEmpty()) -1 else aligned.indexOf(needle)
    if (at < 0) return AnnotatedString(text.take(radius * 2))

    val start = (at - radius).coerceAtLeast(0)
    val end = (at + needle.length + radius).coerceAtMost(text.length)
    return buildAnnotatedString {
        if (start > 0) append("…")
        append(text.substring(start, at))
        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        append(text.substring(at, at + needle.length))
        pop()
        append(text.substring(at + needle.length, end))
        if (end < text.length) append("…")
    }
}
