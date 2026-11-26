# JustPencilIt — Caderneta (Android)

O complemento de bolso do [JustPencilIt para iPad](https://github.com/Tatarana/Justpencilit).
**O iPad é a escrivaninha, onde se escreve. O celular é a caderneta:**
**captura** ideias na rua e **consulta** o que já está no iPad. De propósito,
ele não tenta ser um editor menor.

## O que o v0 faz

- **Fitoteca de bolso.** Grava ideias faladas e mostra as fitas no mesmo
  estilo mangá do iPad.
  - Abre já gravando, com a fita girando e um VU-meter que reage à voz.
  - Continua gravando com a tela apagada (serviço em primeiro plano de microfone).
  - O áudio sai em AAC mono 44,1 kHz `.m4a`, o mesmo formato do iPad.
- **Gravar de qualquer lugar.** Há um bloco **"Gravar ideia"** nas
  Configurações rápidas e um atalho ao segurar o ícone do app.
- **Detalhe da fita.** Tocar, renomear, etiquetar com uma seção do iPad
  (quando houver snapshot) e apagar.
- **Status de cada fita.** Um selo mostra se a fita está "⏳ no bolso", "✓ no
  iPad" ou "✓ transcrita". A transcrição é feita **pelo iPad** e volta pela sincronização.
- **Base da sincronização.** O protocolo está definido (`sync/` e
  [`docs/SYNC_PROTOCOL.md`](docs/SYNC_PROTOCOL.md)), assim como o
  `SyncManager`, que envia a caixa de entrada e aplica o snapshot. O
  **transporte ainda é um stub** (`NoopSyncTransport`), porque o lado do iPad
  (servidor local e QR) ainda não existe. Por isso tudo fica marcado como
  pendente, que é o comportamento certo quando não há iPad por perto.

## Roadmap

| Fase | Entrega |
|---|---|
| **1. MVP** | Lado do iPad: servidor local, QR de pareamento, caixa de entrada. Aqui: `LanSyncTransport` e leitor de QR |
| **2. Leitura** | Estante só de leitura: páginas renderizadas pelo iPad, busca offline e biometria |
| **3. Ponte** | Foto vira página (scanner ML Kit), compartilhar de outros apps vira post-it no iPad |

## Stack

Kotlin 2.0, Jetpack Compose (Material 3), Room, kotlinx.serialization,
Navigation Compose. Android 10+ (minSdk 29), target 35. DI manual em `AppContainer`.

```
app/src/main/java/com/tatarana/justpencilit/
├── audio/      gravação (MemoRecorder + RecordingService) e player
├── data/       Room: fitas e seções do snapshot, repositório, AudioStore
├── sync/       protocolo, transporte (stub), SyncManager, pareamento
├── tile/       bloco "Gravar ideia" das Configurações rápidas
└── ui/         tema mangá, componentes (painel, fita, rádio), telas
```

## Rodando

Requer **Android Studio Ladybug (2024.2) ou mais novo**, com JDK 17+ e SDK 35.
Abra a pasta no Android Studio e rode o módulo `app`. Pela linha de comando:

```
./gradlew :app:assembleDebug
```

## Pendências conhecidas

- **Fonte:** a Noteworthy do iPad é da Apple, então por enquanto usamos a
  cursiva do sistema. A ideia é trocar por uma fonte OFL (Kalam ou Patrick Hand) em `res/font`.
- **Ícone:** o lápis vetorial é provisório. Falta exportar o AppIcon do iPad.
- **Mascote, widget e lápides:** ainda não há mascote animado nem widget de
  tela inicial (Glance). Também faltam as lápides de exclusão no protocolo.
