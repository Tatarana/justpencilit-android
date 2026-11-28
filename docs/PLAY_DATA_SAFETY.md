# Formulário "Segurança dos dados" da Play Store — respostas sugeridas

*Rascunho para conferir no Play Console. As definições do Google mudam;
confira cada item com a ajuda do próprio formulário.*

## Visão geral

| Pergunta | Resposta sugerida | Por quê |
|---|---|---|
| O app coleta ou compartilha algum dos tipos de dados exigidos? | **Sim** | Com um iPad pareado, as gravações saem do celular para o servidor de sincronização, que é operado pelo desenvolvedor. |
| Todos os dados coletados são criptografados em trânsito? | **Sim** | HTTPS, e além disso cifra de ponta a ponta. |
| Os usuários podem pedir que os dados sejam excluídos? | **Sim** | Apagar a gravação no app apaga do iPad; desparear apaga a caixa no servidor; caixas paradas por 180 dias são apagadas sozinhas. |

## Tipos de dados

| Tipo (categoria do Google) | Coletado? | Compartilhado? | Opcional? | Finalidade |
|---|---|---|---|---|
| **Áudio → Gravações de voz ou som** | Sim, só com iPad pareado | Não | Sim (só se parear) | Funcionalidade do app |
| **Arquivos e documentos → outros** (títulos e etiquetas das gravações) | Sim, só com iPad pareado | Não | Sim | Funcionalidade do app |
| **Informações e desempenho do app** | Não | Não | — | — |
| **Identificadores do dispositivo** | Não* | Não | — | — |

\* O app gera um id aleatório próprio (não é um identificador do aparelho
nem de publicidade) e envia o nome do modelo do celular, cifrados, só para o
iPad pareado mostrar de qual celular veio cada fita.

**Ponto a decidir:** o Google considera que dados "processados de forma
efêmera" ou cifrados de ponta a ponta de modo que o desenvolvedor não consiga
lê-los podem ter tratamento diferente. Como aqui o servidor nunca tem a chave,
existe um argumento para declarar "não coletado". A resposta mais segura e
transparente é a da tabela acima (declarar como coletado, explicar a cifra na
política de privacidade).

## Não se aplica

- Localização, contatos, mensagens, fotos, dados financeiros, de saúde ou de
  navegação: o app não acessa.
- Publicidade e análise: o app não tem.
- Leitor de QR (Google Play Services): roda fora do app e devolve só o texto do
  código; conferir se o Google pede que componentes do Play Services sejam
  declarados.
