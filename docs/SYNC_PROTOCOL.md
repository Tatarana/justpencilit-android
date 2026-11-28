# Protocolo de sincronização Caderneta ⇄ iPad — v0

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

## Celular → iPad: `InboxManifest`

```json
{
  "protocolVersion": 0,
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
      "sectionId": null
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
- `sectionId` aponta para um `Section.id` recebido no snapshot. Se a seção
  não existir mais, o iPad deixa a fita sem etiqueta.
- O envio é **idempotente**: um item com id já existente e `isNew: true` não
  duplica a fita (pode acontecer se a conexão cair depois do iPad salvar).

## iPad → celular: `SnapshotDto`

```json
{
  "protocolVersion": 0,
  "generatedAt": 1764111005000,
  "sections": [
    { "id": "…", "notebookId": "…", "notebookTitle": "Física",
      "title": "Ondas", "order": 0, "notebookColor": "blue" }
  ],
  "memoUpdates": [
    { "id": "2B7E…", "title": "Ideia de 25/11 às 22:50",
      "transcript": "lembrar de…", "transcriptionStatus": "done" }
  ]
}
```

- `sections` é sempre a **lista completa** de seções visíveis. O celular substitui tudo.
- `memoUpdates` traz **todas** as fitas que vieram deste celular e que o iPad
  ainda tem. O snapshot é sempre o estado completo, não uma diferença. (Cada
  celular pareado tem a própria caixa no relay, então o iPad sabe de onde veio
  cada fita.) Uma fita que o iPad etiquetou num caderno protegido vem sem
  `title` e sem `transcript`, só com o status.
- Regra por campo no celular: a transcrição é sempre a do iPad. Para o título,
  vale o do iPad, a não ser que a fita tenha edição local ainda não enviada (`DIRTY`).

## Transporte: relay na Cloudflare

O protocolo do relay (API, cifra, vetores de teste) está em
`docs/PROTOCOL.md` do repositório **justpencilit-relay**. Aqui fica só o que é
específico destes dois apps.

**Pareamento**

1. O iPad cria a caixa e mostra o QR:
   `justpencilit://pair?v=1&relay=<https…>&m=<mailboxId>&k=<chave>&n=<nome do iPad>`.
   O `n` é opcional e só serve para mostrar na tela do celular.
2. O celular lê o QR, deriva o token, confere que a caixa existe
   (`GET …/objects?limit=1`) e só então guarda o pareamento.
3. A chave-mestra fica no **Keychain** no iPad. No celular, fica cifrada por
   uma chave do **Android Keystore** (`PairingStore`).
4. "Esquecer este iPad" no celular só apaga o pareamento local. Quem apaga a
   caixa no relay é o iPad, ao desparear.

**Chaves na caixa**

| Chave | Quem escreve | Conteúdo (sempre cifrado) |
|---|---|---|
| `inbox/<memoId>.m4a` | celular | áudio de uma fita nova |
| `inbox/<memoId>-<updatedAt>.json` | celular | `InboxManifest` com **um** item |
| `snapshot/manifest` | iPad | `SnapshotDto` |

- **Ordem no celular:** primeiro o `.m4a`, depois o `.json`. O `.json` é o
  sinal de "pronto".
- **O iPad:** lista `inbox/`, processa os `.json` em ordem de `updatedAt` e,
  depois de importar, apaga o `.json` e, se for o caso, o `.m4a`. Um item
  `isNew: true` cujo `.m4a` não existe é ignorado até o áudio chegar.
- **Por que um `.json` por versão:** se o celular renomear uma fita que o iPad
  ainda não importou, o registro original (`isNew: true`) não é sobrescrito.
- **Snapshot:** o iPad regrava `snapshot/manifest` sempre que algo muda
  (confere um hash do conteúdo a cada rodada, então nada sobe à toa) e logo
  depois de terminar cada transcrição. O
  celular baixa a cada sincronização e só aplica se `generatedAt` for maior que
  o último que recebeu.

**Quando o celular sincroniza:** ao abrir a fitoteca e no botão "Sincronizar
agora". Sem internet, nada se perde: as fitas continuam pendentes.

## Pendências conhecidas do v0

- **Lápides para exclusão.** Hoje, apagar uma fita no celular não apaga no iPad.
- **Pacotes de foto** (fase 3) e **snapshot das páginas** renderizadas (fase 2).
- **Sincronizar em segundo plano** (WorkManager), em vez de só ao abrir o app.
- **Snapshot grande:** com as páginas (fase 2), baixar o `manifest` inteiro a
  cada vez fica caro. Usar o `ETag` do relay para pular quando não mudou.
- **Negociação de versão:** se `protocolVersion` for diferente, a caderneta
  deve mostrar "atualize o app" em vez de tentar sincronizar.
