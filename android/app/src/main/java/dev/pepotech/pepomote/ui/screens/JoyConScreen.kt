package dev.pepotech.pepomote.ui.screens

import android.view.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.control.AppPrefs
import dev.pepotech.pepomote.control.ButtonState
import dev.pepotech.pepomote.net.PairStore
import dev.pepotech.pepomote.sensor.SenderKind
import dev.pepotech.pepomote.service.LinkForegroundService
import dev.pepotech.pepomote.service.LinkState
import dev.pepotech.pepomote.service.UiLink
import dev.pepotech.pepomote.ui.components.AnalogStick
import dev.pepotech.pepomote.ui.components.LocalPressRegistry
import dev.pepotech.pepomote.ui.components.NoticeBanner
import dev.pepotech.pepomote.ui.components.ReconnectingLabel
import dev.pepotech.pepomote.ui.components.RoundButton
import dev.pepotech.pepomote.ui.components.ShoulderButton
import dev.pepotech.pepomote.ui.components.TriggerZone
import dev.pepotech.pepomote.ui.components.UiScale
import dev.pepotech.pepomote.ui.components.rememberPressRegistry
import dev.pepotech.pepomote.ui.components.slideCanvas
import dev.pepotech.pepomote.ui.theme.PepoColors

private val JoyConRightAccent = Color(0xFFFF3C28)
private val JoyConLeftAccent = Color(0xFF0AB9E6)

/**
 * Un único Joy-Con en vertical para emuladores de Switch y Switch 2 (Lichii,
 * Eglantine, Eden-NX2, Eden). Pensado para sujetar el móvil con una mano
 * (p. ej. Switch 2 Sports Resort), elegir entre Joy-Con derecho o izquierdo y
 * usar varios móviles a la vez como jugadores independientes.
 *
 * Los sensores salen en vertical (`Surface.ROTATION_0`) por `SenderKind.SWITCH`
 * hacia el servidor DSU del receptor.
 */
