package dev.pepotech.pepomote.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.control.Kbm
import dev.pepotech.pepomote.control.MouseConfig
import dev.pepotech.pepomote.control.RemoteScreenTouchMap
import dev.pepotech.pepomote.net.ScreenClient
import dev.pepotech.pepomote.service.ScreenLink
import dev.pepotech.pepomote.ui.components.FitText
import dev.pepotech.pepomote.ui.components.Ico
import dev.pepotech.pepomote.ui.theme.PepoColors

/** Qué ocupa el hueco grande de Teclado y ratón. */
enum class KbmPanel { Touchpad, Shortcuts, Media, Numpad, Present }

/** Barra segmentada fija de 5 pestañas: touchpad, atajos, medios, numérico y presentar. */
@Composable
internal fun KbmPanelChips(current: KbmPanel, onPick: (KbmPanel) -> Unit) {
    val containerShape = RoundedCornerShape(14.dp)
    val tabShape = RoundedCornerShape(11.dp)
    val tabs = listOf(
        Triple(KbmPanel.Touchpad, R.string.kbm_panel_touchpad, R.drawable.ms_touchpad_mouse),
        Triple(KbmPanel.Shortcuts, R.string.kbm_panel_shortcuts, R.drawable.ms_bolt),
        Triple(KbmPanel.Media, R.string.kbm_panel_media, R.drawable.ic_media_play_pause),
        Triple(KbmPanel.Numpad, R.string.kbm_panel_numpad, R.drawable.ms_grid_4x4),
        Triple(KbmPanel.Present, R.string.kbm_panel_present, R.drawable.ms_monitoring)
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(PepoColors.Card, containerShape)
            .border(1.dp, PepoColors.CardBorder, containerShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for ((panel, labelRes, iconRes) in tabs) {
            val selected = current == panel
            val fg = if (selected) PepoColors.OnAccent else PepoColors.TextDim
            Column(
                Modifier
                    .weight(1f)
                    .clip(tabShape)
                    .background(if (selected) PepoColors.Blue else Color.Transparent, tabShape)
                    .clickable { onPick(panel) }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Ico(iconRes, fg, 18.dp)
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(labelRes),
                    color = fg,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Lo que va en el hueco grande según la pestaña. */
@Composable
internal fun KbmSurface(
    panel: KbmPanel,
    mouse: MouseConfig,
    appBackend: Boolean,
    gestures: Boolean,
    threeFingerMode: String,
    modifier: Modifier,
    androidTarget: Boolean = false,
    directTouch: Boolean = false,
    invertScroll: Boolean = false,
    showRemoteScreen: Boolean = false
) {
    val standaloneTouchpad: @Composable (Modifier) -> Unit = { m ->
        BoxWithConstraints(m) {
            MousePad(
                maxWidth,
                maxHeight,
                mouseMode = true,
                sensitivity = mouse.padSens,
                antiDeadzone = 0f,
                inertia = mouse.inertia,
                gestures = gestures,
                threeFingerMode = threeFingerMode,
                showGestureHint = false,
                androidTarget = androidTarget,
                directTouch = directTouch,
                invertScroll = invertScroll
            )
        }
    }
    when (panel) {
        KbmPanel.Touchpad -> if (androidTarget && showRemoteScreen) {
            RemoteScreenView(modifier)
        } else {
            LaptopTouchpadUnit(
                mouse = mouse,
                gestures = gestures,
                threeFingerMode = threeFingerMode,
                androidTarget = androidTarget,
                directTouch = directTouch,
                invertScroll = invertScroll,
                modifier = modifier
            )
        }
        KbmPanel.Shortcuts -> ShortcutsPanel(modifier)
        KbmPanel.Media -> MediaPanel(modifier)
        KbmPanel.Numpad -> NumpadPanel(modifier)
        KbmPanel.Present -> PresentPanel(modifier, standaloneTouchpad)
    }
}

/**
 * Touchpad estilo portátil: zona táctil limpia arriba y barra de clics
 * (44% Izq | 12% Central | 44% Der) pegada a la base formando una sola unidad.
 */
@Composable
private fun LaptopTouchpadUnit(
    mouse: MouseConfig,
    gestures: Boolean,
    threeFingerMode: String,
    androidTarget: Boolean,
    directTouch: Boolean,
    invertScroll: Boolean,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(PepoColors.Card, shape)
            .border(1.5.dp, PepoColors.CardBorder, shape)
    ) {
        // Recortamos los bordes internos propios de MousePad para integrarlo sin doble marco
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
            contentAlignment = Alignment.TopCenter
        ) {
            val padW = maxWidth + 4.dp
            val padH = maxHeight + 22.dp
            Box(
                Modifier
                    .requiredSize(padW, padH)
                    .offset(y = (-2).dp)
            ) {
                MousePad(
                    padW,
                    padH,
                    mouseMode = true,
                    sensitivity = mouse.padSens,
                    antiDeadzone = 0f,
                    inertia = mouse.inertia,
                    gestures = gestures,
                    threeFingerMode = threeFingerMode,
                    showGestureHint = false,
                    androidTarget = androidTarget,
                    directTouch = directTouch,
                    invertScroll = invertScroll
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = PepoColors.CardBorder)
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            PadClickSegment(
                label = stringResource(R.string.ed_mouse_left),
                icon = R.drawable.ms_left_click,
                iconSize = 24.dp,
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
            ) { down -> Kbm.button(0, down) }
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(PepoColors.CardBorder)
            )
            PadClickSegment(
                label = stringResource(R.string.kbm_middle),
                icon = R.drawable.ms_mouse,
                iconSize = 18.dp,
                modifier = Modifier
                    .weight(0.12f)
                    .fillMaxHeight()
            ) { down -> Kbm.button(2, down) }
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(PepoColors.CardBorder)
            )
            PadClickSegment(
                label = stringResource(R.string.ed_mouse_right),
                icon = R.drawable.ms_right_click,
                iconSize = 24.dp,
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
            ) { down -> Kbm.button(1, down) }
        }
    }
}

@Composable
private fun PadClickSegment(
    label: String,
    @DrawableRes icon: Int,
    iconSize: Dp,
    modifier: Modifier,
    onPress: (Boolean) -> Unit
) {
    val view = LocalView.current
    var down by remember { mutableStateOf(false) }
    Box(
        modifier
            .background(if (down) PepoColors.Blue else Color.Transparent)
            .semantics { contentDescription = label }
            .pointerInputHold(view) { d ->
                down = d
                onPress(d)
            },
        contentAlignment = Alignment.Center
    ) {
        Ico(icon, if (down) PepoColors.OnAccent else PepoColors.Text, iconSize)
    }
}

/**
 * Vista de la pantalla real del Servidor Android (reutilizando [ScreenLink])
 * con toque absoluto directo 1:1 al estilo del GamePad de Wii U.
 */
@Composable
private fun RemoteScreenView(modifier: Modifier) {
    val client by ScreenLink.client.collectAsState()
    val image = client?.image?.collectAsState()?.value
    val status = client?.status?.collectAsState()?.value
    val shape = MaterialTheme.shapes.medium
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier
            .clip(shape)
            .background(Color.Black, shape)
            .border(1.5.dp, PepoColors.CardBorder, shape),
        contentAlignment = Alignment.Center
    ) {
        val boxWPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(240)
        val boxHPx = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(240)

        DisposableEffect(boxWPx, boxHPx) {
            ScreenLink.request(boxWPx.coerceAtMost(960), boxHPx.coerceAtMost(960))
            onDispose { ScreenLink.release() }
        }

        val frame = image
        val bmp = frame?.bitmap
        if (frame != null && bmp != null && !bmp.isRecycled) {
            val imgW = bmp.width
            val imgH = bmp.height
            SideEffect { client?.shown(frame.seq) }
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.kbm_android_screen),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(imgW, imgH, boxWPx, boxHPx) {
                        awaitPointerEventScope {
                            var activeId: Long? = null
                            var lastNorm: Pair<Float, Float>? = null
                            while (true) {
                                val event = awaitPointerEvent()
                                val primary = event.changes.firstOrNull { c ->
                                    activeId == null || c.id.value == activeId
                                } ?: continue
                                when (event.type) {
                                    PointerEventType.Press -> if (activeId == null) {
                                        val norm = RemoteScreenTouchMap.normalize(
                                            primary.position.x,
                                            primary.position.y,
                                            size.width.toFloat(),
                                            size.height.toFloat(),
                                            imgW,
                                            imgH,
                                            requireInside = true
                                        )
                                        if (norm != null) {
                                            activeId = primary.id.value
                                            lastNorm = norm
                                            Kbm.touch(0, norm.first, norm.second)
                                            primary.consume()
                                        }
                                    }
                                    PointerEventType.Move -> if (activeId != null && primary.pressed) {
                                        val norm = RemoteScreenTouchMap.normalize(
                                            primary.position.x,
                                            primary.position.y,
                                            size.width.toFloat(),
                                            size.height.toFloat(),
                                            imgW,
                                            imgH,
                                            requireInside = false
                                        )
                                        if (norm != null) {
                                            lastNorm = norm
                                            Kbm.touch(1, norm.first, norm.second)
                                        }
                                        primary.consume()
                                    }
                                    PointerEventType.Release -> if (activeId != null && !primary.pressed) {
                                        val norm = RemoteScreenTouchMap.normalize(
                                            primary.position.x,
                                            primary.position.y,
                                            size.width.toFloat(),
                                            size.height.toFloat(),
                                            imgW,
                                            imgH,
                                            requireInside = false
                                        ) ?: lastNorm
                                        if (norm != null) Kbm.touch(2, norm.first, norm.second)
                                        activeId = null
                                        lastNorm = null
                                        primary.consume()
                                    }
                                    else -> if (activeId != null && event.changes.none { it.pressed }) {
                                        val norm = lastNorm ?: (0.5f to 0.5f)
                                        Kbm.touch(3, norm.first, norm.second)
                                        activeId = null
                                        lastNorm = null
                                    }
                                }
                            }
                        }
                    }
            )
        } else {
            val msg = when {
                status == null || status == ScreenClient.STATUS_RECONNECTING -> stringResource(R.string.kbm_android_screen_waiting)
                status == ScreenClient.STATUS_UNAVAILABLE -> stringResource(R.string.kbm_android_screen_enable_hint)
                status.startsWith(ScreenClient.STATUS_DETAIL) -> status.removePrefix(ScreenClient.STATUS_DETAIL)
                else -> status
            }
            Text(
                msg,
                style = MaterialTheme.typography.bodyMedium,
                color = PepoColors.TextDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp)
            )
        }
    }
}

