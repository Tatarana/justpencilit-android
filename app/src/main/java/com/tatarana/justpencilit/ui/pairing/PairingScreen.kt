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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.tatarana.justpencilit.data.NotebookColor
import com.tatarana.justpencilit.sync.PairingInfo
import com.tatarana.justpencilit.sync.SYNC_PROTOCOL_VERSION
import com.tatarana.justpencilit.sync.SyncStatus
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.theme.Paper
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(
    onBack: () -> Unit,
    viewModel: PairingViewModel = viewModel(factory = PairingViewModel.Factory),
) {
    val info by viewModel.info.collectAsStateWithLifecycle()
    val attempt by viewModel.attempt.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()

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
            val current = info
            if (current != null) {
                Paired(current, syncStatus, onSync = viewModel::syncNow, onForget = viewModel::forget)
            } else {
                NotPaired(attempt, onCode = viewModel::submit, onScanFailed = viewModel::scanFailed)
            }

            Text(
                "Protocolo de sincronização v$SYNC_PROTOCOL_VERSION",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun Paired(info: PairingInfo, status: SyncStatus, onSync: () -> Unit, onForget: () -> Unit) {
    var confirmForget by remember { mutableStateOf(false) }

    MangaPanel(Modifier.fillMaxWidth(), color = NotebookColor.GREEN.color, halftone = true) {
        Column(Modifier.padding(16.dp)) {
            Text("Pareado com ${info.peerName ?: "o iPad"}", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Desde ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(info.pairedAt))}, " +
                    "por ${info.relayHost}.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    MangaPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(statusText(status), style = MaterialTheme.typography.bodyLarge)
            Text(
                "As fitas sobem cifradas: o servidor guarda e repassa, mas não consegue ouvir nem ler nada.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    Button(onClick = onSync, enabled = status != SyncStatus.Running, modifier = Modifier.fillMaxWidth()) {
        Text(if (status == SyncStatus.Running) "Sincronizando…" else "Sincronizar agora")
    }
    OutlinedButton(onClick = { confirmForget = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Esquecer este iPad")
    }

    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Esquecer o iPad?") },
            text = {
                Text(
                    "As fitas continuam aqui no celular. Para voltar a sincronizar, " +
                        "é só ler o QR do iPad de novo."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmForget = false; onForget() }) { Text("Esquecer") }
            },
            dismissButton = {
                TextButton(onClick = { confirmForget = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun NotPaired(attempt: PairingAttempt, onCode: (String) -> Unit, onScanFailed: (String) -> Unit) {
    val context = LocalContext.current
    var showPaste by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    val checking = attempt == PairingAttempt.Checking

    MangaPanel(Modifier.fillMaxWidth(), color = NotebookColor.YELLOW.color, halftone = true) {
        Column(Modifier.padding(16.dp)) {
            Text("Ainda não pareado", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Enquanto isso, tudo que você grava fica guardado aqui, marcado como \"no bolso\".",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    MangaPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Como funciona", style = MaterialTheme.typography.titleLarge)
            Text("1. No iPad, em Ajustes, o JustPencilIt mostra um QR code.")
            Text("2. Aqui, você lê o QR uma única vez. Os dois passam a dividir uma chave secreta.")
            Text(
                "3. Daí em diante as fitas vão pro iPad e as transcrições voltam, de qualquer " +
                    "lugar com internet — não precisa estar na mesma rede."
            )
            Text(
                "Tudo passa cifrado por um servidor intermediário, que não tem a chave: ele " +
                    "guarda e repassa, mas não consegue ler nada."
            )
        }
    }

    Button(
        onClick = {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
            GmsBarcodeScanning.getClient(context, options).startScan()
                .addOnSuccessListener { barcode -> barcode.rawValue?.let(onCode) }
                .addOnFailureListener { onScanFailed("Não deu pra abrir o leitor de QR. Tente colar o código.") }
        },
        enabled = !checking,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (checking) "Conferindo com o servidor…" else "Ler QR code do iPad")
    }

    if (showPaste) {
        OutlinedTextField(
            value = pasted,
            onValueChange = { pasted = it },
            label = { Text("Código de pareamento") },
            placeholder = { Text("justpencilit://pair?…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = { onCode(pasted) },
            enabled = !checking && pasted.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Parear com este código") }
    } else {
        TextButton(onClick = { showPaste = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Sem câmera? Colar o código")
        }
    }

    if (attempt is PairingAttempt.Error) {
        Text(attempt.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun statusText(status: SyncStatus): String = when (status) {
    SyncStatus.Idle -> "Pronto pra sincronizar."
    SyncStatus.Running -> "Sincronizando…"
    SyncStatus.Unreachable -> "Sem conexão agora. As fitas esperam aqui e sobem na próxima vez."
    is SyncStatus.Done -> "Última sincronização às " +
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(status.at)) +
        if (status.pushed > 0) " — ${status.pushed} fita(s) enviada(s)." else "."
    is SyncStatus.Failed -> status.message
}
