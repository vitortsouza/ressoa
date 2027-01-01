# Protocolo

TCP sobre a rede local, protegido por TLS 1.3. Um quadro por mensagem.

## Enquadramento

```
+----------------+---------------------------+
| 4 bytes        | N bytes                   |
| tamanho (int)  | JSON UTF-8                |
+----------------+---------------------------+
```

- Big-endian, tamanho máximo de 512 KB (`FrameCodec.MAX_FRAME`).
- Quadro inválido ou truncado encerra a leitura: a conexão é fechada e o tablet reconecta.

## Quadro

```json
{
  "v": 1,
  "type": "notification.post",
  "msgId": "5b1d…",
  "seq": 42,
  "sentAt": 1797880000000,
  "body": { }
}
```

`msgId` é UUID. `seq` e `sentAt` são informativos nesta versão.

## Tipos

| Tipo | De | Para | Corpo |
|------|----|------|-------|
| `hello` | ambos | ambos | `deviceId`, `name`, `role`, `appVersion`, `paused` |
| `pair.request` | tablet | celular | `deviceId`, `name`, `proof` |
| `pair.challenge` | celular | tablet | `sas` |
| `pair.accept` | celular | tablet | `deviceId`, `name`, `keyHash` |
| `pair.reject` | celular | tablet | vazio |
| `notification.post` | celular | tablet | `MirrorNotification` |
| `notification.remove` | celular | tablet | `notifKey`, `reason`, `cause` |
| `notification.dismiss` | tablet | celular | `requestId`, `notifKey` |
| `action.invoke` | tablet | celular | `requestId`, `notifKey`, `actionId`, `text` |
| `action.result` | celular | tablet | `requestId`, `status`, `notifKey` |
| `sync.request` | tablet | celular | vazio |
| `sync.snapshot` | celular | tablet | `notifications[]` |
| `clipboard.send` | ambos | ambos | `text`, `hash`, `ts`, `contentType` |
| `clipboard.ack` | ambos | ambos | `msgId`, `status` |
| `ping` / `pong` | ambos | ambos | vazio |

### `notification.post`

```json
{
  "notifKey": "0|com.whatsapp|1|5511…|10231",
  "packageName": "com.whatsapp",
  "appLabel": "WhatsApp",
  "title": "Maria",
  "text": "Vai chegar que horas?",
  "messages": [
    { "sender": "Maria", "text": "Oi!", "timestamp": 1797879835000 },
    { "sender": "Maria", "text": "Vai chegar que horas?", "timestamp": 1797879850000 }
  ],
  "actions": [
    { "actionId": "a3f19c21", "type": "reply", "title": "Responder", "freeForm": true }
  ],
  "canDismiss": true,
  "postedAt": 1797879850000
}
```

`messages` traz no máximo as últimas 5. `text` é truncado em 1.000 caracteres. `actionId` é efêmero: vale enquanto a notificação existir no celular.

### `action.result`

`status`: `delivered` | `expired` | `not_found` | `error`.

`delivered` significa "o `PendingIntent` foi aceito pelo app". Não é confirmação de que a mensagem chegou ao destinatário.

### `clipboard.send`

```json
{
  "text": "texto copiado",
  "hash": "sha256 em hex",
  "ts": 1797880000000,
  "contentType": "text/plain"
}
```

- Só texto sem formatação (`text/plain`). Limite de 16 KB em UTF-8.
- `hash` é SHA-256 do texto, para deduplicar. Quem recebe responde `clipboard.ack` com `msgId` do quadro e `status`: `ok`, `ignored` ou `too_large`.
- O texto só trafega dentro do TLS e nunca vai para log ou banco.
- O envio é manual (o Android 10+ só deixa ler o clipboard com foco). O recebimento pode copiar automaticamente para o clipboard local.

## Reconexão e sincronização

1. O tablet descobre o celular: broadcast UDP `ressoa.discover` na porta 47821, com resposta em JSON. Se não houver resposta, tenta o último IP salvo.
2. Abre o TLS com o hash fixado. Certificado diferente = falha e nova tentativa.
3. Envia `hello`; ao receber `hello`, o tablet envia `sync.request`.
4. O celular responde `sync.snapshot` com as notificações ativas (respeitando a lista de apps bloqueados). O tablet cancela o que não está no snapshot e mostra o que está.
5. Enquanto o socket viver, o celular envia `notification.post` a cada notificação e `notification.remove` quando ela some.

Não há fila. O que não foi entregue com o canal aberto é descartado; o snapshot cobre o estado atual.

## Pareamento

```
Celular                                   Tablet
  gera codigo (8 chars, 2 min)
  sobe servidor em modo "aceita qualquer certificado"
  publica broadcast (pairing: true)
                                      procura o celular
                                      abre TLS, guarda o hash do certificado
                                      proof = HMAC-SHA256(codigo, "pair|deviceId|hashDoCelular")
        <----------- pair.request {deviceId, name, proof}
  confere o HMAC
  sas = 6 digitos de HMAC(codigo, hashes ordenados)
        ----------- pair.challenge {sas} -------->
                                      confere o sas com o calculo local
  usuario compara os numeros nas duas telas
  usuario confirma no celular
        <----------- pair.accept {deviceId, name, keyHash}
  salva o hash do tablet                salva o hash do celular
  fecha a janela e o servidor           fecha a conexao
```

- A janela de pareamento aceita qualquer certificado **de propósito**: é o momento em que cada lado aprende a chave do outro. O que autentica é a prova HMAC com o código + a comparação dos 6 dígitos.
- Limite de 5 tentativas por janela, 2 minutos de validade, um código por vez.
- Depois do pareamento, os dois reconectam em modo estrito: só o hash pareado é aceito.

## Notas de segurança

- TLS 1.3 (com TLS 1.2 de reserva) e `needClientAuth`.
- Sem texto claro na rede: o TCP só existe dentro do TLS.
- Nada é registrado em log com texto de mensagem.