/** Una fila de teclas grandes que se reparten el ancho. */
@Composable
private fun KeyRow(modifier: Modifier, keys: List<PanelKey>) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (k in keys) {
            HoldKey(
                label = k.label,
                modifier = Modifier
                    .weight(k.weight)
                    .fillMaxHeight(),
                icon = k.icon,
                accent = k.accent
            ) { down -> Kbm.key(k.name, down) }
        }
    }
}

private class PanelKey(
    val name: String,
    val label: String,
    val icon: Int? = null,
    val weight: Float = 1f,
    val accent: Boolean = false
)

/** Reproducción y volumen del otro equipo, estilo mando multimedia dedicado. */
@Composable
private fun MediaPanel(modifier: Modifier) {
    Column(
        modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)
            ) {
                MediaCircleKey(
                    label = stringResource(R.string.media_prev),
                    icon = R.drawable.ic_media_prev,
                    size = 72.dp,
                    iconSize = 30.dp,
                    featured = false
                ) { down -> Kbm.key("MediaTrackPrevious", down) }
                MediaCircleKey(
                    label = stringResource(R.string.media_play),
                    icon = R.drawable.ic_media_play_pause,
                    size = 118.dp,
                    iconSize = 46.dp,
                    featured = true
                ) { down -> Kbm.key("MediaPlayPause", down) }
                MediaCircleKey(
                    label = stringResource(R.string.media_next),
                    icon = R.drawable.ic_media_next,
                    size = 72.dp,
                    iconSize = 30.dp,
                    featured = false
                ) { down -> Kbm.key("MediaTrackNext", down) }
            }
        }
        // Cápsula unificada de volumen (− · Silenciar · +)
        val capsuleShape = RoundedCornerShape(36.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(capsuleShape)
                .background(PepoColors.Card, capsuleShape)
                .border(1.5.dp, PepoColors.CardBorder, capsuleShape),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VolumeSegment(
                label = stringResource(R.string.media_vol_down),
                icon = R.drawable.ic_media_vol_down,
                showLabel = false,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) { down -> Kbm.key("AudioVolumeDown", down) }
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight(0.55f)
                    .background(PepoColors.CardBorder)
            )
            VolumeSegment(
                label = stringResource(R.string.media_mute),
                icon = R.drawable.ic_media_mute,
                showLabel = true,
                modifier = Modifier
                    .weight(1.1f)
                    .fillMaxHeight()
            ) { down -> Kbm.key("AudioVolumeMute", down) }
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight(0.55f)
                    .background(PepoColors.CardBorder)
            )
            VolumeSegment(
                label = stringResource(R.string.media_vol_up),
                icon = R.drawable.ic_media_vol_up,
                showLabel = false,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) { down -> Kbm.key("AudioVolumeUp", down) }
        }
    }
}

