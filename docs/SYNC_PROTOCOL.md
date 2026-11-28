# Protocolo de sincronização Caderneta ⇄ iPad

Contrato entre o JustPencilIt do iPad e a caderneta Android. O código do
lado Android está em `app/src/main/java/com/tatarana/justpencilit/sync/`.
**Mudou um, muda o outro.**

## Princípios

1. **O iPad é a central.** O celular nunca edita o conteúdo de um caderno.
   Ele só (a) **envia** coisas novas para uma caixa de entrada e (b) **recebe**
   uma cópia de leitura. A única exceção são título e etiqueta das fitas que
   ele mesmo gravou. Isso elimina conflitos reais de sincronização.
2. **O processamento pesado fica no iPad.** O iPad transcreve áudio
   (SpeechAnalyzer) e faz OCR (Live Text), e os resultados voltam no snapshot.
3. **De qualquer rede, sem ninguém ler.** Os pacotes passam pelo
   [justpencilit-relay](../../justpencilit-relay), uma caixa postal na
   Cloudflare. Eles vão **cifrados de ponta a ponta**: o relay guarda e
   repassa, mas não tem a chave.
4. **Cadernos protegidos não saem do iPad**, a não ser que o usuário libere
   caderno por caderno.

## Convenções

- JSON UTF-8. Campos desconhecidos devem ser **ignorados** (compatibilidade para frente).
- Datas em **milissegundos desde a época Unix (UTC)**. O iPad converte de/para `Date`.
- Ids são **UUIDs em maiúsculas** (formato do `uuidString` do iOS).
- Cores e status usam os **valores crus do iPad**: `"red"`, `"blue"`… / `"pending"`, `"done"`…
- Duração em **ms** (`durationMs`). O `AudioMemo.duration` do iPad é em segundos.
- Áudio: AAC mono 44,1 kHz em `.m4a`, o mesmo formato que o iPad grava.

## Versões

`protocolVersion` vai em todo pacote, e **a versão é por tipo de pacote**:
cada lado lê pacotes de versão menor ou igual à que conhece daquele tipo.
Assim o snapshot pode ganhar uma versão nova (páginas, na v2) sem que um iPad
antigo deixe de entender as fitas de um celular novo. Diante de um pacote de
versão maior, quem lê não lê, deixa o pacote onde está e mostra "atualize o app":

- **Celular:** snapshot mais novo → "O iPad está com uma versão mais nova do
  JustPencilIt. Atualize a Caderneta." Não aplica nada.
- **iPad:** fita de uma Caderneta mais nova → fica na caixa de entrada, sem
  ser importada, e o celular aparece com "Atualize o JustPencilIt" nos Ajustes.

Até aqui as mudanças só acrescentaram campos opcionais, então v1 lê v0.

| Versão | O que mudou |
|---|---|
| 0 | Primeira versão. |
| 1 | Exclusões nos dois sentidos (`isDeleted`, `deletedMemoIds`), `device/info`, um celular por caixa com vários celulares por iPad. |
| 2 (só snapshot) | `pages`: a estante de leitura (fase 2). |
| `share/` v1 | Fase 3: compartilhar de outros apps (pacote novo, com versão própria). |

Hoje: o celular **escreve v1** (caixa de entrada, `device/info` e `share/`) e
**lê snapshot até v2**. O iPad escreve **snapshot v2**, com as páginas.

## Celular → iPad: `InboxManifest`

```json
{
  "protocolVersion": 1,
  "deviceId": "8F0C…",
  "deviceName": "Pixel 8",
  "sentAt": 1764111000000,
  "items": [
    {
      "kind": "audio_memo",
      "id": "2B7E…",
      "isNew": true,
      "title": "Ideia de 25/11 às 22:50",
      "createdAt": 1764110900000,
      "updatedAt": 1764110900000,
      "durationMs": 41250,
      "audioFileName": "2B7E….m4a",
      "coverColor": "teal",
      "sectionId": null,
      "isDeleted": false
    }
  ]
}
```

No relay, **cada fita vai num pacote próprio**: um `InboxManifest` com um
único item em `items` (ver "Transporte" abaixo).

- `isNew: true` → o iPad cria um `AudioMemo` com esse **mesmo id**, salva o
  áudio anexado (`audioFileName`) no `AudioStore`, aplica a `FileProtection`
  e dispara a transcrição.
- `isNew: false` → só atualiza `title` e `sectionId` (não vem áudio).
- `isDeleted: true` (v1) → a fita foi apagada no celular: o iPad apaga a dele,
  com o áudio e a transcrição. No celular, a fita some da tela na hora e o
  registro só sai de vez depois que a exclusão sobe. Uma fita que nunca chegou
  ao iPad (`LOCAL_ONLY`) é apagada só no celular, sem aviso.
- `sectionId` aponta para um `Section.id` recebido no snapshot. Se a seção
  não existir mais, o iPad deixa a fita sem etiqueta.
- O envio é **idempotente**: um item com id já existente e `isNew: true` não
  duplica a fita (pode acontecer se a conexão cair depois do iPad salvar).

