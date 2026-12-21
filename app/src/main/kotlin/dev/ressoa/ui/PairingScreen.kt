package dev.ressoa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ressoa.core.Role
import dev.ressoa.pair.PairingState
import kotlinx.coroutines.delay

@Composable
fun PairingScreen(vm: RessoaViewModel, snapshot: Snapshot) {
    val pairing by vm.pairing.collectAsState()
    if (snapshot.role == Role.SOURCE) {
        SourcePairing(vm, pairing)
    } else {
        TargetPairing(vm, pairing)
    }
}

@Composable
private fun SourcePairing(vm: RessoaViewModel, pairing: PairingState) {
    val context = LocalContext.current
    var hasAccess by remember { mutableStateOf(hasNotificationAccess(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            hasAccess = hasNotificationAccess(context)
            delay(1500)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Parear o tablet", "Dois passos rápidos, uma vez só.")

        InfoCard(
            "1. Dê acesso às notificações",
            if (hasAccess) "Pronto. O celular já está lendo as notificações." else "Sem isso, nada é espelhado.",
        )
        if (!hasAccess) {
            Button(
                onClick = { openNotificationAccess(context) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            ) { Text("Abrir configurações") }
        }
        Spacer(Modifier.height(4.dp))

        InfoCard("2. Mostre o código no tablet", "No tablet, escolha “Este é o tablet” e digite o código abaixo.")

        if (!pairing.active && !pairing.done) {
            Button(
                onClick = { vm.generateCode() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            ) { Text("Gerar código") }
        }

        if (pairing.active) {
            val remaining by remainingSeconds(pairing.expiresAt)
            Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Código", style = MaterialTheme.typography.labelLarge)
                    Text(
                        pairing.code.chunked(4).joinToString(" "),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "Vale por $remaining s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
            }
        }

        if (pairing.waitingConfirm && pairing.sas.isNotEmpty()) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Confira este número no tablet:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        pairing.sas.chunked(3).joinToString(" "),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp,
                    )
                    Text(
                        "Se o tablet mostra o mesmo número, confirme. Se não, cancele.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                    Button(
                        onClick = { vm.confirmPairing() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Confere, parear") }
                    OutlinedButton(
                        onClick = { vm.cancelPairing() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Não confere") }
                }
            }
        }

        if (pairing.error.isNotEmpty()) {
            Text(
                pairing.error,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        if (pairing.active && !pairing.waitingConfirm) {
            Text(
                "O tablet precisa estar na mesma rede Wi-Fi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun TargetPairing(vm: RessoaViewModel, pairing: PairingState) {
    var code by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Parear com o celular", "Digite o código que aparece na tela do celular.")

        OutlinedTextField(
            value = code,
            onValueChange = { value -> code = value.uppercase().filter { it.isLetterOrDigit() }.take(8) },
            label = { Text("Código de 8 caracteres") },
            singleLine = true,
            enabled = !pairing.active,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        )

        Button(
            onClick = { vm.pairAsTarget(code) },
            enabled = code.length == 8 && !pairing.active,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        ) { Text(if (pairing.active) "Procurando o celular…" else "Parear") }

        InfoCard(
            "Como funciona",
            "O tablet procura o celular na rede local. Depois, os dois mostram o mesmo número de 6 dígitos. Confirme no celular.",
        )

        if (pairing.sas.isNotEmpty()) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Este número deve aparecer no celular:", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        pairing.sas.chunked(3).joinToString(" "),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp,
                    )
                    Text(
                        "Agora toque em “Confere, parear” no celular.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                }
            }
        }

        if (pairing.error.isNotEmpty()) {
            Text(
                pairing.error,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

@Composable
private fun remainingSeconds(expiresAt: Long): androidx.compose.runtime.State<Long> = produceState(
    initialValue = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L),
) {
    while (true) {
        value = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
        delay(500)
    }
}