@Composable
fun JoyConScreen(link: UiLink, onDisconnect: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val connected = link as? UiLink.Connected

    var localSide by remember { mutableStateOf(AppPrefs.joyConSide(context)) }
    LaunchedEffect(connected?.pad) {
        val pad = connected?.pad
        if (pad == LinkState.PAD_JOYCON_L || pad == LinkState.PAD_JOYCON_R) {
            localSide = pad
        }
    }
    val isLeft = localSide == LinkState.PAD_JOYCON_L
    val accent = if (isLeft) JoyConLeftAccent else JoyConRightAccent

    val selectSide: (String) -> Unit = { next ->
        localSide = next
        AppPrefs.setJoyConSide(context, next)
        AppPrefs.setPad(context, LinkState.MODE_SWITCH, next)
        ButtonState.setStick(0, 0)
        ButtonState.setStick2(0, 0)
        LinkState.sendPad?.invoke(next)
    }

    // Mantiene la pantalla encendida y el motor de sensores en modo Switch vertical
    DisposableEffect(connected) {
        view.keepScreenOn = true
        val engine = LinkState.motion
        if (engine != null) {
            engine.kind = SenderKind.SWITCH
            engine.rotation = Surface.ROTATION_0
            engine.reportFrameRotation = false
            engine.padAim = true
        }
        onDispose {
            view.keepScreenOn = false
            ButtonState.setStick(0, 0)
            ButtonState.setStick2(0, 0)
            LinkState.motion?.let {
                it.kind = SenderKind.WIIMOTE
                it.rotation = Surface.ROTATION_0
                it.reportFrameRotation = false
            }
        }
    }

    val press = rememberPressRegistry()
    DisposableEffect(press) { onDispose { press.releaseAll() } }

    CompositionLocalProvider(LocalPressRegistry provides press) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(PepoColors.Background)
                .statusBarsPadding()
                .displayCutoutPadding()
                .navigationBarsPadding()
                .slideCanvas()
        ) {
            val grow = UiScale.remote(maxWidth.value, maxHeight.value)
            val compact = maxHeight < 640.dp
            val btnSize = if (compact) 52.dp else 62.dp * grow
            val stickSize = if (compact) 144.dp else minOf(maxWidth * 0.46f, 176.dp * grow)
            val triggerHeight = if (compact) 60.dp else 76.dp * grow

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight()
                    .widthIn(max = 460.dp * grow)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(8.dp))
                JoyConHeader(
                    link = link,
                    isLeft = isLeft,
                    accent = accent,
                    onSelectSide = selectSide,
                    onDisconnect = onDisconnect
                )

                Spacer(Modifier.height(if (compact) 8.dp else 12.dp))

                // Hombro superior (R o L) + SL/SR laterales (en un Joy-Con único
                // reutilizan los bits del lado contrario que el receptor mapea a SL/SR)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShoulderButton(
                        label = "SL",
                        bit = if (isLeft) ButtonState.R else ButtonState.L,
                        width = 64.dp * grow,
                        height = 40.dp * grow,
                        textSize = 14
                    )
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        ShoulderButton(
                            label = if (isLeft) "L" else "R",
                            bit = if (isLeft) ButtonState.L else ButtonState.R,
                            width = 128.dp * grow,
                            height = 42.dp * grow,
                            textSize = 16
                        )
                    }
                    ShoulderButton(
                        label = "SR",
                        bit = if (isLeft) ButtonState.ZR else ButtonState.ZL,
                        width = 64.dp * grow,
                        height = 40.dp * grow,
                        textSize = 14
                    )
                }

                Spacer(Modifier.weight(1f))

                if (isLeft) {
                    // Joy-Con izquierdo en vertical: − arriba, stick arriba, cruceta abajo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShoulderButton(
                            label = "L3",
                            bit = ButtonState.STICK_L,
                            width = 56.dp * grow,
                            height = 36.dp * grow,
                            textSize = 13
                        )
                        RoundButton(
                            label = "−",
                            sizeDp = 42.dp * grow,
                            bit = ButtonState.MINUS,
                            background = PepoColors.Card,
                            pressedColor = accent
                        )
                    }
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    AnalogStick(stickSize) { x, y -> ButtonState.setStick(x, y) }
                    Spacer(Modifier.weight(1f))
                    JoyConDiamond(
                        topLabel = "▲", topBit = ButtonState.DPAD_UP,
                        bottomLabel = "▼", bottomBit = ButtonState.DPAD_DOWN,
                        leftLabel = "◀", leftBit = ButtonState.DPAD_LEFT,
                        rightLabel = "▶", rightBit = ButtonState.DPAD_RIGHT,
                        btnSize = btnSize,
                        accent = accent
                    )
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        ShoulderButton(
                            label = stringResource(R.string.joycon_capture_short),
                            bit = ButtonState.SCREEN,
                            width = 88.dp * grow,
                            height = 36.dp * grow,
                            textSize = 13
                        )
                    }
                } else {
                    // Joy-Con derecho en vertical: + arriba, X/A/B/Y arriba, stick abajo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RoundButton(
                            label = "+",
                            sizeDp = 42.dp * grow,
                            bit = ButtonState.PLUS,
                            background = PepoColors.Card,
                            pressedColor = accent
                        )
                        ShoulderButton(
                            label = "R3",
                            bit = ButtonState.STICK_R,
                            width = 56.dp * grow,
                            height = 36.dp * grow,
                            textSize = 13
                        )
                    }
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    JoyConDiamond(
                        topLabel = "X", topBit = ButtonState.X,
                        bottomLabel = "B", bottomBit = ButtonState.B,
                        leftLabel = "Y", leftBit = ButtonState.Y,
                        rightLabel = "A", rightBit = ButtonState.A,
                        btnSize = btnSize,
                        accent = accent
                    )
                    Spacer(Modifier.weight(1f))
                    AnalogStick(stickSize) { x, y -> ButtonState.setStick2(x, y) }
                    Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        ShoulderButton(
                            label = "HOME",
                            bit = ButtonState.HOME,
                            width = 84.dp * grow,
                            height = 36.dp * grow,
                            textSize = 13
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                // Gatillo principal grande abajo (ZR en derecho, ZL en izquierdo)
                // para sujetar el móvil como un Joy-Con vertical y pulsar sin mirar
                TriggerZone(
                    bit = if (isLeft) ButtonState.ZL else ButtonState.ZR,
                    label = if (isLeft) "ZL" else "ZR",
                    height = triggerHeight,
                    background = accent.copy(alpha = 0.22f),
                    pressedColor = accent,
                    textColor = PepoColors.Text
                )
                Spacer(Modifier.height(10.dp))
            }

            NoticeBanner(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp, start = 24.dp, end = 24.dp)
            )
        }
    }
}

