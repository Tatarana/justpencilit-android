package com.tatarana.justpencilit.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tatarana.justpencilit.BuildConfig
import com.tatarana.justpencilit.data.NotebookColor
import com.tatarana.justpencilit.sync.SYNC_PROTOCOL_VERSION
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.theme.Paper

/**
 * "Sobre": versão, e o resumo da privacidade em linguagem simples. O texto
 * completo da política fica em docs/PRIVACY_POLICY.md (é o que vai pra Play
 * Store); o daqui precisa dizer a mesma coisa.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text("Sobre", style = MaterialTheme.typography.titleLarge) },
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
            MangaPanel(Modifier.fillMaxWidth(), color = NotebookColor.BLUE.color, halftone = true) {
                Column(Modifier.padding(16.dp)) {
                    Text("Caderneta do JustPencilIt", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Versão ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · protocolo v$SYNC_PROTOCOL_VERSION" +
                            if (BuildConfig.DEBUG) " · debug" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Section(
                "O que é",
                "O bolso do seu JustPencilIt do iPad. Aqui você grava ideias faladas; " +
                    "o iPad transcreve e guarda. O celular não edita os seus cadernos.",
            )
            Section(
                "Seus dados ficam com você",
                "Sem conta, sem anúncios e sem nenhuma análise de uso. As fitas ficam no " +
                    "armazenamento interno do app e não vão pro backup na nuvem do Android.",
            )
            Section(
                "Quando sai do celular",
                "Só se você parear com um iPad. Aí as fitas vão para o servidor de " +
                    "sincronização cifradas de ponta a ponta: a chave fica só no celular e no " +
                    "iPad, e o servidor guarda e repassa sem conseguir ouvir nem ler nada. Cada " +
                    "fita é apagada do servidor assim que o iPad recebe.",
            )
            Section(
                "Permissões",
                "Microfone, pra gravar. Notificações, pra mostrar que está gravando. Internet, " +
                    "pra sincronizar. A câmera do leitor de QR é do Google Play Services: a " +
                    "Caderneta não pede permissão de câmera nem vê a imagem.",
            )
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    MangaPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
