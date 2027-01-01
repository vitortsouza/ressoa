package dev.ressoa.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import dev.ressoa.Runner
import dev.ressoa.core.ChannelState
import dev.ressoa.core.Role

fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

fun openNotificationAccess(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
fun RessoaRoot(vm: RessoaViewModel) {
    val snapshot by vm.snapshot.collectAsState()
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        when {
            snapshot.role == Role.UNSET -> RoleScreen(onChoose = { role -> vm.chooseRole(role) })
            !snapshot.paired -> PairingScreen(vm, snapshot)
            else -> HomeScreen(vm, snapshot)
        }
    }
}

@Composable
private fun RoleScreen(onChoose: (Role) -> Unit) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Ressoa",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Text(
            "Veja e responda as notificações do celular no tablet. Só na sua rede de casa.",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))

        Text(
            "Qual é este aparelho?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        Card(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clickable { onChoose(Role.SOURCE) },
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Este é o celular", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Ele lê as notificações e envia as respostas que você escrever no tablet.")
            }
        }

        Card(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clickable {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    onChoose(Role.TARGET)
                },
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Este é o tablet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Ele mostra as notificações do celular e deixa você responder daqui.")
            }
        }

        Text(
            "O papel fica fixo. Para trocar, despareie.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(1.dp))
        Text(
            context.packageName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

@Composable
private fun HomeScreen(vm: RessoaViewModel, snapshot: Snapshot) {
    val hubState by vm.hubState.collectAsState()
    var tab by remember { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        Text(
            "Ressoa",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        )

        Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    statusLabel(snapshot.paused, hubState),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (snapshot.paused) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f) else MaterialTheme.colorScheme.primary,
                )
                Text(
                    statusHint(snapshot, hubState),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { vm.setPaused(!snapshot.paused) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (snapshot.paused) "Retomar espelhamento" else "Pausar espelhamento")
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabButton("Início", tab == 0) { tab = 0 }
            TabButton("Apps", tab == 1) { tab = 1 }
            TabButton("Diagnóstico", tab == 2) { tab = 2 }
        }

        when (tab) {
            0 -> HomeTab(vm, snapshot)
            1 -> AppsTab(vm)
            else -> DiagnosticsTab(vm, snapshot)
        }
    }
}

