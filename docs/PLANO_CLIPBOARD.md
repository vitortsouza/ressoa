# Plano: compartilhar clipboard entre celular e tablet

Objetivo: copiar um texto num aparelho e colar no outro, só na rede local, pelo canal que já existe.

Status: implementado nas fases 1 a 4 (commits de clipboard). Este documento fica como referência de desenho.

## Limites do Android que mudam o desenho

| Versão | Regra | Efeito no app |
|--------|-------|---------------|
| Android 10+ (API 29) | App só lê o clipboard com foco (janela aberta) ou sendo teclado padrão. Listener de mudança só dispara com foco. | Envio automático em segundo plano não é confiável. O envio deve partir de uma ação do usuário que abre o app. |
| Android 12+ | O sistema mostra que o app leu o clipboard. | Esperado. Não tentar esconder. |
| Android 13+ | O sistema mostra prévia ao copiar. | Esperado. |
| Qualquer | Escrever no clipboard em segundo plano é permitido. | O recebimento pode copiar sozinho, com prévia do sistema. |

Conclusão: o recebimento pode ser automático. O envio é manual: um toque do usuário abre uma tela mínima, lê o clipboard e manda pelo canal.

## Como fica para o usuário

- **Enviar**: atalho nas configurações rápidas ("Enviar texto copiado"), botão **Enviar clipboard** na home e ação na notificação do serviço. O toque abre uma atividade transparente, lê o texto e envia. Se não houver texto, mostra um aviso e fecha.
- **Receber**: o texto chega, entra no clipboard do aparelho (opcional) e aparece uma notificação "Texto recebido do celular/tablet" com prévia e a ação **Copiar** (rede de segurança para Android 10+).
- **Ligar/desligar**: opção **Compartilhar clipboard** na home, desligada por padrão. Pausar o espelhamento desliga o clipboard também.

## Protocolo

Dois tipos novos, aceitos nos dois sentidos pelo mesmo canal TLS:

| Tipo | De | Para | Corpo |
|------|----|------|-------|
| `clipboard.send` | ambos | ambos | `text`, `ts`, `hash`, `contentType` |
| `clipboard.ack` | quem recebeu | quem enviou | `msgId`, `status` (`ok`/`ignored`/`too_large`) |

- `contentType` começa só com `text/plain`. Imagem, HTML e URI são convertidos para texto sem formatação.
- `hash` = SHA-256 do texto, em hex, só para deduplicar.
- Limite: 16 KB de texto. Acima disso, recusa e avisa. O teto do `FrameCodec` (512 KB) não muda.
- `ack` é opcional: pode ficar para a fase 2. Sem ele, a UI só mostra "enviado ao canal".

## Echo e deduplicação

1. Cada aparelho guarda em memória `lastHash` (enviado e recebido).
2. Ao receber `clipboard.send` com hash igual ao último, ignora e responde `ack ignored`.
3. Ao copiar um texto recebido no clipboard local, grava o hash antes, para o listener local não reenviar.
4. Não há listener automático na fase 1; o risco de laço é baixo.

## Componentes

### `core`

- `Protocol.kt`: constantes `CLIPBOARD_SEND`, `CLIPBOARD_ACK`.
- `Model.kt`: `ClipboardSend(text, ts, hash, contentType)`, `ClipboardAck(msgId, status)`.
- `Prefs.kt`: `clipboardEnabled` (padrão `false`), `clipboardAutoCopy` (padrão `true`).

### Novo pacote `clipboard`

| Arquivo | Papel |
|---------|-------|
| `ClipboardController.kt` | Recebe/enviar quadros, mantém `lastHash`, lê e escreve o clipboard, conta envios e recebimentos. |
| `ClipboardNotifier.kt` | Notificação "Texto recebido" com prévia, ação **Copiar** e `VISIBILITY_PRIVATE`. |
| `ClipboardSendActivity.kt` | Atividade transparente (tema sem animação): lê o clipboard, chama o controller e fecha. |
| `ClipboardTileService.kt` | Atalho rápido: só abre a `ClipboardSendActivity` (TileService não tem foco para ler o clipboard). |
| `ClipboardCopyReceiver.kt` | Ação **Copiar** da notificação. |

### Integração

