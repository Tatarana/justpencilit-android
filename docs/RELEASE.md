# Publicar a Caderneta na Play Store

## 1. Chave de assinatura (uma vez só)

A chave identifica o app na Play Store **para sempre**: perdê-la impede
publicar atualizações (a não ser pela recuperação do Play App Signing). Guarde
o arquivo e as senhas num gerenciador de senhas, fora deste repositório.

```
keytool -genkeypair -v -keystore caderneta-release.jks -alias caderneta \
  -keyalg RSA -keysize 4096 -validity 10000
```

Depois crie `keystore.properties` na raiz do projeto (já está no `.gitignore`):

```
storeFile=caderneta-release.jks
storePassword=...
keyAlias=caderneta
keyPassword=...
```

Recomendado: ativar o **Play App Signing** no Play Console. Aí a chave acima
vira só a "chave de upload", e o Google guarda a de assinatura.

## 2. Gerar o pacote

```
./gradlew bundleRelease
```

Sai em `app/build/outputs/bundle/release/app-release.aab`. Antes de cada
versão, suba `versionCode` (sempre +1) e `versionName` em `app/build.gradle.kts`.

## 3. Play Console

- **Política de privacidade:** publique o texto de
  [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md) numa página pública (pode ser uma
  página do GitHub Pages) e cole o link.
- **Segurança dos dados:** respostas sugeridas em
  [`PLAY_DATA_SAFETY.md`](PLAY_DATA_SAFETY.md).
- **Permissões sensíveis:** o serviço em primeiro plano do tipo "microfone"
  pede uma justificativa e um vídeo curto mostrando a gravação com a tela
  apagada.
- **Público-alvo:** adultos (sem conteúdo para crianças).

## Pendências antes da primeira versão

- Fonte definitiva (a manuscrita atual é a cursiva do sistema). O ícone já é o
  definitivo (proposta B de `design/icon/icones.html`).
- A release usa R8 (`isMinifyEnabled = true`, de ~31 MB para ~4 MB). As regras
  do protocolo de sincronização estão em `app/proguard-rules.pro`. **Antes de
  cada versão, teste a release minificada de verdade**: parear, gravar,
  sincronizar, abrir a estante. Envie o `mapping.txt`
  (`app/build/outputs/mapping/release/`) ao Play Console para ler os erros.
- Contato do desenvolvedor na política de privacidade.