@Composable
private fun TabButton(label: String, active: Boolean, onClick: () -> Unit) {
    Card(Modifier.clickable(onClick = onClick)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun HomeTab(vm: RessoaViewModel, snapshot: Snapshot) {
    val context = LocalContext.current
    val hubState by vm.hubState.collectAsState()
    var hasAccess by remember { mutableStateOf(hasNotificationAccess(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            hasAccess = hasNotificationAccess(context)
            kotlinx.coroutines.delay(2000)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        InfoCard(
            "Aparelho pareado",
            "${snapshot.peerName.ifBlank { "sem nome" }} · ${if (snapshot.role == Role.SOURCE) "celular que envia" else "tablet que recebe"}",
        )

        if (snapshot.role == Role.SOURCE) {
            InfoCard(
                if (hasAccess) "Acesso a notificações ligado" else "Acesso a notificações desligado",
                if (hasAccess) {
                    "O celular está lendo as notificações."
                } else {
                    "Sem esse acesso, nada é espelhado. Toque no botão abaixo e ligue o Ressoa."
                },
            )
            if (!hasAccess) {
                Button(
                    onClick = { openNotificationAccess(context) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) { Text("Abrir configurações") }
            }
        } else {
            InfoCard(
                "Bateria",
                "Se o tablet parar de receber com a tela apagada, tire o Ressoa da otimização de bateria nas configurações do Android.",
            )
        }

        ClipboardCard(vm, snapshot, connected = hubState is ChannelState.Connected)

        val lastSeen = snapshot.lastSeenAt
        InfoCard("Último contato", if (lastSeen > 0) timeOf(lastSeen) else "ainda não conectou")

        OutlinedButton(
            onClick = { vm.unpair() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        ) { Text("Desparear este aparelho") }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ClipboardCard(vm: RessoaViewModel, snapshot: Snapshot, connected: Boolean) {
    val context = LocalContext.current
    val message by vm.clipboardMessage.collectAsState()
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.consumeClipboardMessage()
        }
    }
    Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Clipboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Copie num aparelho e cole no outro. O recebimento e automatico; o envio e por um toque.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            )
            SwitchRow("Compartilhar clipboard", snapshot.clipboardEnabled) { vm.setClipboardEnabled(it) }
            if (snapshot.clipboardEnabled) {
                SwitchRow("Copiar ao receber", snapshot.clipboardAutoCopy) { vm.setClipboardAutoCopy(it) }
                SwitchRow("Enviar ao copiar com o app aberto", snapshot.clipboardAutoSend) { vm.setClipboardAutoSend(it) }
                Button(
                    onClick = { vm.sendClipboard() },
                    enabled = connected && !snapshot.paused,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Enviar texto copiado") }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, modifier = Modifier.padding(end = 12.dp))
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AppsTab(vm: RessoaViewModel) {
    val apps by vm.apps.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "Ligue o que deve aparecer no tablet. Apps que nunca mandaram notificação ficam fora da lista.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        if (apps.isEmpty()) {
            InfoCard("Nada ainda", "Quando uma notificação chegar, o app aparece aqui.")
        } else {
            apps.forEach { app ->
                Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.padding(end = 12.dp)) {
                            Text(app.label, fontWeight = FontWeight.Medium)
                            Text(
                                app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = !app.blocked,
                            onCheckedChange = { vm.setBlocked(app.packageName, !it) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DiagnosticsTab(vm: RessoaViewModel, snapshot: Snapshot) {
    val lines by vm.lines.collectAsState()
    val hubState by vm.hubState.collectAsState()
    val sent by vm.sentCount.collectAsState()
    val replied by vm.replyCount.collectAsState()
    val received by vm.receivedCount.collectAsState()
    val clipSent by vm.clipboardSent.collectAsState()
    val clipReceived by vm.clipboardReceived.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SectionBox {
            KeyValue("Papel", if (snapshot.role == Role.SOURCE) "celular" else "tablet")
            KeyValue("Canal", stateName(hubState))
            KeyValue("Meu aparelho", snapshot.deviceName)
            KeyValue("Par", snapshot.peerName.ifBlank { "-" })
            KeyValue("Pausado", if (snapshot.paused) "sim" else "não")
            KeyValue("Último contato", timeOf(snapshot.lastSeenAt))
            DividerLine()
            KeyValue("Enviadas", sent.toString())
            KeyValue("Respondidas", replied.toString())
            KeyValue("Recebidas", received.toString())
            KeyValue("Clipboard enviados", clipSent.toString())
            KeyValue("Clipboard recebidos", clipReceived.toString())
        }

        SectionBox {
            Text("Eventos", fontWeight = FontWeight.SemiBold)
            if (lines.isEmpty()) {
                Text("Sem eventos.", style = MaterialTheme.typography.bodySmall)
            }
            lines.take(40).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(line.time(), style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
                    Text(line.text, style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun statusLabel(paused: Boolean, state: ChannelState): String = when {
    paused -> "Pausado"
    state is ChannelState.Connected -> "Ativo"
    state is ChannelState.Listening -> "Escutando"
    state is ChannelState.Connecting || state is ChannelState.Waiting -> "Procurando"
    else -> "Parado"
}

private fun stateName(state: ChannelState): String = when (state) {
    is ChannelState.Idle -> "parado"
    is ChannelState.Listening -> "escutando"
    is ChannelState.Connecting -> "conectando"
    is ChannelState.Waiting -> "aguardando"
    is ChannelState.Connected -> "conectado"
    is ChannelState.Paused -> "pausado"
}

private fun statusHint(snapshot: Snapshot, state: ChannelState): String = when {
    snapshot.paused -> "Nada será espelhado enquanto estiver pausado."
    state is ChannelState.Connected -> "Conectado ao ${snapshot.peerName.ifBlank { "outro aparelho" }}."
    snapshot.role == Role.SOURCE -> "Aguardando o tablet na rede."
    state is ChannelState.Waiting -> "Não achei o celular. Confira se os dois estão no mesmo Wi-Fi."
    else -> "Procurando o celular na rede."
}