@Composable
private fun JoyConDiamond(
    topLabel: String,
    topBit: Int,
    bottomLabel: String,
    bottomBit: Int,
    leftLabel: String,
    leftBit: Int,
    rightLabel: String,
    rightBit: Int,
    btnSize: Dp,
    accent: Color
) {
    val gap = btnSize * 0.20f
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(label = topLabel, sizeDp = btnSize, bit = topBit, pressedColor = accent)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(btnSize * 0.85f)
        ) {
            RoundButton(label = leftLabel, sizeDp = btnSize, bit = leftBit, pressedColor = accent)
            RoundButton(label = rightLabel, sizeDp = btnSize, bit = rightBit, pressedColor = accent)
        }
        Spacer(Modifier.height(gap * 0.1f))
        RoundButton(label = bottomLabel, sizeDp = btnSize, bit = bottomBit, pressedColor = accent)
    }
}

@Composable
private fun JoyConHeader(
    link: UiLink,
    isLeft: Boolean,
    accent: Color,
    onSelectSide: (String) -> Unit,
    onDisconnect: () -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                when (link) {
                    is UiLink.Connected -> {
                        Text(link.pcName, style = MaterialTheme.typography.titleMedium)
                        val sideName = stringResource(if (isLeft) R.string.joycon_left else R.string.joycon_right)
                        val line = stringResource(R.string.joycon_line, link.player, sideName)
                        Text(
                            buildString {
                                append(line)
                                link.rttMs?.let { append(" · ${"%.0f".format(it)} ms") }
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    is UiLink.Connecting -> Text(stringResource(R.string.status_connecting), style = MaterialTheme.typography.titleMedium)
                    is UiLink.Reconnecting -> ReconnectingLabel(link)
                    else -> {
                        Text(stringResource(R.string.status_disconnected), style = MaterialTheme.typography.titleMedium)
                        if (PairStore.load(context) != null) {
                            TextButton(onClick = { LinkForegroundService.start(context) }) {
                                Text(stringResource(R.string.reconnect), color = PepoColors.Blue)
                            }
                        }
                    }
                }
            }
            TextButton(onClick = onDisconnect) {
                Text(stringResource(R.string.exit), color = PepoColors.Error)
            }
        }
        Spacer(Modifier.height(6.dp))
        // Selector rápido de Joy-Con izquierdo / derecho (cada móvil elige el suyo)
        val pill = RoundedCornerShape(50)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PepoColors.Card, pill)
                .border(1.5.dp, PepoColors.CardBorder, pill)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SidePill(
                label = stringResource(R.string.joycon_left),
                selected = isLeft,
                accent = JoyConLeftAccent,
                modifier = Modifier.weight(1f),
                onClick = { onSelectSide(LinkState.PAD_JOYCON_L) }
            )
            SidePill(
                label = stringResource(R.string.joycon_right),
                selected = !isLeft,
                accent = JoyConRightAccent,
                modifier = Modifier.weight(1f),
                onClick = { onSelectSide(LinkState.PAD_JOYCON_R) }
            )
        }
    }
}

@Composable
private fun SidePill(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else PepoColors.TextDim
            ),
            maxLines = 1
        )
    }
}