## iPad → celular: `SnapshotDto`

```json
{
  "protocolVersion": 1,
  "generatedAt": 1764111005000,
  "sections": [
    { "id": "…", "notebookId": "…", "notebookTitle": "Física",
      "title": "Ondas", "order": 0, "notebookColor": "blue" }
  ],
  "memoUpdates": [
    { "id": "2B7E…", "title": "Ideia de 25/11 às 22:50",
      "transcript": "lembrar de…", "transcriptionStatus": "done" }
  ],
  "deletedMemoIds": ["7C1A…"]
}
```

- `sections` é sempre a **lista completa** de seções visíveis. O celular substitui tudo.
- `memoUpdates` traz **todas** as fitas que vieram deste celular e que o iPad
  ainda tem. O snapshot é sempre o estado completo, não uma diferença. (Cada
  celular pareado tem a própria caixa no relay, então o iPad sabe de onde veio
  cada fita.) Uma fita que o iPad etiquetou num caderno protegido vem sem
  `title` e sem `transcript`, só com o status.
- `deletedMemoIds` (v1) traz as fitas **deste celular** que foram apagadas no
  iPad nos últimos 90 dias. O celular apaga a cópia dele, mesmo que tenha uma
  edição local pendente. Lápide e não "sumiu de `memoUpdates`": uma fita que o
  iPad ainda não importou também não está em `memoUpdates`, e não pode sumir.
- Regra por campo no celular: a transcrição é sempre a do iPad. Para o título,
  vale o do iPad, a não ser que a fita tenha edição local ainda não enviada (`DIRTY`).

## Fase 2: estante de leitura (snapshot v2)

O snapshot v2 traz, além do resto, as páginas dos cadernos **não
protegidos**:

```json
"pages": [
  { "id": "9A6E…", "notebookId": "…", "sectionId": "…", "order": 0, "rev": 3,
    "imageKey": "snapshot/pages/9A6E…-3.jpg", "width": 1668, "height": 2224,
    "text": "Ondas sonoras e frequência…" }
]
```

- `rev` muda a cada edição da página no iPad, e cada revisão tem a **própria
  chave** de imagem (`snapshot/pages/<pageId>-<rev>.jpg`). Assim o celular
  sabe que a imagem que tem ficou velha só comparando a chave.
- `text` é o que o Live Text do iPad reconheceu na página (o OCR que o iPad
  já faz para a busca dele). O celular guarda o texto de **todas** as páginas,
  então a busca da estante funciona sem internet em todos os cadernos.
- `width` e `height` em pixels, para o celular reservar o espaço da página
  antes de a imagem chegar.

**No celular**

- A imagem de uma página só é baixada quando a página é aberta, e fica no
  cache (o Android pode apagar quando faltar espaço).
- Cadernos marcados como **"Offline"** têm todas as páginas baixadas na
  sincronização e guardadas fora do cache.
- Página que some do snapshot (ou muda de revisão) tem a imagem velha apagada.
- O celular nunca edita uma página.

**No iPad** (`Storage/PageImageRenderer.swift` e `RelaySync.publishPageImages`)

1. A imagem da página é o papel (cor, pauta, margem) com o desenho do
   `PKDrawing` por cima, em JPEG 0,7 com no máximo 1600 px no lado maior — a
   mesma técnica do `PDFExportService`.
2. `rev` é o `updatedAt` da página em milissegundos.
3. **Aos poucos:** no máximo 12 imagens novas por rodada com o app aberto
   (4 em segundo plano). O manifest só cita páginas cuja imagem já está no
   relay, então a estante do celular vai enchendo rodada a rodada, sem travar
   o iPad na primeira sincronização.
4. Ordem de escrita (PROTOCOL.md §5.1 do relay): sobe as imagens novas →
   sobe o `snapshot/manifest` v2 → na **rodada seguinte**, apaga as imagens que
   o manifest anterior usava e o novo não usa mais.
5. Página de caderno que fica protegido sai do snapshot, e a imagem dela é
   apagada do relay na rodada seguinte.

O simulador do iPad (`tools/ipad-sim` no repo do relay) faz o mesmo com 4
páginas de teste: dá para testar a estante sem iPad.

## Fase 3: compartilhar de outros apps (`share/`)

Em qualquer app do Android, **Compartilhar → Mandar pro iPad**:

- **texto ou link** vira um **post-it** no iPad;
- **foto** vira uma **página** no iPad (com a legenda, se houver).

No celular dá para escolher uma seção do iPad (opcional). A foto é reduzida
para no máximo 2048 px e regravada em JPEG, o que **remove os metadados**
(localização do GPS, modelo da câmera). Depois de subir, a cópia do celular é
apagada: o iPad passa a ser o dono.

```json
{ "protocolVersion": 1, "kind": "photo", "id": "C3F1…", "createdAt": 1764111000000,
  "deviceId": "8F0C…", "deviceName": "Pixel 8",
  "text": "lousa da reunião", "imageKey": "share/C3F1….jpg",
  "width": 2048, "height": 1536, "sectionId": null }
```

