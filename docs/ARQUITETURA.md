# Arquitetura

Um APK, dois papéis. O papel é escolhido no onboarding e fica fixo até desparear.

```
Celular (origem)                     Tablet (destino)
NotificationListenerService          Notification (espelhada)
        |                                     ^
        v                                     |
NotificationMapper                   NotificationPresenter
        |                                     ^
        v                                     |
ActionRegistry (PendingIntent)       TargetController
        ^                                     ^
        |                                     |
ReplyExecutor                        ReplyReceiver / DismissReceiver
        ^                                     |
        |                                     |
        +--------- TLS 1.3 (socket) ---------+
                   celular escuta :47820
                   tablet conecta
```

## Pacotes

| Pacote | Papel |
|--------|-------|
| `core` | Protocolo (quadro, tipos), TLS, identidade, descoberta, preferências, log, `ChannelHub` |
| `source` | Listener, mapeamento, registro de ações, execução da resposta, serviço em primeiro plano |
| `target` | Notificação espelhada, resposta, dispensa, serviço em primeiro plano |
| `pair` | Pareamento: código, prova HMAC, número de 6 dígitos |
| `clipboard` | Clipboard: envio manual, recebimento, notificação e atalho rápido |
| `ui` | Compose: papel, pareamento, home, apps, diagnóstico, atalho rápido |

## Componentes principais

### ChannelHub

Dono do canal. Guarda o `Connection` atual, o estado (`Idle`, `Listening`, `Connecting`, `Waiting`, `Connected`, `Paused`) e repassa quadros recebidos em um `SharedFlow`.

- Celular: `startSource()` sobe o `SourceServer` e fica escutando.
- Tablet: `startTarget()` procura o celular (broadcast UDP, depois último IP) e conecta. Se falhar, tenta de novo a cada 1 a 5 segundos.
- Ao abrir, envia `hello` com `deviceId`, nome e papel.
- `stop()` fecha tudo. É o que a pausa faz.

### SourceServer / TargetClient

- `SourceServer`: `SSLServerSocket` com `needClientAuth = true`. Um cliente por vez; o anterior é fechado.
- `TargetClient`: `SSLSocket` sobre um `Socket` já conectado, com timeout de 4 s.
- Os dois lados usam `PinnedTrustManager`: calcula SHA-256 da chave pública do certificado do par e compara com o hash salvo. Hash diferente = conexão recusada.

### ActionRegistry

As ações (`PendingIntent` + `RemoteInput`) vivem **só na memória** do celular, indexadas por `notifKey` e `actionId`. Não são serializáveis, não saem do aparelho. Se o processo morrer, `onListenerConnected` repopula a partir de `getActiveNotifications()`; por isso o `action.invoke` carrega também o `notifKey` e o `semantic` para o *fallback*.

### Fluxo da resposta

1. O tablet toca em "Responder" e envia o texto.
2. O celular procura a ação viva, monta o `Intent` com o resultado do `RemoteInput` e chama `PendingIntent.send`.
3. O app original recebe o texto e atualiza a notificação.
4. O celular responde `action.result`: `delivered`, `expired`, `not_found` ou `error`.
5. O tablet troca o texto da notificação por "Enviada" ou "Não deu".

### Clipboard

- `ClipboardController` cuida dos quadros `clipboard.send` e `clipboard.ack`, do `ClipboardManager`, do dedupe e dos contadores.
- Envio: o usuário toca no botão da home ou no atalho rápido. O atalho abre a `ClipboardSendActivity` transparente, que tem foco para ler o clipboard no Android 10+ (em segundo plano a leitura é bloqueada). O texto é validado (não vazio, até 16 KB, `text/plain`) e enviado.
- Recebimento: se `clipboardAutoCopy` estiver ligado, o texto é copiado no clipboard local. Sempre aparece a notificação privada "Texto recebido", com ação **Copiar**. O hash do último texto sincronizado fica só em memória e evita eco e reenvio.
- Desligado por padrão (`clipboardEnabled`). Pausar ou desparear limpa a notificação e o estado em memória.
- Envio automático com o app aberto (`clipboardAutoSend`) usa `OnPrimaryClipChangedListener` na `MainActivity`, também sujeito ao limite de foco do Android.

### Pausa

`Runner.setPaused()` grava a preferência, para o serviço, fecha o socket e, no tablet, cancela as notificações espelhadas. `Runner.start()` sobe o serviço certo conforme o papel. O atalho rápido (`PauseTileService`) faz o mesmo sem abrir o app.

## Decisões

| Decisão | Motivo | Alternativa rejeitada |
|---------|--------|-----------------------|
| Celular escuta, tablet conecta | O tablet não precisa de endereço estável | Tablet servidor |
| TLS com certificado fixado | Pronto, testado, sem criptografia própria | X25519 + HKDF + AEAD |
| Broadcast UDP + último IP | Simples, funciona com DHCP e sem mDNS | `NsdManager` |
| Sem fila persistente | Notificação atrasada não deve chegar; `sync.snapshot` resolve a reconexão | Outbox com TTL |
| Serviço em primeiro plano `connectedDevice` | Mantém o socket com a tela apagada | WorkManager (não é tempo real) |
| Envio de clipboard por atividade transparente | Android 10+ bloqueia leitura de clipboard em segundo plano | Listener automático sempre ativo |
| SharedPreferences | Um par, poucos dados | Room |
| Sem Hilt, sem Ktor | Menos build e menos dependências | Stack completa |

## Serviço em primeiro plano

Os dois lados usam `foregroundServiceType="connectedDevice"` com uma notificação de importância baixa. Ela tem a ação "Pausar" e abre o app ao tocar. O `WifiLock` não está implementado: o serviço em primeiro plano já segura o Wi-Fi na maioria dos aparelhos. Se o tablet perder a conexão com a tela apagada em algum modelo, ative "Sem restrições" na bateria.

## Threads

- Leitura e escrita do socket: `Dispatchers.IO`.
- Clipboard: leitura e escrita do `ClipboardManager` na thread principal (`Dispatchers.Main`).
- `ChannelHub.frames` é um `SharedFlow` com buffer de 64 e descarte do mais antigo.
- `NotificationListenerService` roda na thread principal: o mapeamento é curto e a entrega vai para `IO`.
