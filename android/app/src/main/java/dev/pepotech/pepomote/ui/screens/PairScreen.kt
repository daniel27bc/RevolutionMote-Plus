package dev.pepotech.pepomote.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import dev.pepotech.pepomote.net.Discovery
import dev.pepotech.pepomote.net.PairList
import dev.pepotech.pepomote.net.PairStore
import dev.pepotech.pepomote.net.Pairing
import dev.pepotech.pepomote.net.ReceiverInfo
import dev.pepotech.pepomote.net.ReverseHost
import dev.pepotech.pepomote.net.ReversePin
import dev.pepotech.pepomote.server.ServerNetworks
import dev.pepotech.pepomote.ui.theme.PepoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.res.stringResource
import dev.pepotech.pepomote.R

/**
 * Conectar: dispositivos guardados, QR, código de PC/Android y enlace compartido.
 * Los receptores descubiertos abren la entrada de código al tocarlos.
 * `reason` (no null) = se llega aquí porque el receptor no responde o ya no
 * reconoce el emparejamiento: se explica arriba, en rojo.
 */
@Composable
fun PairScreen(
    onScanQr: () -> Unit,
    onBack: () -> Unit,
    reason: String? = null,
    saved: List<Pairing> = emptyList(),
    currentToken: String? = null,
    /** Token del PC con el que hay enlace vivo ahora mismo (null = ninguno): sale en verde sin esperar al sondeo. */
    linkedToken: String? = null,
    onChoose: (Pairing) -> Unit = {},
    onForget: (Pairing) -> Unit = {},
    onDiscovered: (ReceiverInfo, String) -> Unit = { _, _ -> },
    onPairLink: (String) -> Unit = {},
    discoverReceivers: () -> Flow<List<ReceiverInfo>> = { Discovery.scan() },
    usb: Boolean = false,
    suggestReverse: Boolean = false,
    onReverseAccepted: (ReverseHost.Accepted) -> Unit = {},
) {
    var receivers by remember { mutableStateOf(listOf<ReceiverInfo>()) }
    var scanning by remember { mutableStateOf(true) }
    var forgetting by remember { mutableStateOf<Pairing?>(null) }
    var pairingReceiver by rememberSaveable(stateSaver = ReceiverInfoSaver) { mutableStateOf<ReceiverInfo?>(null) }
    var pairCode by rememberSaveable { mutableStateOf("") }
    var enteringCode by rememberSaveable { mutableStateOf(false) }
    var enteringLink by rememberSaveable { mutableStateOf(false) }
    var waitingReverse by rememberSaveable { mutableStateOf(false) }
    var pairLink by rememberSaveable { mutableStateOf("") }
    var invalidLink by rememberSaveable { mutableStateOf(false) }

    // A modal owns the user's next action; resume discovery after it closes.
    // Cada sondeo va enseñando lo que encuentra según contesta (el PC de al
    // lado, en decenas de ms) y solo al acabar quita lo que ya no contesta.
    LaunchedEffect(enteringLink, pairingReceiver, forgetting, waitingReverse) {
        if (enteringLink || pairingReceiver != null || forgetting != null || waitingReverse) return@LaunchedEffect
        while (true) {
            scanning = true
            var complete = emptyList<ReceiverInfo>()
            discoverReceivers().collect { seen ->
                complete = seen
                receivers = PairList.merge(receivers, seen)
            }
            receivers = complete
            scanning = false
            delay(2500)
        }
    }

    fun backFromCode() {
        if (pairingReceiver != null) { pairingReceiver = null; pairCode = "" }
        else enteringCode = false
    }
    BackHandler(enteringLink || enteringCode || waitingReverse) {
        when {
            waitingReverse -> waitingReverse = false
            enteringLink -> enteringLink = false
            else -> backFromCode()
        }
    }
    if (waitingReverse) {
        ReverseWaitingView(
            onBack = { waitingReverse = false },
            onAccepted = { accepted ->
                waitingReverse = false
                onReverseAccepted(accepted)
            }
        )
        return
    }
    if (enteringCode) {
        PairCodeScreen(
            receivers = receivers, scanning = scanning, selected = pairingReceiver, code = pairCode,
            onSelect = { pairingReceiver = it; pairCode = "" },
            onCodeChange = { pairCode = it.filter { c -> c in '0'..'9' }.take(6) },
            onBack = { backFromCode() }, onScanQr = onScanQr,
            onConnect = {
                pairingReceiver?.let { onDiscovered(it, pairCode) }
                pairingReceiver = null; enteringCode = false; pairCode = ""
            }
        )
        return
    }
    if (enteringLink) {
        Column(Modifier.fillMaxSize().background(PepoColors.Background).statusBarsPadding()
            .navigationBarsPadding().displayCutoutPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pair_enter_link), style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = { enteringLink = false }) { Text(stringResource(R.string.back)) }
            }
            Text(stringResource(R.string.pair_link_hint), color = PepoColors.Text)
            OutlinedTextField(value = pairLink, onValueChange = { pairLink = it.take(4096); invalidLink = false },
                modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.pair_link_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), singleLine = true, isError = invalidLink)
            if (invalidLink) Text(stringResource(R.string.pair_link_invalid), color = PepoColors.Error)
            Button(enabled = pairLink.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                val value = pairLink.trim()
                if (PairStore.parsePairUrl(value) == null) invalidLink = true
                else { enteringLink = false; pairLink = ""; onPairLink(value) }
            }) { Text(stringResource(R.string.channel_connect)) }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PepoColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(when {
                usb -> R.string.usb_title
                reason != null -> R.string.pair_title_other
                else -> R.string.channel_connect
            }),
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            stringResource(when {
                usb -> R.string.usb_instructions
                saved.isEmpty() -> R.string.pair_sub_scan
                else -> R.string.pair_sub_saved
            }),
            style = MaterialTheme.typography.bodyMedium
        )
        if (reason != null) {
            Spacer(Modifier.height(14.dp))
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = PepoColors.Card),
                border = BorderStroke(1.5.dp, PepoColors.Error),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        reason,
                        style = MaterialTheme.typography.bodyMedium.copy(color = PepoColors.Text)
                    )
                    if (suggestReverse && !usb) {
                        OutlinedButton(
                            onClick = { waitingReverse = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.reverse_mode_try))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        val unknown = PairList.unknown(receivers, saved)
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (saved.isNotEmpty()) {
                item { Text(stringResource(R.string.your_pcs), style = MaterialTheme.typography.titleMedium) }
                items(saved, key = { it.token }) { p ->
                    SavedPcCard(
                        p,
                        current = p.token == currentToken,
                        online = PairList.isOnline(p, receivers, linkedToken),
                        onClick = {
                            if (PairList.isTemporaryCode(p)) {
                                pairCode = ""
                                pairingReceiver = ReceiverInfo(p.pcName, p.host, p.port, p.platform)
                                enteringCode = true
                            } else onChoose(p)
                        },
                        onLongClick = { forgetting = p }
                    )
                }
                item { Spacer(Modifier.height(4.dp)) }
            }
            item {
                Button(
                    onClick = onScanQr,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = PepoColors.Blue)
                ) {
                    Text(
                        if (saved.isEmpty()) stringResource(R.string.scan_qr) else stringResource(R.string.scan_qr_other),
                        style = MaterialTheme.typography.titleMedium.copy(color = PepoColors.OnAccent)
                    )
                }
            }
            item {
                OutlinedButton(onClick = { enteringCode = true }, modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = MaterialTheme.shapes.medium) {
                    Text(stringResource(R.string.pair_with_code), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    when {
                        scanning && receivers.isEmpty() -> stringResource(R.string.searching)
                        unknown.isEmpty() && saved.isEmpty() -> stringResource(R.string.no_receivers)
                        unknown.isEmpty() -> stringResource(R.string.no_new_pcs)
                        else -> stringResource(R.string.on_your_network)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            items(unknown) { r ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        pairCode = ""
                        pairingReceiver = r
                        enteringCode = true
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = PepoColors.Card),
                    border = BorderStroke(1.5.dp, PepoColors.CardBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(modifier = Modifier.padding(16.dp)) {
                        Column {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(if (r.platform == "android") R.string.android_receiver_hint else R.string.receiver_hint, "${r.host}:${r.tcpPort}"),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.pair_link_optional), style = MaterialTheme.typography.bodySmall,
                    color = PepoColors.TextDim)
                TextButton(onClick = { enteringLink = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.pair_enter_link))
                }
                if (!usb) {
                    OutlinedButton(
                        onClick = { waitingReverse = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(stringResource(R.string.reverse_mode_button))
                    }
                }
            }
        }

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.back), color = PepoColors.TextDim)
        }
        Spacer(Modifier.height(16.dp))
    }

    forgetting?.let { p ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            containerColor = PepoColors.Card,
            title = { Text(stringResource(R.string.forget_title, p.pcName), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    stringResource(R.string.forget_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onForget(p)
                    forgetting = null
                }) { Text(stringResource(R.string.forget), color = PepoColors.Error) }
            },
            dismissButton = {
                TextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.cancel), color = PepoColors.TextDim) }
            }
        )
    }
}