| Chave | Conteúdo (cifrado) |
|---|---|
| `share/<id>.jpg` | a foto (só em `kind: "photo"`), sobe primeiro |
| `share/<id>.json` | `ShareItemDto`, sobe por último: é o "pronto" |

- **Fora de `inbox/` de propósito:** um iPad que ainda não conhece a fase 3
  nem lista `share/`, então as fitas continuam funcionando normalmente.
- O iPad processa cada `.json` e apaga os dois arquivos. Uma foto cujo `.jpg`
  ainda não chegou fica esperando.
- `sectionId` nulo: vai para uma caixa de entrada do iPad.

**No iPad (a implementar):** o iPad ainda não tem post-its. Duas opções:
(a) um modelo novo de post-it, mostrado por cima da página ou numa lista
"Do celular"; (b) mais simples: o texto vira uma página com o texto
digitado como fundo. A foto vira uma página nova na seção escolhida, com a
imagem como fundo da página e o desenho por cima — o mesmo caminho de um
scanner de documentos. O simulador já recebe e guarda os dois tipos.

## Transporte: relay na Cloudflare

O protocolo do relay (API, cifra, vetores de teste) está em
`docs/PROTOCOL.md` do repositório **justpencilit-relay**. Aqui fica só o que é
específico destes dois apps.

**Pareamento**

Cada celular tem **a própria caixa e a própria chave**. O iPad pode ter
vários celulares pareados; desparear um não afeta os outros.

1. O iPad cria a caixa e mostra o QR:
   `justpencilit://pair?v=1&relay=<https…>&m=<mailboxId>&k=<chave>&n=<nome do iPad>`.
   O `n` é opcional e só serve para mostrar na tela do celular.
2. O celular lê o QR, deriva o token, confere que a caixa existe
   (`GET …/objects?limit=1`) e só então guarda o pareamento.
3. A chave-mestra fica no **Keychain** no iPad. No celular, fica cifrada por
   uma chave do **Android Keystore** (`PairingStore`).
4. Logo depois de parear, o celular grava `device/info` com o id e o nome dele.
   Assim o iPad mostra o nome do celular antes mesmo da primeira fita, e sabe
   quais fitas são dele.
5. "Esquecer este iPad" no celular só apaga o pareamento local. Quem apaga a
   caixa no relay é o iPad, ao desparear.

**Chaves na caixa**

| Chave | Quem escreve | Conteúdo (sempre cifrado) |
|---|---|---|
| `device/info` | celular | `DeviceInfoDto`: `{protocolVersion, deviceId, deviceName}` |
| `inbox/<memoId>.m4a` | celular | áudio de uma fita nova |
| `inbox/<memoId>-<updatedAt>.json` | celular | `InboxManifest` com **um** item |
| `snapshot/manifest` | iPad | `SnapshotDto` |
| `snapshot/pages/<pageId>-<rev>.jpg` | iPad | imagem de uma página (v2) |
| `share/<id>.jpg`, `share/<id>.json` | celular | algo compartilhado de outro app (fase 3) |

- **Ordem no celular:** primeiro o `.m4a`, depois o `.json`. O `.json` é o
  sinal de "pronto".
- **O iPad:** lista `inbox/`, processa os `.json` em ordem de `updatedAt` e,
  depois de importar, apaga o `.json` e, se for o caso, o `.m4a`. Um item
  `isNew: true` cujo `.m4a` não existe é ignorado até o áudio chegar.
- **Por que um `.json` por versão:** se o celular renomear uma fita que o iPad
  ainda não importou, o registro original (`isNew: true`) não é sobrescrito.
- **Snapshot:** o iPad regrava `snapshot/manifest` sempre que algo muda
  (confere um hash do conteúdo a cada rodada, então nada sobe à toa) e logo
  depois de terminar cada transcrição ou de apagar uma fita vinda do celular.
- **Celular lendo o snapshot:** manda o ETag da última versão que aplicou em
  `If-None-Match`; o relay responde 304 sem corpo quando nada mudou. O ETag só
  é guardado depois de aplicar, então uma falha no meio faz baixar de novo. E
  o celular só aplica se `generatedAt` for maior que o último que recebeu.

**Quando sincroniza**

- **Celular:** ao abrir a fitoteca, no botão "Sincronizar agora" e em segundo
  plano pelo WorkManager: a cada ~15 minutos e logo depois de cada mudança
  (gravar, renomear, etiquetar, apagar), sempre que houver internet. Uma
  rodada por vez, mesmo com a tela e o WorkManager pedindo juntos.
- **iPad:** ao abrir o app e a cada minuto enquanto ele está aberto. Com o app
  fechado, de vez em quando pelo `BGAppRefreshTask`, quando o iOS deixar
  (pode levar horas). Nessas rodadas o iPad só importa as fitas e publica o
  snapshot; a transcrição espera o app abrir.

Sem internet, nada se perde: tudo fica pendente até a próxima rodada.

## Pendências conhecidas

- **Post-it e foto no iPad** (fase 3): o celular e o simulador estão prontos;
  falta o iPad transformar `share/` em post-its e páginas.
