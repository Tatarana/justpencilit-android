# Política de privacidade — Caderneta do JustPencilIt (Android)

*Rascunho. Revise, preencha o contato e publique numa página pública antes de
enviar à Play Store.*

**Última atualização:** [data]

A Caderneta é o complemento de celular do JustPencilIt para iPad. Ela grava
ideias faladas e as envia para o seu próprio iPad, que as transcreve.

## O que a Caderneta guarda

- **Gravações de áudio** que você faz, e os títulos e etiquetas que você der a elas.
- **Transcrições** dessas gravações, que voltam do seu iPad.
- **Nomes de seções dos seus cadernos** do iPad (só dos cadernos não
  protegidos), para você etiquetar as gravações.

Tudo fica no armazenamento interno do app, que nenhum outro app acessa. O app
**desliga o backup automático** do Android: nada disso vai para o backup na
nuvem do Google nem é copiado na troca de aparelho.

## Quando algo sai do celular

**Só se você parear a Caderneta com um iPad.** Nesse caso:

- As gravações, títulos, etiquetas e o nome do modelo do celular são enviados
  para um servidor de sincronização intermediário (hospedado na Cloudflare),
  **cifrados de ponta a ponta** (AES-256-GCM). A chave é criada no seu iPad,
  passada ao celular pelo QR code e **nunca vai para o servidor**. O servidor
  guarda e repassa os dados sem conseguir lê-los.
- Cada gravação é apagada do servidor assim que o seu iPad a recebe. O resto
  (a cópia de leitura que o iPad publica) fica lá enquanto o pareamento existir.
- O servidor vê apenas metadados técnicos: quando cada aparelho sincroniza, o
  tamanho dos pacotes, identificadores aleatórios e o endereço IP de conexão,
  como em qualquer acesso à internet.
- Uma caixa de sincronização sem uso por 180 dias é apagada automaticamente.
  Ao desparear no iPad, ela é apagada na hora.

## O que a Caderneta não faz

- Não tem conta, login nem cadastro.
- Não tem anúncios.
- Não coleta estatísticas de uso, nem usa ferramentas de análise ou de
  relatório de erros de terceiros.
- Não vende nem compartilha dados com ninguém.

## Permissões

- **Microfone:** para gravar. Só é usado enquanto você grava, com uma
  notificação visível.
- **Notificações:** para mostrar que a gravação está em andamento.
- **Internet:** para sincronizar com o iPad pareado.
- **Câmera:** a Caderneta **não** pede. O leitor de QR é um componente do
  Google Play Services, que abre a câmera por conta própria e devolve só o
  texto do código. O uso desse componente segue os termos e a política de
  privacidade do Google.

## Apagar seus dados

- Apagar uma gravação no app apaga também a cópia no iPad pareado.
- "Esquecer este iPad" para a sincronização. Desinstalar o app apaga tudo o que
  ele guarda no celular.

## Contato

[nome ou e-mail de contato do desenvolvedor]
