package com.tatarana.justpencilit.ui.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tatarana.justpencilit.appContainer
import com.tatarana.justpencilit.data.NotebookColor
import com.tatarana.justpencilit.sync.SYNC_PROTOCOL_VERSION
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.theme.Paper

/**
 * v0: explica como o pareamento vai funcionar. O botão de ler o QR fica
 * desligado até o lado do iPad (servidor local + QR) existir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(onBack: () -> Unit) {
    val pairing = LocalContext.current.appContainer.pairingStore

    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text("iPad", style = MaterialTheme.typography.titleLarge) },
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
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MangaPanel(Modifier.fillMaxWidth(), color = NotebookColor.YELLOW.color, halftone = true) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (pairing.isPaired) "Pareado com ${pairing.peerName ?: "iPad"}" else "Ainda não pareado",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Enquanto isso, tudo que você grava fica guardado aqui, marcado como \"no bolso\".",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            MangaPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Como vai funcionar", style = MaterialTheme.typography.titleLarge)
                    Text("1. No iPad, em Ajustes, o JustPencilIt mostra um QR code.")
                    Text("2. Aqui, você lê o QR uma única vez. Os dois combinam uma chave secreta.")
                    Text(
                        "3. Daí em diante, sempre que o JustPencilIt estiver aberto no iPad na mesma rede " +
                            "Wi-Fi, a caderneta descarrega as fitas e recebe as transcrições de volta."
                    )
                    Text(
                        "Sem nuvem e sem conta: nada passa por servidor nenhum. Cadernos protegidos " +
                            "no iPad não vêm pro celular, a não ser que você libere."
                    )
                }
            }

            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Ler QR code do iPad (em breve)")
            }

            Text(
                "Protocolo de sincronização v$SYNC_PROTOCOL_VERSION",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