@Composable
private fun MediaCircleKey(
    label: String,
    @DrawableRes icon: Int,
    size: Dp,
    iconSize: Dp,
    featured: Boolean,
    onPress: (Boolean) -> Unit
) {
    val view = LocalView.current
    var down by remember { mutableStateOf(false) }
    val bg = when {
        down -> PepoColors.Blue
        featured -> PepoColors.Blue.copy(alpha = 0.14f)
        else -> PepoColors.Card
    }
    val border = if (featured || down) PepoColors.Blue else PepoColors.CardBorder
    val tint = when {
        down -> PepoColors.OnAccent
        featured -> PepoColors.Blue
        else -> PepoColors.Text
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(if (featured) 2.5.dp else 1.5.dp, border, CircleShape)
            .semantics { contentDescription = label }
            .pointerInputHold(view) { d ->
                down = d
                onPress(d)
            },
        contentAlignment = Alignment.Center
    ) {
        Ico(icon, tint, iconSize)
    }
}

@Composable
private fun VolumeSegment(
    label: String,
    @DrawableRes icon: Int,
    showLabel: Boolean,
    modifier: Modifier,
    onPress: (Boolean) -> Unit
) {
    val view = LocalView.current
    var down by remember { mutableStateOf(false) }
    val fg = if (down) PepoColors.OnAccent else PepoColors.Text
    Box(
        modifier
            .background(if (down) PepoColors.Blue else Color.Transparent)
            .semantics { contentDescription = label }
            .pointerInputHold(view) { d ->
                down = d
                onPress(d)
            },
        contentAlignment = Alignment.Center
    ) {
        if (showLabel) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Ico(icon, fg, 22.dp)
                Spacer(Modifier.height(2.dp))
                Text(
                    label,
                    color = fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Ico(icon, fg, 26.dp)
        }
    }
}

