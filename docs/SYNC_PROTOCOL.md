# Protocolo de sincronização Caderneta ⇄ iPad — v0 (rascunho)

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
3. **Sem nuvem por padrão.** O transporte v1 é Wi-Fi local. O formato dos
   pacotes não depende do transporte (pode virar Google Drive depois).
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
- `memoUpdates` traz só as fitas que **vieram deste celular** e mudaram desde `since`.
- Regra por campo no celular: a transcrição é sempre a do iPad. Para o título,
  vale o do iPad, a não ser que a fita tenha edição local ainda não enviada (`DIRTY`).

## Transporte v1 (a implementar): Wi-Fi local

- **Descoberta:** o iPad anuncia `_justpencilit._tcp` por Bonjour
  (`NWListener`), e o Android encontra pelo `NsdManager`.
- **Pareamento:** o iPad mostra um QR com `{ host, port, peerName, key }`, em
  que `key` tem 32 bytes aleatórios. O celular guarda a chave no **Android
  Keystore**, e o iPad no **Keychain**.
- **Autenticação:** cada requisição leva `X-JPI-Device` e `X-JPI-Signature =
  HMAC-SHA256(key, método + caminho + corpo + timestamp)`. O iPad rejeita
  assinaturas inválidas e timestamps com mais de 2 minutos de diferença.
  *(A ser revisado: avaliar TLS com chave fixada em vez de só HMAC, já que o
  conteúdo trafega em claro na rede local.)*
- **Endpoints:**
  - `GET  /v0/hello` → `{ protocolVersion, peerName }`
  - `POST /v0/inbox` → multipart: parte `manifest` (JSON) + uma parte por arquivo
  - `GET  /v0/snapshot?since=<ms>` → `SnapshotDto`
- **Limitação aceita:** o iOS só deixa o servidor no ar com o app aberto. A
  sincronização acontece quando o JustPencilIt é aberto no iPad com os dois
  na mesma rede.
- **iPad, Info.plist:** precisa de `NSLocalNetworkUsageDescription` e de
  `NSBonjourServices` = `_justpencilit._tcp`.

## Pendências conhecidas do v0

- **Lápides para exclusão.** Hoje, apagar uma fita no celular não apaga no iPad.
- **Pacotes de foto** (fase 3) e **snapshot das páginas** renderizadas (fase 2).
- **Negociação de versão:** se `protocolVersion` for diferente, a caderneta
  deve mostrar "atualize o app" em vez de tentar sincronizar.
