package dev.pepotech.pepomote.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.control.AppPrefs
import dev.pepotech.pepomote.control.BtHid
import dev.pepotech.pepomote.control.GyroAim
import dev.pepotech.pepomote.control.Kbm
import dev.pepotech.pepomote.control.KbmInputMode
import dev.pepotech.pepomote.control.KbmLiveInput
import dev.pepotech.pepomote.control.MouseConfig
import dev.pepotech.pepomote.control.PadKeys
import dev.pepotech.pepomote.control.PadProfiles
import dev.pepotech.pepomote.net.PairStore
import dev.pepotech.pepomote.service.LinkForegroundService
import dev.pepotech.pepomote.service.LinkState
import dev.pepotech.pepomote.service.UiLink
import dev.pepotech.pepomote.service.alive
import dev.pepotech.pepomote.ui.components.FitText
import dev.pepotech.pepomote.ui.components.Ico
import dev.pepotech.pepomote.ui.components.clickButtonDrag
import dev.pepotech.pepomote.ui.theme.PepoColors
import kotlin.math.roundToInt

/** Por dónde va el teclado y ratón de la pantalla dedicada. */
internal object KbmTransport {
    const val APP = "app"
    const val BT = "bt"
}

/** Modificadores que alternan estado retenido al pulsar. */
private val KBM_MODIFIERS = setOf("ControlLeft", "AltLeft", "ShiftLeft", "MetaLeft")

/** Teclas especiales disponibles para la tira desplegable y el botón rápido. */
private fun kbmSpecialKeyNames(): List<String> = listOf(
    "ControlLeft", "AltLeft", "ShiftLeft", "MetaLeft",
    "Escape", "Tab", "Enter", "Space", "Backspace", "Delete",
    "ArrowLeft", "ArrowUp", "ArrowDown", "ArrowRight",
    "Home", "End", "PageUp", "PageDown"
) + (1..12).map { "F$it" }

/**
 * Teclado y ratón: el móvil como touchpad, clics, rueda, teclado y teclas
 * especiales. Va por la app (receptor de RevolutionMote+ en el PC) o por
 * Bluetooth (sin instalar nada en el otro equipo). Al entrar se elige, salvo
 * que haya uno predeterminado; desde la propia pantalla se cambia.
 */