/**
 * Pantalla de espera del Modo B (experimental): levanta un [ReverseHost] local
 * y muestra la IP LAN del móvil + PIN de un solo uso para introducirlos en el PC.
 */
@Composable
private fun ReverseWaitingView(
    onBack: () -> Unit,
    onAccepted: (ReverseHost.Accepted) -> Unit
) {
    val context = LocalContext.current
    var session by remember { mutableIntStateOf(0) }
    var pin by remember(session) { mutableStateOf(ReversePin.generate()) }
    var listenPort by remember(session) { mutableIntStateOf(ReversePin.DEFAULT_PORT) }
    var lockedOut by remember(session) { mutableStateOf(false) }
    var localIp by remember { mutableStateOf(ServerNetworks.addresses(context).local.firstOrNull()) }

    LaunchedEffect(session) {
        while (true) {
            localIp = ServerNetworks.addresses(context).local.firstOrNull()
            delay(3000)
        }
    }

    DisposableEffect(session, pin) {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val host = ReverseHost(
            pin = pin,
            onAccepted = { accepted ->
                mainHandler.post { onAccepted(accepted) }
            },
            onFailed = {
                mainHandler.post { lockedOut = true }
            }
        )
        listenPort = host.listenPort
        onDispose { host.close() }
    }

    val ipDisplay = when {
        localIp == null -> stringResource(R.string.reverse_mode_no_ip)
        listenPort == ReversePin.DEFAULT_PORT -> localIp!!
        else -> "${localIp!!}:$listenPort"
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(PepoColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.reverse_mode_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text(stringResource(R.string.cancel)) }
        }
        Text(stringResource(R.string.reverse_mode_hint), style = MaterialTheme.typography.bodyMedium)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = PepoColors.Card),
            border = BorderStroke(1.5.dp, PepoColors.Blue),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.reverse_mode_ip_label), style = MaterialTheme.typography.labelLarge, color = PepoColors.TextDim)
                Text(ipDisplay, style = MaterialTheme.typography.headlineMedium, color = PepoColors.Text)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.reverse_mode_pin_label), style = MaterialTheme.typography.labelLarge, color = PepoColors.TextDim)
                Text(pin, style = MaterialTheme.typography.displayMedium, color = PepoColors.Blue)
                Text(
                    stringResource(if (lockedOut) R.string.reverse_mode_locked else R.string.reverse_mode_waiting),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (lockedOut) PepoColors.Error else PepoColors.TextDim
                )
            }
        }

        OutlinedButton(
            onClick = { session++ },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.reverse_mode_new_pin))
        }

        Text(
            stringResource(R.string.reverse_mode_note),
            style = MaterialTheme.typography.bodySmall,
            color = PepoColors.TextDim
        )
    }
}

/** Un PC guardado: punto verde si se ve en la red, borde azul si es el actual. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SavedPcCard(
    p: Pairing,
    current: Boolean,
    online: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = PepoColors.Card),
        border = BorderStroke(1.5.dp, if (current) PepoColors.Blue else PepoColors.CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(if (online) PepoColors.Ok else PepoColors.TextDim, CircleShape)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.pcName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    if (online) stringResource(R.string.pc_online, "${p.host}:${p.port}") else "${p.host}:${p.port}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            if (current) {
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.current), style = MaterialTheme.typography.bodyMedium.copy(color = PepoColors.Blue), maxLines = 1)
            }
        }
    }
}
