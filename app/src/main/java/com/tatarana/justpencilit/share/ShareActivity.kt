package com.tatarana.justpencilit.share

import android.content.Intent
import android.graphics.Color
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import com.tatarana.justpencilit.appContainer
import com.tatarana.justpencilit.data.SnapshotSection
import com.tatarana.justpencilit.ui.components.BuddyMood
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.components.PencilBuddy
import com.tatarana.justpencilit.ui.theme.JustPencilItTheme
import com.tatarana.justpencilit.ui.theme.Paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fase 3: "Compartilhar → Caderneta" em qualquer app. Um texto ou link vira
 * um post-it e uma foto vira uma página, os dois no iPad. Aqui só se confere,
 * escolhe a seção (opcional) e manda; o envio é na próxima sincronização.
 */
class ShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Barras claras com ícones escuros, como a tela principal: o papel é claro.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        val shared = parse(intent)
        if (shared == null) {
            Toast.makeText(this, "Não deu pra ler o que foi compartilhado.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        setContent {
            JustPencilItTheme {
                ShareSheet(shared, onDone = ::finish)
            }
        }
    }

    private fun parse(intent: Intent?): Shared? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val text = listOfNotNull(
            intent.getStringExtra(Intent.EXTRA_SUBJECT),
            intent.getStringExtra(Intent.EXTRA_TEXT),
        ).distinct().joinToString("\n").ifBlank { null }
        val image = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        return when {
            image != null && intent.type?.startsWith("image/") == true -> Shared.Photo(image, text)
            text != null -> Shared.Note(text)
            else -> null
        }
    }
}

sealed interface Shared {
    data class Note(val text: String) : Shared
    data class Photo(val uri: Uri, val caption: String?) : Shared
}

@Composable
private fun ShareSheet(shared: Shared, onDone: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val container = context.appContainer
    val sections by container.memoRepository.sections().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf((shared as? Shared.Note)?.text ?: (shared as? Shared.Photo)?.caption.orEmpty()) }
    var section by remember { mutableStateOf<SnapshotSection?>(null) }
    var sending by remember { mutableStateOf(false) }

    Surface(color = Paper, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                // Android 15 desenha o app até a borda: sem isto, o conteúdo
                // fica por baixo da barra de status e do teclado.
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row {
                PencilBuddy(mood = BuddyMood.CURIOUS, height = 64.dp)
                Spacer(Modifier.padding(6.dp))
                Column {
                    Text("Mandar pro iPad", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (shared is Shared.Photo) "Vira uma página nova no iPad." else "Vira um post-it no iPad.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (shared is Shared.Photo) PhotoPreview(shared.uri)

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(if (shared is Shared.Photo) "Legenda (opcional)" else "Texto") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp),
            )

            SectionPicker(sections, section, onPick = { section = it })

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDone, enabled = !sending) { Text("Cancelar") }
                Button(
                    enabled = !sending && (shared is Shared.Photo || text.isNotBlank()),
                    onClick = {
                        sending = true
                        scope.launch {
                            val ok = when (shared) {
                                is Shared.Note -> {
                                    container.shareRepository.enqueueText(text, section?.id)
                                    true
                                }
                                is Shared.Photo -> container.shareRepository.enqueueImage(shared.uri, text, section?.id)
                            }
                            Toast.makeText(
                                context,
                                if (!ok) "Não deu pra abrir essa imagem."
                                else if (container.pairingStore.isPaired) "Vai pro iPad na próxima sincronização."
                                else "Guardado. Vai pro iPad quando você parear.",
                                Toast.LENGTH_SHORT,
                            ).show()
                            onDone()
                        }
                    },
                ) { Text("Mandar") }
            }
        }
    }
}

@Composable
private fun PhotoPreview(uri: Uri) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                }?.asImageBitmap()
            }.getOrNull()
        }
    }
    bitmap?.let {
        MangaPanel(Modifier.fillMaxWidth()) {
            Image(it, contentDescription = "Foto compartilhada", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp))
        }
    }
}

@Composable
private fun SectionPicker(sections: List<SnapshotSection>, selected: SnapshotSection?, onPick: (SnapshotSection?) -> Unit) {
    if (sections.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Column {
        TextButton(onClick = { open = true }) {
            Text(selected?.let { "Seção: ${it.displayName}" } ?: "Escolher uma seção do iPad (opcional)")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Nenhuma (caixa de entrada do iPad)") }, onClick = { onPick(null); open = false })
            sections.forEach { s ->
                DropdownMenuItem(text = { Text(s.displayName) }, onClick = { onPick(s); open = false })
            }
        }
    }
}