/** Teclado numérico físico 4×5: + y ↵ de doble altura a la derecha y 0 doble ancho abajo. */
@Composable
private fun NumpadPanel(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Fila 1: símbolos y operadores
        KeyRow(
            Modifier.weight(1f),
            listOf(
                PanelKey("Backspace", "⌫"),
                PanelKey("NumpadDivide", "/"),
                PanelKey("NumpadMultiply", "*"),
                PanelKey("NumpadSubtract", "-")
            )
        )
        // Filas 2–3: 7-8-9 y 4-5-6 con + de doble altura a la derecha
        Row(
            Modifier
                .weight(2f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                Modifier
                    .weight(3f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeyRow(
                    Modifier.weight(1f),
                    listOf(PanelKey("Numpad7", "7"), PanelKey("Numpad8", "8"), PanelKey("Numpad9", "9"))
                )
                KeyRow(
                    Modifier.weight(1f),
                    listOf(PanelKey("Numpad4", "4"), PanelKey("Numpad5", "5"), PanelKey("Numpad6", "6"))
                )
            }
            HoldKey(
                label = "+",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) { down -> Kbm.key("NumpadAdd", down) }
        }
        // Filas 4–5: 1-2-3 y 0 doble ancho + . con ↵ de doble altura a la derecha
        Row(
            Modifier
                .weight(2f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                Modifier
                    .weight(3f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeyRow(
                    Modifier.weight(1f),
                    listOf(PanelKey("Numpad1", "1"), PanelKey("Numpad2", "2"), PanelKey("Numpad3", "3"))
                )
                KeyRow(
                    Modifier.weight(1f),
                    listOf(PanelKey("Numpad0", "0", weight = 2f), PanelKey("NumpadDecimal", "."))
                )
            }
            HoldKey(
                label = "↵",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                accent = true
            ) { down -> Kbm.key("NumpadEnter", down) }
        }
    }
}

/** Mando de presentaciones: controles arriba, Siguiente dominante y touchpad limpio debajo. */
@Composable
private fun PresentPanel(modifier: Modifier, touchpad: @Composable (Modifier) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyRow(
            Modifier.height(46.dp),
            listOf(
                PanelKey("F5", "▶  ${stringResource(R.string.present_start)}"),
                PanelKey("KeyB", "◼  ${stringResource(R.string.present_black)}"),
                PanelKey("Escape", "✕  ${stringResource(R.string.present_end)}")
            )
        )
        Row(
            Modifier
                .weight(0.95f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PresentSlideKey(
                label = stringResource(R.string.present_prev),
                icon = R.drawable.ms_chevron_left,
                accent = false,
                modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight()
            ) { down -> Kbm.key(Kbm.SLIDE_PREV, down) }
            PresentSlideKey(
                label = stringResource(R.string.present_next),
                icon = R.drawable.ms_chevron_right,
                accent = true,
                modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight()
            ) { down -> Kbm.key(Kbm.SLIDE_NEXT, down) }
        }
        touchpad(
            Modifier
                .weight(1.05f)
                .fillMaxWidth()
        )
    }
}

@Composable
private fun PresentSlideKey(
    label: String,
    @DrawableRes icon: Int,
    accent: Boolean,
    modifier: Modifier,
    onPress: (Boolean) -> Unit
) {
    val view = LocalView.current
    var down by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val bg = when {
        accent && down -> PepoColors.BlueHover
        accent -> PepoColors.Blue
        down -> PepoColors.Blue
        else -> PepoColors.Card
    }
    val border = if (accent || down) PepoColors.Blue else PepoColors.CardBorder
    val fg = if (accent || down) PepoColors.OnAccent else PepoColors.Text
    Box(
        modifier
            .clip(shape)
            .background(bg, shape)
            .border(1.5.dp, border, shape)
            .semantics { contentDescription = label }
            .pointerInputHold(view) { d ->
                down = d
                onPress(d)
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Ico(icon, fg, if (accent) 36.dp else 28.dp)
            Spacer(Modifier.height(4.dp))
            FitText(
                label,
                style = MaterialTheme.typography.titleMedium.copy(color = fg, fontWeight = FontWeight.Bold),
                maxSize = if (accent) 18.sp else 14.sp,
                minSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

/** Doce atajos a gusto de cada uno: tocar lo lanza, mantener lo edita. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ShortcutsPanel(modifier: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lang = appLang()
    val deck = dev.pepotech.pepomote.control.ShortcutDeck
    var list by remember(lang) {
        mutableStateOf(deck.fromJson(dev.pepotech.pepomote.control.AppPrefs.shortcutDeck(context), lang))
    }
    var editing by remember { mutableStateOf<Int?>(null) }
    fun save(next: List<dev.pepotech.pepomote.control.Shortcut>?) {
        dev.pepotech.pepomote.control.AppPrefs.setShortcutDeck(context, next?.let { deck.toJson(it) })
        list = next ?: deck.defaults(lang)
    }
    val shape = RoundedCornerShape(14.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until deck.SIZE / 3) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (col in 0 until 3) {
                    val i = row * 3 + col
                    val s = list[i]
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(PepoColors.Card, shape)
                            .border(1.5.dp, PepoColors.CardBorder, shape)
                            .clip(shape)
                            .combinedClickable(
                                onClick = { if (s.isEmpty) editing = i else deck.fire(s) },
                                onLongClick = { editing = i }
                            )
                            .padding(6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                s.label.ifEmpty { "+" },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!s.isEmpty) {
                                Text(
                                    deck.describe(s, lang),
                                    style = MaterialTheme.typography.bodySmall.copy(color = PepoColors.TextDim),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { i ->
        ShortcutEditor(
            list[i],
            onSave = { s -> save(list.toMutableList().also { it[i] = s }); editing = null },
            onResetAll = { save(null); editing = null },
            onDismiss = { editing = null }
        )
    }
}

/** Editar un atajo: rótulo y, o bien teclas a la vez, o bien un texto que teclear. */
@Composable
private fun ShortcutEditor(
    initial: dev.pepotech.pepomote.control.Shortcut,
    onSave: (dev.pepotech.pepomote.control.Shortcut) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val deck = dev.pepotech.pepomote.control.ShortcutDeck
    val lang = appLang()
    var label by remember { mutableStateOf(initial.label) }
    var keys by remember { mutableStateOf(initial.keys) }
    var text by remember { mutableStateOf(initial.text) }
    val mods = deck.MODIFIERS.map { it.first }
    EditorDialog(onDismiss) {
        Text(stringResource(R.string.shortcut_edit), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(
            value = label,
            onValueChange = { label = it.take(deck.MAX_LABEL) },
            singleLine = true,
            label = { Text(stringResource(R.string.shortcut_label)) },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            stringResource(R.string.shortcut_keys),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
        )
        ChipFlow {
            for ((name, short) in deck.MODIFIERS) {
                ModeChip(short, selected = name in keys, dense = true, toggle = true) {
                    keys = if (name in keys) keys - name else keys + name
                    text = ""
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        ChipFlow {
            for ((name, _) in dev.pepotech.pepomote.control.PadKeys.ALL) {
                if (name in mods) continue
                ModeChip(dev.pepotech.pepomote.control.PadKeys.label(name, lang), selected = name in keys, dense = true) {
                    // Una sola tecla además de los modificadores
                    keys = keys.filter { it in mods } + (if (name in keys) emptyList() else listOf(name))
                    text = ""
                }
            }
        }
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = {
                text = it.take(deck.MAX_TEXT)
                if (it.isNotEmpty()) keys = emptyList()
            },
            singleLine = true,
            label = { Text(stringResource(R.string.shortcut_text)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            androidx.compose.material3.TextButton(onClick = onResetAll) {
                Text(stringResource(R.string.shortcut_reset), color = PepoColors.Error)
            }
            androidx.compose.material3.TextButton(onClick = {
                onSave(dev.pepotech.pepomote.control.Shortcut(label.trim(), keys, text))
            }) {
                Text(stringResource(R.string.ed_done), color = PepoColors.Blue, fontWeight = FontWeight.Bold)
            }
        }
    }
}