@Composable
fun KbmScreen(onBack: () -> Unit, onPair: () -> Unit, initialPanel: KbmPanel = KbmPanel.Touchpad) {
    val context = LocalContext.current
    var transport by remember { mutableStateOf(AppPrefs.kbmTransport(context)) }
    var asking by remember { mutableStateOf(transport.isEmpty()) }
    var isDefault by remember { mutableStateOf(transport.isNotEmpty()) }
    var mouse by remember { mutableStateOf(AppPrefs.globalMouse(context)) }
    var inputMode by remember { mutableStateOf(AppPrefs.kbmInputMode(context)) }
    var quickKey by remember { mutableStateOf(AppPrefs.kbmQuickKey(context)) }
    var touchGestures by remember { mutableStateOf(AppPrefs.touchGestures(context)) }
    var threeFingerMode by remember { mutableStateOf(AppPrefs.threeFingerSwipe(context)) }
    var invertScroll by remember { mutableStateOf(AppPrefs.invertScroll(context)) }
    var directTouch by remember { mutableStateOf(AppPrefs.androidDirectTouch(context)) }
    var showSettings by remember { mutableStateOf(false) }
    var showClipboard by remember { mutableStateOf(false) }
    var showSpecialKeys by remember { mutableStateOf(false) }
    var pickingQuickKey by remember { mutableStateOf(false) }
    val stickyMods = remember { mutableStateListOf<String>() }

    // Al salir soltamos cualquier modificador retenido para no dejarlo bloqueado en el equipo
    DisposableEffect(Unit) {
        onDispose {
            for (m in stickyMods.toList()) Kbm.key(m, false)
            stickyMods.clear()
        }
    }

    // Qué hay en el hueco grande: touchpad, atajos, multimedia, numérico o presentar
    var panel by rememberSaveable { mutableStateOf(initialPanel) }
    DisposableEffect(panel) {
        Kbm.slideKeys = panel == KbmPanel.Present
        onDispose { Kbm.slideKeys = false }
    }
    val link by LinkState.flow.collectAsState()
    val serverNotice by LinkState.notice.collectAsState()
    val bt by BtHid.state.collectAsState()

    // Bluetooth: permisos de Android 12+ y arrancar el perfil HID limpio (solo teclado + ratón)
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.all { ok -> ok }) BtHid.start(context, dev.pepotech.pepomote.control.BtHidProfile.KBM)
    }
    val discoverable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    // Por dónde sale lo que se toca
    DisposableEffect(transport, asking) {
        when {
            asking || transport.isEmpty() -> Kbm.backend = Kbm.Backend.NONE
            transport == KbmTransport.BT -> {
                Kbm.backend = Kbm.Backend.BT
                val missing = BtHid.permissions.filter {
                    context.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
                }
                if (missing.isEmpty()) BtHid.start(context, dev.pepotech.pepomote.control.BtHidProfile.KBM)
                else permLauncher.launch(missing.toTypedArray())
            }
            else -> Kbm.backend = Kbm.Backend.NONE // la app: hasta que el receptor diga que sabe
        }
        onDispose {
            Kbm.backend = Kbm.Backend.NONE
            if (transport == KbmTransport.BT) BtHid.stop()
        }
    }

    // Por la app: conectar con el PC emparejado y, si entiende teclado y
    // ratón, pasarlo a un modo que no mueva el cursor con el giro del móvil
    val connected = link as? UiLink.Connected
    val appReady = transport == KbmTransport.APP && !asking && connected?.supportsKbm == true
    LaunchedEffect(transport, asking) {
        if (transport == KbmTransport.APP && !asking && !LinkState.flow.value.alive && PairStore.load(context) != null) {
            LinkForegroundService.start(context)
        }
    }
    LaunchedEffect(appReady) {
        if (appReady) {
            Kbm.backend = Kbm.Backend.APP
            val c = LinkState.flow.value as? UiLink.Connected
            if (c != null && c.mode == LinkState.MODE_POINTER) {
                LinkState.requestMode(if (c.supportsGamepad) LinkState.MODE_GAMEPAD else LinkState.MODE_DOLPHIN, driverPrompt = false)
            }
        } else if (transport == KbmTransport.APP) {
            Kbm.backend = Kbm.Backend.NONE
        }
    }
    // Con el PC conectado: que los paquetes del giro no apunten (el ratón lo
    // mueve esta pantalla, en relativo)
    val engine = LinkState.motion
    DisposableEffect(engine, appReady) {
        val prev = engine?.padAim
        if (appReady) engine?.padAim = false
        onDispose { if (prev != null) engine?.padAim = prev }
    }

    // El giro como ratón: sensores propios (sin PC no hay motor de sensores)
    GyroMouseSensors(enabled = mouse.gyro && !asking && transport.isNotEmpty(), mouse = mouse)

    val appBackend = transport == KbmTransport.APP
    val androidTarget = appBackend && connected?.platform == dev.pepotech.pepomote.net.ReceiverCapabilities.ANDROID
    var showRemoteScreen by remember { mutableStateOf(false) }

    val isConnected = if (appBackend) {
        connected != null && connected.supportsKbm
    } else {
        bt.status == BtHid.Status.CONNECTED
    }
    val hideStatus = if (appBackend) {
        connected != null && connected.supportsKbm && serverNotice == null
    } else {
        bt.status == BtHid.Status.CONNECTED
    }
    val pillLabel = if (appBackend) {
        connected?.pcName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.kbm_app)
    } else {
        if (bt.status == BtHid.Status.CONNECTED) {
            bt.host?.takeIf { it.isNotBlank() } ?: stringResource(R.string.kbm_bt)
        } else {
            stringResource(R.string.kbm_bt)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(PepoColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
    ) {
        // Mantener un clic y deslizar el mismo dedo arrastra (como el botón de un touchpad)
        Column(
            Modifier
                .fillMaxSize()
                .clickButtonDrag(true, mouse.padSens)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            // Cabecera compacta en una sola fila: cerrar · píldora de conexión · portapapeles y ajustes
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val exitDesc = stringResource(R.string.kbm_exit)
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .semantics { contentDescription = exitDesc }
                ) {
                    Ico(R.drawable.ms_close, PepoColors.Error, 22.dp)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val pillShape = RoundedCornerShape(50)
                    Row(
                        Modifier
                            .clip(pillShape)
                            .background(PepoColors.Card, pillShape)
                            .border(1.dp, PepoColors.CardBorder, pillShape)
                            .clickable { asking = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Ico(
                            if (transport == KbmTransport.BT) R.drawable.ms_bluetooth else R.drawable.ms_wifi,
                            PepoColors.Blue,
                            16.dp
                        )
                        Box(
                            Modifier
                                .size(8.dp)
                                .background(if (isConnected) PepoColors.Ok else PepoColors.Warn, CircleShape)
                        )
                        Text(
                            pillLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = PepoColors.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (appBackend) {
                    val clipDesc = stringResource(R.string.clipboard_title)
                    IconButton(
                        onClick = { showClipboard = true },
                        modifier = Modifier
                            .size(40.dp)
                            .semantics { contentDescription = clipDesc }
                    ) {
                        Ico(R.drawable.ms_content_paste, PepoColors.Blue, 20.dp)
                    }
                }
                val settingsDesc = stringResource(R.string.kbm_settings_title)
                IconButton(
                    onClick = { showSettings = true },
                    modifier = Modifier
                        .size(40.dp)
                        .semantics { contentDescription = settingsDesc }
                ) {
                    Ico(R.drawable.ms_tune, PepoColors.Blue, 22.dp)
                }
            }

            if (!hideStatus) {
                KbmStatus(transport, asking, link, serverNotice?.text, bt, onPair, onBluetoothVisible = {
                    discoverable.launch(
                        Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                    )
                })
            }

            Spacer(Modifier.height(6.dp))
            KbmPanelChips(panel) { panel = it }
            Spacer(Modifier.height(8.dp))

            val onInputModeChange: (String) -> Unit = { mode ->
                val normalized = KbmInputMode.normalize(mode)
                inputMode = normalized
                AppPrefs.setKbmInputMode(context, normalized)
            }
            val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE

            if (panel != KbmPanel.Touchpad) {
                // Atajos, Medios, Numérico y Presentar ocupan el 100% del alto disponible
                KbmSurface(
                    panel, mouse, appBackend, touchGestures, threeFingerMode,
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    androidTarget = androidTarget,
                    directTouch = directTouch,
                    invertScroll = invertScroll,
                    showRemoteScreen = showRemoteScreen
                )
            } else if (landscape) {
                // Apaisado en Touchpad: unidad touchpad+clics a la izquierda, controles de escritura a la derecha
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KbmSurface(
                        panel, mouse, appBackend, touchGestures, threeFingerMode,
                        Modifier
                            .weight(1.3f)
                            .fillMaxHeight(),
                        androidTarget = androidTarget,
                        directTouch = directTouch,
                        invertScroll = invertScroll,
                        showRemoteScreen = showRemoteScreen
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)
                    ) {
                        if (androidTarget) {
                            AndroidNavStrip(
                                directTouch = directTouch,
                                onDirectTouch = { next ->
                                    directTouch = next
                                    AppPrefs.setAndroidDirectTouch(context, next)
                                },
                                showScreen = showRemoteScreen,
                                onToggleScreen = { showRemoteScreen = it }
                            )
                        }
                        if (showSpecialKeys) {
                            SpecialKeys(stickyMods)
                        }
                        CompactTypingBar(
                            inputMode = inputMode,
                            quickKey = quickKey,
                            sticky = stickyMods,
                            showSpecialKeys = showSpecialKeys,
                            onToggleSpecialKeys = { showSpecialKeys = !showSpecialKeys },
                            onPickQuickKey = { pickingQuickKey = true }
                        )
                    }
                }
            } else {
                // Vertical en Touchpad: unidad táctil estilo portátil + barra compacta de escritura
                KbmSurface(
                    panel, mouse, appBackend, touchGestures, threeFingerMode,
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    androidTarget = androidTarget,
                    directTouch = directTouch,
                    invertScroll = invertScroll,
                    showRemoteScreen = showRemoteScreen
                )
                if (androidTarget) {
                    Spacer(Modifier.height(6.dp))
                    AndroidNavStrip(
                        directTouch = directTouch,
                        onDirectTouch = { next ->
                            directTouch = next
                            AppPrefs.setAndroidDirectTouch(context, next)
                        },
                        showScreen = showRemoteScreen,
                        onToggleScreen = { showRemoteScreen = it }
                    )
                }
                if (showSpecialKeys) {
                    Spacer(Modifier.height(6.dp))
                    SpecialKeys(stickyMods)
                }
                Spacer(Modifier.height(8.dp))
                CompactTypingBar(
                    inputMode = inputMode,
                    quickKey = quickKey,
                    sticky = stickyMods,
                    showSpecialKeys = showSpecialKeys,
                    onToggleSpecialKeys = { showSpecialKeys = !showSpecialKeys },
                    onPickQuickKey = { pickingQuickKey = true }
                )
            }
        }

        if (asking) {
            TransportDialog(
                current = transport,
                rememberChoice = isDefault,
                btSupported = BtHid.supported(context),
                onPick = { t, def ->
                    transport = t
                    isDefault = def
                    AppPrefs.setKbmTransport(context, if (def) t else "")
                    asking = false
                },
                onDismiss = { if (transport.isEmpty()) onBack() else asking = false }
            )
        }
        if (showClipboard) {
            ClipboardDialog(
                ready = transport == KbmTransport.APP && !asking && connected?.supportsClipboard == true,
                connected = connected != null,
                androidTarget = androidTarget
            ) { showClipboard = false }
        }
        if (pickingQuickKey) {
            QuickKeyPickerDialog(
                current = quickKey,
                onPick = { picked ->
                    // Si había un modificador anterior retenido, lo soltamos antes de cambiar la tecla
                    if (quickKey in stickyMods) {
                        stickyMods.remove(quickKey)
                        Kbm.key(quickKey, false)
                    }
                    quickKey = picked
                    AppPrefs.setKbmQuickKey(context, picked)
                    pickingQuickKey = false
                },
                onDismiss = { pickingQuickKey = false }
            )
        }
        if (showSettings) {
            EditorDialog({ showSettings = false }) {
                Text(stringResource(R.string.kbm_settings_title), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.kbm_input_mode_title), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeChip(
                        stringResource(R.string.kbm_input_direct),
                        selected = inputMode == KbmInputMode.DIRECT,
                        dense = true
                    ) { onInputModeChange(KbmInputMode.DIRECT) }
                    ModeChip(
                        stringResource(R.string.kbm_input_on_send),
                        selected = inputMode == KbmInputMode.ON_SEND,
                        dense = true
                    ) { onInputModeChange(KbmInputMode.ON_SEND) }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = PepoColors.CardBorder)
                LabeledSlider(
                    stringResource(R.string.mouse_pad_sens), mouse.padSens, PadProfiles.MIN_SENS..PadProfiles.MAX_SENS,
                    "%.2fx".format(mouse.padSens), log = true
                ) {
                    mouse = mouse.copy(padSens = it)
                    AppPrefs.setGlobalMouse(context, mouse)
                }
                InertiaControls(mouse.inertia) {
                    mouse = mouse.copy(inertia = it)
                    AppPrefs.setGlobalMouse(context, mouse)
                }
                SwitchRow(stringResource(R.string.mouse_gyro), mouse.gyro, stringResource(R.string.mouse_gyro_sub)) {
                    mouse = mouse.copy(gyro = it)
                    AppPrefs.setGlobalMouse(context, mouse)
                }
                if (mouse.gyro) {
                    LabeledSlider(
                        stringResource(R.string.mouse_gyro_sens), mouse.gyroSens, PadProfiles.MIN_SENS..PadProfiles.MAX_SENS,
                        "%.2fx".format(mouse.gyroSens), log = true
                    ) {
                        mouse = mouse.copy(gyroSens = it)
                        AppPrefs.setGlobalMouse(context, mouse)
                    }
                    LabeledSlider(
                        stringResource(R.string.gyro_smoothing), mouse.smoothing, 0f..0.97f,
                        "${(mouse.smoothing * 100).roundToInt()}%"
                    ) {
                        mouse = mouse.copy(smoothing = it)
                        AppPrefs.setGlobalMouse(context, mouse)
                    }
                    SwitchRow(stringResource(R.string.invert_y), mouse.invertY) {
                        mouse = mouse.copy(invertY = it)
                        AppPrefs.setGlobalMouse(context, mouse)
                    }
                }
                HorizontalDivider(color = PepoColors.CardBorder)
                SwitchRow(stringResource(R.string.invert_scroll_title), invertScroll, stringResource(R.string.invert_scroll_sub)) {
                    invertScroll = it
                    AppPrefs.setInvertScroll(context, it)
                }
                SwitchRow(stringResource(R.string.gestures_title), touchGestures, stringResource(R.string.gestures_sub)) {
                    touchGestures = it
                    AppPrefs.setTouchGestures(context, it)
                }
                if (touchGestures) {
                    ThreeFingerSwipeSelector(threeFingerMode) {
                        threeFingerMode = it
                        AppPrefs.setThreeFingerSwipe(context, it)
                    }
                }
                HorizontalDivider(color = PepoColors.CardBorder)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isDefault,
                        onCheckedChange = {
                            isDefault = it
                            AppPrefs.setKbmTransport(context, if (it) transport else "")
                        },
                        colors = CheckboxDefaults.colors(checkedColor = PepoColors.Blue)
                    )
                    Text(stringResource(R.string.kbm_remember), style = MaterialTheme.typography.bodyLarge)
                }
                TextButton(onClick = { showSettings = false }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.ed_done), color = PepoColors.Blue, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Barra de acciones rápidas cuando el receptor es otro Android (Pantalla, Táctil directo, Atrás, Inicio, Recientes, Menú superior). */
@Composable
private fun AndroidNavStrip(
    directTouch: Boolean,
    onDirectTouch: (Boolean) -> Unit,
    showScreen: Boolean,
    onToggleScreen: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ModeChip(
            stringResource(R.string.kbm_android_screen),
            selected = showScreen,
            dense = true,
            toggle = true
        ) { onToggleScreen(!showScreen) }
        ModeChip(
            stringResource(R.string.kbm_android_direct_touch),
            selected = directTouch,
            dense = true,
            toggle = true
        ) { onDirectTouch(!directTouch) }
        ModeChip(stringResource(R.string.kbm_android_back), selected = false, dense = true) {
            Kbm.button(1, true)
            Kbm.button(1, false)
        }
        ModeChip(stringResource(R.string.kbm_android_home), selected = false, dense = true) {
            Kbm.button(2, true)
            Kbm.button(2, false)
        }
        ModeChip(stringResource(R.string.kbm_android_recents), selected = false, dense = true) {
            Kbm.combo("MetaLeft", "Tab")
        }
        ModeChip(stringResource(R.string.kbm_android_notifications), selected = false, dense = true) {
            Kbm.combo("MetaLeft", "KeyD")
        }
        ModeChip(stringResource(R.string.kbm_android_quick_settings), selected = false, dense = true) {
            Kbm.combo("MetaLeft", "KeyN")
        }
    }
}

/** Qué pasa con la conexión, y qué hacer si falta algo. */
@Composable
private fun KbmStatus(
    transport: String,
    asking: Boolean,
    link: UiLink,
    notice: String?,
    bt: BtHid.State,
    onPair: () -> Unit,
    onBluetoothVisible: () -> Unit
) {
    if (asking || transport.isEmpty()) return
    val context = LocalContext.current
    val (text, color) = if (transport == KbmTransport.APP) {
        val c = link as? UiLink.Connected
        when {
            PairStore.load(context) == null -> stringResource(R.string.kbm_app_unpaired) to PepoColors.Warn
            c == null -> stringResource(R.string.kbm_app_connecting) to PepoColors.TextDim
            !c.supportsKbm && c.platform == dev.pepotech.pepomote.net.ReceiverCapabilities.ANDROID ->
                stringResource(R.string.kbm_app_android) to PepoColors.Warn
            !c.supportsKbm -> stringResource(R.string.kbm_app_old_receiver) to PepoColors.Warn
            else -> stringResource(R.string.kbm_app_ready, c.pcName) to PepoColors.Ok
        }
    } else {
        when (bt.status) {
            BtHid.Status.UNSUPPORTED -> stringResource(R.string.kbm_bt_unsupported) to PepoColors.Error
            BtHid.Status.OFF -> stringResource(R.string.kbm_bt_off) to PepoColors.Warn
            BtHid.Status.NO_PERMISSION -> stringResource(R.string.kbm_bt_permission) to PepoColors.Warn
            BtHid.Status.STARTING -> stringResource(R.string.kbm_bt_starting) to PepoColors.TextDim
            BtHid.Status.READY -> stringResource(R.string.kbm_bt_ready) to PepoColors.TextDim
            BtHid.Status.CONNECTING -> stringResource(R.string.kbm_bt_connecting, bt.host ?: "") to PepoColors.Blue
            BtHid.Status.CONNECTED -> stringResource(R.string.kbm_bt_connected, bt.host ?: "") to PepoColors.Ok
        }
    }
    Column(Modifier.padding(top = 4.dp)) {
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium)
        if (transport == KbmTransport.APP && !notice.isNullOrBlank()) {
            Text(notice, color = PepoColors.Warn, style = MaterialTheme.typography.bodySmall)
        }
        if (transport == KbmTransport.APP && PairStore.load(context) == null) {
            TextButton(onClick = onPair) { IconLabel(R.drawable.ms_add, stringResource(R.string.kbm_pair), PepoColors.Blue) }
        }
        if (transport == KbmTransport.BT &&
            (bt.status == BtHid.Status.READY || bt.status == BtHid.Status.CONNECTING || bt.status == BtHid.Status.STARTING)
        ) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                if (bt.status == BtHid.Status.READY) {
                    TextButton(onClick = onBluetoothVisible) { IconLabel(R.drawable.ms_bluetooth, stringResource(R.string.kbm_bt_visible), PepoColors.Blue) }
                    for (d in BtHid.bonded().take(4)) {
                        val name = BtHid.nameOf(d)
                        TextButton(onClick = { BtHid.connect(d) }) { Text(name, color = PepoColors.Text, maxLines = 1) }
                    }
                }
                TextButton(onClick = { BtHid.restart(context) }) {
                    Text(stringResource(R.string.kbm_bt_retry), color = PepoColors.TextDim)
                }
            }
            if (bt.status == BtHid.Status.READY) {
                // Emparejados antes de abrir esto, el otro equipo no sabe que el
                // móvil es un teclado y ratón (Android, sobre todo) y no conecta
                Text(stringResource(R.string.kbm_bt_repair), color = PepoColors.TextDim, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Elegir por dónde va: la app o Bluetooth, y si se recuerda. */
@Composable
internal fun TransportDialog(
    current: String,
    rememberChoice: Boolean,
    btSupported: Boolean,
    onPick: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
    /** Por qué no se puede ir por la app (null = se puede). */
    @androidx.annotation.StringRes appUnavailable: Int? = null,
    @androidx.annotation.StringRes appSub: Int = R.string.kbm_app_sub,
    @androidx.annotation.StringRes btSub: Int = R.string.kbm_bt_sub,
    @androidx.annotation.StringRes btUnsupported: Int = R.string.kbm_bt_unsupported
) {
    var def by remember { mutableStateOf(rememberChoice) }
    EditorDialog(onDismiss) {
        Text(stringResource(R.string.kbm_choose_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(10.dp))
        TransportOption(
            R.drawable.ms_wifi, stringResource(R.string.kbm_app), stringResource(appUnavailable ?: appSub),
            current == KbmTransport.APP,
            enabled = appUnavailable == null
        ) { onPick(KbmTransport.APP, def) }
        TransportOption(
            R.drawable.ms_bluetooth, stringResource(R.string.kbm_bt),
            stringResource(if (btSupported) btSub else btUnsupported),
            current == KbmTransport.BT,
            enabled = btSupported
        ) { onPick(KbmTransport.BT, def) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = def, onCheckedChange = { def = it }, colors = CheckboxDefaults.colors(checkedColor = PepoColors.Blue))
            Text(stringResource(R.string.kbm_remember), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun TransportOption(
    @androidx.annotation.DrawableRes icon: Int,
    title: String,
    sub: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(if (selected) PepoColors.Blue.copy(alpha = 0.15f) else PepoColors.Card, shape)
            .border(1.5.dp, if (selected) PepoColors.Blue else PepoColors.CardBorder, shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ico(icon, if (enabled) PepoColors.Blue else PepoColors.TextDim, 28.dp, Modifier.padding(end = 14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) PepoColors.Text else PepoColors.TextDim)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = PepoColors.TextDim)
        }
    }
}

/** Una tecla de mantener (botones de paneles). */
@Composable
internal fun HoldKey(
    label: String,
    modifier: Modifier,
    icon: Int? = null,
    accent: Boolean = false,
    onPress: (Boolean) -> Unit
) {
    val view = LocalView.current
    var down by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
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
            .background(bg, shape)
            .border(1.5.dp, border, shape)
            .semantics { contentDescription = label }
            .pointerInputHold(view) { d ->
                down = d
                onPress(d)
            },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Ico(icon, fg, 28.dp)
        } else {
            FitText(
                label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = fg,
                    fontWeight = FontWeight.SemiBold
                ),
                maxSize = 18.sp,
                minSize = 10.sp,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

/**
 * Tira desplegable de teclas especiales. Ctrl, Alt, Shift y Win se quedan
 * pulsadas con un toque (para combinaciones) y se sueltan con otro toque o
 * tras la siguiente tecla.
 */
@Composable
private fun SpecialKeys(sticky: SnapshotStateList<String>) {
    fun tapKey(name: String) {
        Kbm.tap(name)
        for (m in sticky.toList()) Kbm.key(m, false)
        sticky.clear()
    }
    val lang = appLang()
    val mods = listOf("ControlLeft", "AltLeft", "ShiftLeft", "MetaLeft")
    val keys = kbmSpecialKeyNames().filter { it !in mods }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (name in mods) {
            ModeChip(PadKeys.label(name, lang), selected = name in sticky, toggle = true, dense = true) {
                if (name in sticky) {
                    sticky.remove(name)
                    Kbm.key(name, false)
                } else {
                    sticky.add(name)
                    Kbm.key(name, true)
                }
            }
        }
        for (name in keys) {
            ModeChip(PadKeys.label(name, lang), selected = false, dense = true) { tapKey(name) }
        }
    }
}

/** Diálogo para elegir la tecla asignada al botón rápido de la barra inferior. */
@Composable
private fun QuickKeyPickerDialog(
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = appLang()
    EditorDialog(onDismiss) {
        Text(stringResource(R.string.kbm_quick_key_pick), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.kbm_quick_key_hint),
            style = MaterialTheme.typography.bodySmall,
            color = PepoColors.TextDim
        )
        Spacer(Modifier.height(10.dp))
        ChipFlow {
            for (name in kbmSpecialKeyNames()) {
                ModeChip(
                    PadKeys.label(name, lang),
                    selected = name == current,
                    dense = true
                ) { onPick(name) }
            }
        }
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.ed_done), color = PepoColors.Blue, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Barra compacta inferior de escritura (solo en la pestaña Touchpad):
 * tecla especial rápida personalizable + desplegable de más teclas +
 * campo de texto compacto + botón enviar (solo en modo Al enviar).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactTypingBar(
    inputMode: String,
    quickKey: String,
    sticky: SnapshotStateList<String>,
    showSpecialKeys: Boolean,
    onToggleSpecialKeys: () -> Unit,
    onPickQuickKey: () -> Unit
) {
    val lang = appLang()
    val direct = inputMode == KbmInputMode.DIRECT
    var text by remember { mutableStateOf("") }
    var liveValue by remember { mutableStateOf(TextFieldValue("")) }
    var liveSent by remember { mutableStateOf("") }

    // Al cambiar de modo limpiamos el estado local para no mezclar borradores con el modo directo
    LaunchedEffect(inputMode) {
        liveSent = ""
        liveValue = TextFieldValue("")
    }

    val isMod = quickKey in KBM_MODIFIERS
    val quickActive = isMod && quickKey in sticky
    val quickLabel = PadKeys.label(quickKey, lang)
    val btnShape = RoundedCornerShape(12.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PepoColors.Blue,
        unfocusedBorderColor = PepoColors.CardBorder,
        cursorColor = PepoColors.Blue,
        focusedTextColor = PepoColors.Text,
        unfocusedTextColor = PepoColors.Text,
        focusedContainerColor = PepoColors.Card,
        unfocusedContainerColor = PepoColors.Card
    )

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Tecla especial rápida: toque corto envía/alterna, mantener cambia la tecla
        val quickHint = stringResource(R.string.kbm_quick_key_hint)
        Box(
            Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 50.dp)
                .clip(btnShape)
                .background(if (quickActive) PepoColors.Blue else PepoColors.Card, btnShape)
                .border(1.5.dp, if (quickActive) PepoColors.Blue else PepoColors.CardBorder, btnShape)
                .semantics { contentDescription = "$quickLabel. $quickHint" }
                .combinedClickable(
                    onClick = {
                        if (isMod) {
                            if (quickKey in sticky) {
                                sticky.remove(quickKey)
                                Kbm.key(quickKey, false)
                            } else {
                                sticky.add(quickKey)
                                Kbm.key(quickKey, true)
                            }
                        } else {
                            Kbm.tap(quickKey)
                            for (m in sticky.toList()) Kbm.key(m, false)
                            sticky.clear()
                        }
                    },
                    onLongClick = onPickQuickKey
                )
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                quickLabel,
                color = if (quickActive) PepoColors.OnAccent else PepoColors.Text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        // Botón compacto para plegar/desplegar la tira completa de teclas especiales
        val moreDesc = stringResource(R.string.kbm_more_keys)
        Box(
            Modifier
                .size(40.dp, 50.dp)
                .clip(btnShape)
                .background(if (showSpecialKeys) PepoColors.Blue.copy(alpha = 0.16f) else PepoColors.Card, btnShape)
                .border(1.5.dp, if (showSpecialKeys) PepoColors.Blue else PepoColors.CardBorder, btnShape)
                .semantics { contentDescription = moreDesc }
                .clickable { onToggleSpecialKeys() },
            contentAlignment = Alignment.Center
        ) {
            Ico(
                if (showSpecialKeys) R.drawable.ms_expand_more else R.drawable.ms_expand_less,
                if (showSpecialKeys) PepoColors.Blue else PepoColors.TextDim,
                20.dp
            )
        }

        if (direct) {
            val applyLiveStep: (KbmLiveInput.Step, TextFieldValue?) -> Unit = { step, raw ->
                step.send?.let { Kbm.text(it) }
                liveSent = step.sent
                liveValue = if (step.resetField || raw == null) {
                    TextFieldValue(step.fieldText, TextRange(step.cursor))
                } else {
                    raw
                }
            }
            OutlinedTextField(
                value = liveValue,
                onValueChange = { next ->
                    val step = KbmLiveInput.onEdit(liveSent, next.text, composing = next.composition != null)
                    applyLiveStep(step, next)
                },
                singleLine = false,
                maxLines = 1,
                shape = btnShape,
                colors = fieldColors,
                placeholder = {
                    Text(
                        stringResource(R.string.kbm_type_direct),
                        color = PepoColors.TextDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                keyboardOptions = KeyboardOptions(
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Default
                ),
                keyboardActions = KeyboardActions(
                    onSend = { applyLiveStep(KbmLiveInput.onEnter(), null) },
                    onDone = { applyLiveStep(KbmLiveInput.onEnter(), null) }
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focus ->
                        // Con foco: el centinela permite detectar Retroceso con el campo vacío.
                        // Sin foco y sin composición pendiente: se vacía para enseñar el placeholder.
                        if (focus.isFocused && liveValue.text.isEmpty()) {
                            liveValue = TextFieldValue(KbmLiveInput.SENTINEL, TextRange(KbmLiveInput.SENTINEL.length))
                        } else if (!focus.isFocused && liveSent.isEmpty()) {
                            liveValue = TextFieldValue("")
                        }
                    }
            )
        } else {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                shape = btnShape,
                colors = fieldColors,
                placeholder = {
                    Text(
                        stringResource(R.string.kbm_type_here),
                        color = PepoColors.TextDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    Kbm.text(text)
                    text = ""
                }),
                modifier = Modifier.weight(1f)
            )
            val sendDesc = stringResource(R.string.kbm_send)
            Box(
                Modifier
                    .size(48.dp, 50.dp)
                    .clip(btnShape)
                    .background(PepoColors.Blue, btnShape)
                    .semantics { contentDescription = sendDesc }
                    .clickable {
                        Kbm.text(text)
                        text = ""
                    },
                contentAlignment = Alignment.Center
            ) {
                Ico(R.drawable.ms_chevron_right, PepoColors.OnAccent, 24.dp)
            }
        }
    }
}

/** El giro del móvil como ratón, con sus propios sensores. */
@Composable
private fun GyroMouseSensors(enabled: Boolean, mouse: MouseConfig) {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accel = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> System.arraycopy(e.values, 0, accel, 0, 3)
                    Sensor.TYPE_GYROSCOPE -> GyroAim.onSample(e.values, accel, view.display?.rotation ?: 0)
                }
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        GyroAim.mouse = true
        GyroAim.active = true
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose {
            sm.unregisterListener(listener)
            GyroAim.active = false
            GyroAim.mouse = false
        }
    }
    DisposableEffect(mouse) {
        GyroAim.mouseConfig = mouse
        onDispose { }
    }
}

/**
 * El giroscopio del móvil directo a [GyroAim], sin receptor (el mando por
 * Bluetooth): la cámara o el ratón según [GyroAim.mouse], como con el motor
 * de sensores del enlace.
 */
@Composable
internal fun PhoneGyroFeed(enabled: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accel = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> System.arraycopy(e.values, 0, accel, 0, 3)
                    Sensor.TYPE_GYROSCOPE -> GyroAim.onSample(e.values, accel, view.display?.rotation ?: 0)
                }
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        GyroAim.active = true
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose {
            sm.unregisterListener(listener)
            GyroAim.active = false
        }
    }
}

/** Mantener pulsado (sin umbral de arrastre), con su háptica. */
internal fun Modifier.pointerInputHold(view: android.view.View, onDown: (Boolean) -> Unit): Modifier =
    this.pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown()
            d.consume()
            dev.pepotech.pepomote.control.Haptics.tap(view, android.view.HapticFeedbackConstants.KEYBOARD_TAP)
            onDown(true)
            try {
                waitForUpOrCancellation()
            } finally {
                onDown(false)
                dev.pepotech.pepomote.control.Haptics.release(view)
            }
        }
    }
