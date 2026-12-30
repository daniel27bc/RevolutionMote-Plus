package dev.pepotech.pepomote.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.net.MicrophoneClient
import dev.pepotech.pepomote.net.MicrophoneEndpoint
import dev.pepotech.pepomote.service.LinkState
import dev.pepotech.pepomote.service.UiLink
import dev.pepotech.pepomote.ui.components.Ico
import dev.pepotech.pepomote.ui.theme.PepoColors

@Composable
internal fun MicrophoneScreen(foreground: Boolean, onExit: () -> Unit) {
    val context = LocalContext.current
    val endpoint by LinkState.microphoneEndpoint.collectAsState()
    val link by LinkState.flow.collectAsState()
    var pendingPermission by remember { mutableStateOf<MicrophoneEndpoint?>(null) }
    var requested by remember { mutableStateOf<MicrophoneEndpoint?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    var level by remember { mutableFloatStateOf(0f) }
    // Falta VB-CABLE: el diálogo para instalarlo desde aquí (null = cerrado)
    var driver by remember { mutableStateOf<DriverStep?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val target = pendingPermission
        pendingPermission = null
        if (granted && target != null && target == LinkState.microphoneEndpoint.value) {
            requested = target
            status = R.string.microphone_connecting
        } else if (!granted) status = R.string.microphone_permission
    }
    LaunchedEffect(endpoint, foreground) {
        if (requested != null && (!foreground || endpoint != requested)) {
            requested = null
            level = 0f
            status = R.string.microphone_stopped
        }
    }
    DisposableEffect(requested, endpoint, foreground) {
        val target = requested
        var active = true
        val client = if (foreground && target != null && target == endpoint) {
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            MicrophoneClient(
                endpoint = target,
                onLevel = { rms ->
                    main.post {
                        if (active && requested == target) level = rms
                    }
                }
            ) { reply ->
                val result = reply.status
                main.post {
                    if (!active || requested != target || LinkState.microphoneEndpoint.value != target) return@post
                    if (result == "ready") {
                        status = R.string.microphone_live
                    } else {
                        requested = null
                        level = 0f
                        status = when (result) {
                            "driver_missing" -> R.string.microphone_driver_missing
                            "busy" -> R.string.microphone_busy
                            else -> R.string.microphone_error
                        }
                        if (result == "driver_missing") driver = DriverStep.Offer
                    }
                }
            }
        } else null
        onDispose {
            active = false
            level = 0f
            client?.close()
        }
    }

    // Instalar VB-CABLE en el PC: el receptor saca la ventana de permiso de
    // Windows y avisa al terminar. Con él ya puesto, el micrófono arranca solo.
    DisposableEffect(driver == DriverStep.Running, endpoint) {
        val target = endpoint
        var active = true
        val client = if (driver == DriverStep.Running && target != null) {
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            MicrophoneClient(target, install = true) { reply ->
                main.post {
                    if (!active || driver != DriverStep.Running) return@post
                    driver = when (reply.status) {
                        "installing" -> DriverStep.Running
                        "installed", "ready" -> {
                            requested = target
                            status = R.string.microphone_connecting
                            null
                        }
                        "restart" -> DriverStep.Done(R.string.microphone_restart)
                        "declined" -> DriverStep.Declined
                        "busy" -> DriverStep.Done(R.string.microphone_busy)
                        // Un receptor viejo no sabe instalar: a mano
                        "manual", "driver_missing" -> DriverStep.Manual(reply.path)
                        else -> DriverStep.Manual(null)
                    }
                }
            }
        } else null
        onDispose {
            active = false
            client?.close()
        }
    }

    val connected = link is UiLink.Connected
    val pcName = (link as? UiLink.Connected)?.pcName
    MicrophonePanel(
        available = foreground && endpoint != null && connected,
        connected = connected,
        running = requested != null,
        status = status,
        onConnect = {
            endpoint?.let { target ->
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    requested = target
                    status = R.string.microphone_connecting
                } else {
                    pendingPermission = target
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        onStop = {
            requested = null
            level = 0f
            status = R.string.microphone_stopped
        },
        onExit = {
            requested = null
            level = 0f
            onExit()
        },
        level = level,
        pcName = pcName
    )

    driver?.let { step ->
        DriverDialog(
            step = step,
            canInstall = endpoint != null && connected,
            onInstall = { driver = DriverStep.Running },
            onWeb = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://vb-audio.com/Cable/")))
                }
            },
            onDismiss = { if (step != DriverStep.Running) driver = null }
        )
    }
}

/** En qué punto está la instalación de VB-CABLE desde el móvil. */
internal sealed interface DriverStep {
    /** Falta: se ofrece instalarlo en el PC. */
    data object Offer : DriverStep
    /** El PC está con la ventana de permiso o instalando. */
    data object Running : DriverStep
    /** Se dijo que no al permiso de Windows: se puede volver a intentar. */
    data object Declined : DriverStep
    /** Terminó con este aviso (reiniciar el PC, otro móvil ocupado…). */
    data class Done(val message: Int) : DriverStep
    /** No se pudo solo: a mano, desde [folder] (ya abierta en el PC) o desde la web. */
    data class Manual(val folder: String?) : DriverStep
}

@Composable
internal fun DriverDialog(
    step: DriverStep,
    canInstall: Boolean,
    onInstall: () -> Unit,
    onWeb: () -> Unit,
    onDismiss: () -> Unit,
) {
    EditorDialog(onDismiss = onDismiss) {
        Text(
            stringResource(if (step is DriverStep.Manual) R.string.microphone_manual_title else R.string.microphone_driver_title),
            style = MaterialTheme.typography.titleLarge, color = PepoColors.Text
        )
        when (step) {
            DriverStep.Offer, DriverStep.Declined -> {
                if (step == DriverStep.Declined) Text(stringResource(R.string.microphone_declined), color = PepoColors.Warn)
                Text(stringResource(R.string.microphone_driver_help), color = PepoColors.TextDim)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.ed_done), color = PepoColors.TextDim)
                    }
                    Button(
                        onClick = onInstall,
                        enabled = canInstall,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PepoColors.Blue,
                            contentColor = PepoColors.OnAccent
                        )
                    ) {
                        Text(stringResource(R.string.microphone_install))
                    }
                }
            }
            DriverStep.Running -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), color = PepoColors.Blue, strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.microphone_installing), color = PepoColors.Text)
            }
            is DriverStep.Done -> {
                Text(stringResource(step.message), color = PepoColors.Text)
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.ed_done), color = PepoColors.Blue)
                }
            }
            is DriverStep.Manual -> {
                if (step.folder != null) {
                    Text(stringResource(R.string.microphone_manual_folder), color = PepoColors.TextDim)
                    Text(step.folder, color = PepoColors.Text, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(stringResource(R.string.microphone_manual_web), color = PepoColors.TextDim)
                }
                Text(stringResource(R.string.microphone_manual_steps), color = PepoColors.TextDim)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.ed_done), color = PepoColors.TextDim)
                    }
                    Button(
                        onClick = onWeb,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PepoColors.Blue,
                            contentColor = PepoColors.OnAccent
                        )
                    ) {
                        Text(stringResource(R.string.microphone_driver_web))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MicrophonePanel(
    available: Boolean,
    connected: Boolean,
    running: Boolean,
    status: Int?,
    onConnect: () -> Unit,
    onStop: () -> Unit,
    onExit: () -> Unit,
    level: Float = 0f,
    pcName: String? = null,
) {
    var showHelp by remember { mutableStateOf(false) }
    val isConnecting = running && status == R.string.microphone_connecting
    val isLive = running && !isConnecting
    val canToggle = running || available
    val pillShape = RoundedCornerShape(50)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PepoColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Cabecera minimalista de 1 fila: atrás, título y píldora discreta de estado
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onExit) {
                Icon(
                    painter = painterResource(R.drawable.ms_close),
                    contentDescription = stringResource(R.string.exit),
                    tint = PepoColors.Text,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.microphone_title),
                style = MaterialTheme.typography.titleLarge,
                color = PepoColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            val dotColor = when {
                isLive -> PepoColors.Error
                isConnecting -> PepoColors.Warn
                else -> PepoColors.TextDim
            }
            val badgeText = when {
                isLive -> stringResource(R.string.mic_live)
                isConnecting -> stringResource(R.string.microphone_connecting)
                else -> stringResource(R.string.mic_idle)
            }
            val badgeBorder = if (isLive) PepoColors.Error.copy(alpha = 0.4f) else PepoColors.CardBorder
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(PepoColors.Card, pillShape)
                    .border(1.dp, badgeBorder, pillShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(dotColor, CircleShape)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (isLive) PepoColors.Error else PepoColors.TextDim
                    ),
                    maxLines = 1
                )
            }
        }

        // Centro: botón circular limpio, etiqueta corta y vúmetro segmentado
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val buttonBorder = when {
                isLive -> PepoColors.Error
                isConnecting -> PepoColors.Warn
                available -> PepoColors.Blue
                else -> PepoColors.CardBorder
            }
            val iconTint = when {
                isLive -> PepoColors.Error
                isConnecting -> PepoColors.Warn
                available -> PepoColors.Blue
                else -> PepoColors.TextDim
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(132.dp)
                    .clip(CircleShape)
                    .background(PepoColors.Card, CircleShape)
                    .border(2.dp, buttonBorder, CircleShape)
                    .clickable(
                        enabled = canToggle,
                        role = Role.Button,
                        onClickLabel = stringResource(if (running) R.string.microphone_stop else R.string.microphone_connect),
                        onClick = if (running) onStop else onConnect
                    )
            ) {
                Icon(
                    painter = painterResource(R.drawable.ms_mic),
                    contentDescription = stringResource(if (running) R.string.microphone_stop else R.string.microphone_connect),
                    tint = iconTint,
                    modifier = Modifier.size(48.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            val hintText = when {
                running -> stringResource(R.string.mic_tap_to_mute)
                available -> stringResource(R.string.mic_tap_to_start)
                !connected -> stringResource(R.string.microphone_need_link)
                else -> stringResource(R.string.microphone_need_windows)
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.titleMedium,
                color = if (canToggle) PepoColors.Text else PepoColors.TextDim,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

            MicLevelMeter(
                level = if (isLive) level else 0f,
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .fillMaxWidth()
                    .height(24.dp)
            )

            // Avisos concretos (permiso denegado, ocupado, error) sin ensuciar el estado normal
            val extraStatus = status?.takeIf {
                it != R.string.microphone_live &&
                    it != R.string.microphone_connecting &&
                    it != R.string.microphone_stopped
            }
            if (extraStatus != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(extraStatus),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PepoColors.Error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 300.dp)
                )
            }
        }

        // Pie compacto: destino en el PC + botón de ayuda puntual
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val destination = if (!pcName.isNullOrBlank()) "$pcName · CABLE Output" else "CABLE Output"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .background(PepoColors.Card, pillShape)
                    .border(1.dp, PepoColors.CardBorder, pillShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Ico(R.drawable.ms_cable, PepoColors.TextDim, 16.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = destination,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PepoColors.TextDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { showHelp = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ms_info),
                    contentDescription = stringResource(R.string.microphone_title),
                    tint = PepoColors.TextDim,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    if (showHelp) {
        EditorDialog(onDismiss = { showHelp = false }) {
            Text(
                stringResource(R.string.microphone_title),
                style = MaterialTheme.typography.titleLarge,
                color = PepoColors.Text
            )
            Text(
                stringResource(R.string.microphone_select_input),
                color = PepoColors.TextDim
            )
            TextButton(onClick = { showHelp = false }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.ed_done), color = PepoColors.Blue)
            }
        }
    }
}

/** Vúmetro horizontal segmentado (22 barritas limpias animadas con el nivel RMS). */
@Composable
private fun MicLevelMeter(level: Float, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 70),
        label = "micLevel"
    )
    val blue = PepoColors.Blue
    val peak = PepoColors.Error
    val track = PepoColors.CardBorder
    Canvas(modifier = modifier) {
        val segments = 22
        val gap = size.width * 0.016f
        val barW = (size.width - gap * (segments - 1)) / segments
        val radius = CornerRadius(barW / 2f, barW / 2f)
        for (i in 0 until segments) {
            val threshold = (i + 0.5f) / segments
            val lit = animated >= threshold
            val color = when {
                !lit -> track
                i >= 18 -> peak
                else -> blue
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barW + gap), 0f),
                size = Size(barW, size.height),
                cornerRadius = radius
            )
        }
    }
}