- `SourceService` e `TargetService`: no coletor de `frames`, chamar `ServiceLocator.clipboard.handleFrame(frame)`. O controller decide se o tipo é dele.
- `TargetController`/`SourceController`: não mudam para o clipboard.
- `ServiceLocator`: novo `clipboard`.
- `Runner.setPaused(true)`: limpa a notificação de clipboard e zera o estado em memória.
- Unpair: limpa notificação e `lastHash`.
- Diagnóstico: linhas "Clipboard enviados" e "Clipboard recebidos".

## Envio

1. Usuário toca no atalho/botão.
2. `ClipboardSendActivity` fica em primeiro plano e lê `ClipboardManager.primaryClip` (primeiro item de texto).
3. Se o texto estiver vazio ou maior que 16 KB, avisa e fecha.
4. Chama `hub.send(Frame(CLIPBOARD_SEND, ...))` em `Dispatchers.Main` para leitura e `IO` para o envio.
5. Fecha a atividade. O sistema mostra o aviso de leitura do clipboard.

Se o canal não estiver conectado, a home avisa "sem conexão" e nada é enfileirado (mesma regra das notificações).

## Recebimento

1. `ClipboardController.handleFrame` valida tipo, tamanho e `clipboardEnabled`.
2. Verifica dedupe por `hash`.
3. Se `clipboardAutoCopy`, chama `setPrimaryClip` na thread principal.
4. Mostra a notificação com prévia curta (até 200 caracteres), ação **Copiar** e a origem ("do celular" ou "do tablet").
5. Nunca grava o texto em log, banco nem SharedPreferences.

## Segurança e privacidade

- O texto só trafega dentro do TLS 1.3 com certificado fixado já existente.
- Sem log de texto. O hash fica só em memória.
- Notificação com `VISIBILITY_PRIVATE`: na tela bloqueada aparece só "Texto recebido".
- Função desligada por padrão; o usuário ativa quando quiser.
- Não há histórico nem fila. Fechou o canal, perdeu.
- Desparear apaga o estado em memória e a notificação.
- Aviso no README: clipboard pode conter senha; use com cuidado.

## Telas e textos

- Home: card **Clipboard** com switch **Compartilhar clipboard** e botão **Enviar texto copiado** (desabilitado quando pausado ou sem canal).
- Strings novas em `strings.xml`: `clipboard`, `clipboard_enabled`, `clipboard_send`, `clipboard_sent`, `clipboard_empty`, `clipboard_too_large`, `clipboard_received`, `clipboard_copy`, `clipboard_tile`.
- Manifest: `ClipboardSendActivity` (exported=false, tema transparente), `ClipboardTileService` (permissão `BIND_QUICK_SETTINGS_TILE`), `ClipboardCopyReceiver`. Nenhuma permissão nova de sistema.

## Fases

1. **Base** (feito): protocolo, `ClipboardController`, envio pela home e recebimento com cópia automática + notificação. Testes unitários de `ClipboardSend`/dedupe.
2. **Atalhos** (feito): `ClipboardTileService`, `ClipboardSendActivity` transparente, ação **Copiar** na notificação, `ack`.
3. **Polimento** (feito): contadores no diagnóstico, textos, README/PROTOCOLO/ARQUITETURA.
4. **Envio automático com o app aberto** (feito): `OnPrimaryClipChangedListener` na `MainActivity` e switch `clipboardAutoSend`, desligado por padrão. Continua sujeito ao limite de foco do Android 10+.

## Riscos e decisões

| Risco | Mitigação |
|-------|-----------|
| Leitura do clipboard falha em segundo plano | Envio sempre por atividade com foco; atalho abre a atividade. |
| Laço de eco | `lastHash` e envio manual. |
| Texto grande / binário | Só `text/plain`, limite 16 KB, aviso. |
| Privacidade | Desligado por padrão, sem log, notificação privada, sem histórico. |
| Atalho rápido some | É um extra; o botão da home e a notificação do serviço funcionam sem ele. |

## Testes

- Enviar texto do celular para o tablet e do tablet para o celular.
- Clicar duas vezes no mesmo texto: o segundo envio é ignorado pelo dedupe.
- Texto vazio e texto com 17 KB: recusados com aviso.
- Pausado: botão e atalho não enviam.
- Canal caído: aviso de sem conexão, nada enfileirado.
- Tela bloqueada: notificação não mostra o texto.
- Clipboard desligado: quadros recebidos são ignorados sem notificação.
- Android 10, 12 e 13+: leitura funciona pela atividade; prévia e avisos do sistema aparecem.
