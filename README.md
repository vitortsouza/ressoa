# Ressoa

Espelha as notificações do celular no tablet e deixa você responder por lá. Só na rede de casa: sem servidor, sem conta, sem loja, sem custo.

![estado](https://img.shields.io/badge/vers%C3%A3o-0.2.0-blue) ![Android](https://img.shields.io/badge/Android-8.0%2B-green)

## O que faz

- Mostra no tablet as notificações dos apps que você escolher.
- Deixa responder do tablet, e o texto chega na conversa original do celular.
- Dispensar no tablet remove no celular; ler no celular remove do tablet.
- **Clipboard** opcional: copie um texto num aparelho e cole no outro. Desligado por padrão.
- **Pausa** com um toque (botão na home, atalho nas configurações rápidas ou na notificação do serviço).
- Reconecta sozinho quando o IP muda, o Wi-Fi cai ou o roteador reinicia.

## O que não faz

- Não funciona fora da sua rede (a não ser com uma VPN, como o Tailscale).
- Não responde em app que não oferece a ação "Responder" na notificação. Nesse caso só espelha.
- Não mostra mídia, áudio ou figurinha.
- Não lê o histórico da conversa. Só o que a notificação mostra.
- Não substitui o celular: as ações não podem ser abertas remotamente.

## Requisitos

- Dois aparelhos Android 8.0 ou mais novo, na mesma rede Wi-Fi.
- Para compilar: JDK 17 e Android SDK 35. O projeto foi feito para WSL (Ubuntu 22.04).

## Compilar e instalar

```bash
# na raiz do projeto
bash ./gradlew assembleDebug

# instale o mesmo APK nos dois aparelhos
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O APK de debug vai em `app/build/outputs/apk/debug/app-debug.apk`. Instale o **mesmo** APK nos dois aparelhos.

## Como usar

1. **No celular**: abra o app, toque em **Este é o celular**, dê o **acesso a notificações** e toque em **Gerar código**.
2. **No tablet**: toque em **Este é o tablet**, digite o código de 8 caracteres.
3. Os dois mostram o mesmo número de 6 dígitos. Se bater, toque em **Confere, parear** no celular.
4. Pronto. A home mostra **Ativo**.

Para pausar quando estiver com os dois aparelhos na mão: botão **Pausar espelhamento** na home, ou o atalho **Pausar espelhamento** nas configurações rápidas do Android.

### Clipboard

1. Na home, ligue **Compartilhar clipboard** nos dois aparelhos.
2. Copie um texto e toque em **Enviar texto copiado** (botão da home ou atalho **Enviar texto copiado** nas configurações rápidas).
3. No outro aparelho o texto entra no clipboard e aparece a notificação **Texto recebido** com a ação **Copiar**.

O envio é manual porque o Android 10 ou mais novo só deixa um app ler o clipboard quando ele tem foco na tela. O recebimento é automático. Só texto sem formatação, até 16 KB. O texto não é gravado em log nem em banco. Se quiser copiar sem tocar no outro aparelho, use **Copiar ao receber** (padrão ligado). Se quiser enviar sozinho enquanto o Ressoa está na tela, ligue **Enviar ao copiar com o app aberto** (padrão desligado).

## Estrutura

```
app/src/main/kotlin/dev/ressoa/
├── core/        protocolo, TLS, descoberta na rede, preferencias, log
├── source/      motor do celular: listener, mapeamento, execucao da resposta
├── target/      motor do tablet: notificacao espelhada, resposta, dispensa
├── pair/        pareamento por codigo + confirmacao de 6 digitos
├── clipboard/   envio e recebimento de texto do clipboard
└── ui/          Compose: onboarding, pareamento, home, apps, diagnostico
```

Detalhes em [docs/ARQUITETURA.md](docs/ARQUITETURA.md), [docs/PROTOCOLO.md](docs/PROTOCOLO.md) e [docs/PLANO_CLIPBOARD.md](docs/PLANO_CLIPBOARD.md).

## Segurança

- Cada aparelho gera **sua própria chave e certificado** na primeira execução, guardados no armazenamento privado do app.
- A conexão é **TLS 1.3** com **certificado fixado**: cada lado só aceita o certificado do aparelho que foi pareado.
- O pareamento usa um código de 8 caracteres com validade de 2 minutos e um número de 6 dígitos que você compara nas duas telas.
- Nada sai da rede local. Sem telemetria. `allowBackup=false`.
- O texto das mensagens **não** é gravado em banco. Só fica na memória e na notificação.
- O texto do clipboard também não é gravado em log nem em banco. A notificação de clipboard é privada na tela bloqueada. O clipboard pode conter senha: use com cuidado.

## Diferenças em relação ao esboço de planejamento

| Esboço | Implementado | Por quê |
|--------|--------------|---------|
| Pareamento por QR | Código de 8 caracteres digitado | Sem câmera, sem permissão de câmera, menos código. O número de 6 dígitos continua confirmando. |
| mDNS + broadcast | Broadcast UDP + último IP | `NsdManager` é instável em vários roteadores. O broadcast cobre o mesmo caso e é simples. |
| Fila persistente com TTL | Sem fila; `sync.snapshot` ao reconectar | Notificação atrasada não deve chegar. O que ainda existe aparece na hora da reconexão. |
| Relay + FCM | Nada | Você pediu só rede local e custo zero. |
| Room | SharedPreferences + memória | Um par, poucos dados. Sem banco, sem migração. |

## Problemas comuns

| Sintoma | O que fazer |
|---------|-------------|
| "Não achei o celular" | Confira se os dois estão no mesmo Wi-Fi. Desligue a rede de convidados. Alguns roteadores isolam aparelhos: desligue o *client isolation*. |
| Para de receber com a tela apagada | Tire o Ressoa da otimização de bateria: Configurações > Apps > Ressoa > Bateria > Sem restrições. Xiaomi: autostart + cadeado nos recentes. |
| "Acesso a notificações" cinza | Android 13+: Info do app > ⋮ > Permitir configurações restritas. Depois ligue o acesso. |
| Resposta diz "a notificação expirou" | A notificação mudou ou foi lida no celular. Responda por lá. |
| "Enviar texto copiado" não acha texto | Ligue **Compartilhar clipboard**, deixe o app em primeiro plano ou use o atalho. Android 10+ só lê o clipboard com foco. |
| Texto recebido não entrou no clipboard | Ligue **Copiar ao receber** ou toque em **Copiar** na notificação. |
| O IP muda todo dia | O app procura o par de novo a cada reconexão. Se quiser fixar, use reserva de DHCP no roteador. |

## Licença

Uso pessoal. Sem licença definida.
