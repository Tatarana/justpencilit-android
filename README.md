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
  Configurações rápidas, um atalho ao segurar o ícone do app e um **widget**
  na tela inicial, que mostra quantas fitas ainda esperam pra ir pro iPad.
- **Detalhe da fita.** Tocar, renomear, etiquetar com uma seção do iPad
  (quando houver snapshot) e apagar.
- **Status de cada fita.** Um selo mostra se a fita está "⏳ no bolso", "✓ no
  iPad" ou "✓ transcrita". A transcrição é feita **pelo iPad** e volta pela sincronização.
- **Sincronização pelo relay.** O celular conversa com o iPad de qualquer rede,
  através do [justpencilit-relay](../justpencilit-relay) na Cloudflare. Tudo
  sobe **cifrado de ponta a ponta** (`sync/relay/`), e a chave fica no Android
  Keystore. O pareamento é pelo QR do iPad (leitor do Play Services, sem
  permissão de câmera) ou colando o código. O protocolo está em
  [`docs/SYNC_PROTOCOL.md`](docs/SYNC_PROTOCOL.md). Sincroniza também em
  segundo plano (WorkManager), e apagar uma fita aqui apaga no iPad, e vice-versa.

- **Mandar pro iPad (fase 3).** Em qualquer app, Compartilhar → Mandar pro
  iPad: um texto ou link vira post-it e uma foto vira página (sem os
  metadados de localização). Dá para escolher a seção.
- **Mascote.** O lapizinho do iPad espia do canto da fitoteca: escuta enquanto
  você grava, comemora cada fita guardada e solta uma frase quando é tocado.
- **Estante de leitura (fase 2).** Os cadernos do iPad, só para ler: páginas
  por seção, leitor com zoom e busca no texto de todas as páginas, que funciona
  sem internet. Cada caderno pode ser marcado como "Offline", e a estante pode ser trancada
  com digital, rosto ou senha do celular. Aparece quando o
  iPad publicar as páginas; até lá, o simulador do iPad publica 4 de teste.

## Testar sem iPad

O repositório **justpencilit-relay** tem um simulador do iPad. Com o
emulador Android aberto:

1. No relay: `npm run dev` (servidor local) e, em outro terminal,
   `npm run ipad-sim -- pair` (mostra o QR e o código).
2. Instale a build de **debug** (só ela aceita o relay local em
   `http://10.0.2.2:8787`) e, na tela do iPad, toque em "Colar o código".
3. No relay: `npm run ipad-sim -- watch`. Grave uma fita no emulador: ela chega
   no simulador, ganha uma transcrição "[simulado]" em poucos segundos e o texto
   volta pro celular. `ipad-sim -- delete <id>` testa a exclusão no sentido inverso.

## Testes

```
./gradlew testDebugUnitTest                                   # JVM + Robolectric
./gradlew testDebugUnitTest -PrelayRepo=../justpencilit-relay # + ponta a ponta
```

- **JVM com Robolectric:** cifra (com os vetores do protocolo), código de
  pareamento, formato dos pacotes, busca da estante, migração do banco desde o
  v1 e a lógica da sincronização com um transporte falso.
- **Ponta a ponta** (`RelayEndToEndTest`): o código Kotlin de verdade do celular
  contra o relay de verdade (`wrangler dev`) e o simulador do iPad. Precisa do
  repositório do relay ao lado, com `npm install` feito.
- **CI** (`.github/workflows/build.yml`): roda tudo a cada push. O ponta a
  ponta só roda se o secret `RELAY_REPO_TOKEN` (um token com leitura do repo
  privado do relay) estiver configurado no repositório; sem ele, é pulado.

## Roadmap

| Fase | Entrega |
|---|---|
| **1. MVP** | Feito nos três lados. Falta compilar e testar o iPad |
| **2. Leitura** | Feito nos três lados (o iPad ainda sem compilar) |
| **3. Ponte** | Android e simulador prontos (compartilhar → post-it/página). Falta o iPad criar os post-its e páginas |

## Stack

Kotlin 2.0, Jetpack Compose (Material 3), Room, kotlinx.serialization,
Navigation Compose. Android 10+ (minSdk 29), target 35. DI manual em `AppContainer`.

```
app/src/main/java/com/tatarana/justpencilit/
├── audio/      gravação (MemoRecorder + RecordingService) e player
├── data/       Room: fitas e seções do snapshot, repositório, AudioStore
├── sync/       protocolo, relay (cifra e transporte), SyncManager, WorkManager, pareamento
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
