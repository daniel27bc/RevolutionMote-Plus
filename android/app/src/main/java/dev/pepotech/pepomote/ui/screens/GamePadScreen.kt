package dev.pepotech.pepomote.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import dev.pepotech.pepomote.control.AddOption
import dev.pepotech.pepomote.control.ElementKind
import dev.pepotech.pepomote.control.GyroAim
import dev.pepotech.pepomote.control.Kbm
import dev.pepotech.pepomote.control.OrientationLock
import dev.pepotech.pepomote.control.GyroConfig
import dev.pepotech.pepomote.control.LookConfig
import dev.pepotech.pepomote.control.LookZone
import dev.pepotech.pepomote.control.MouseConfig
import dev.pepotech.pepomote.control.PointerTrackpad
import dev.pepotech.pepomote.control.PadProfile
import dev.pepotech.pepomote.control.PadElement
import dev.pepotech.pepomote.control.PadProfileStore
import dev.pepotech.pepomote.control.PadProfiles
import dev.pepotech.pepomote.control.PhysicalPad
import dev.pepotech.pepomote.ui.components.OrientationLockButton
import dev.pepotech.pepomote.ui.components.RightStickTrackpad
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.key
import dev.pepotech.pepomote.control.ButtonState
import dev.pepotech.pepomote.control.PadPreset
import dev.pepotech.pepomote.control.FaceStyle
import dev.pepotech.pepomote.ui.components.clickButtonDrag
import dev.pepotech.pepomote.control.Haptics
import dev.pepotech.pepomote.control.RetroLayouts
import dev.pepotech.pepomote.control.RightStick
import dev.pepotech.pepomote.ui.components.CButtons
import dev.pepotech.pepomote.ui.components.FaceCluster
import dev.pepotech.pepomote.ui.components.Ico
import dev.pepotech.pepomote.ui.components.needs
import dev.pepotech.pepomote.ui.components.retroLabel
import dev.pepotech.pepomote.net.ScreenClient
import dev.pepotech.pepomote.sensor.Frame
import dev.pepotech.pepomote.sensor.SenderKind
import dev.pepotech.pepomote.service.GamePadSide
import dev.pepotech.pepomote.service.LandscapeSide
import dev.pepotech.pepomote.service.LinkState
import dev.pepotech.pepomote.service.Route
import dev.pepotech.pepomote.service.ScreenLink
import dev.pepotech.pepomote.service.UiLink
import dev.pepotech.pepomote.ui.components.AnalogStick
import dev.pepotech.pepomote.ui.components.CollapsibleHeader
import dev.pepotech.pepomote.ui.components.FitRect
import dev.pepotech.pepomote.ui.components.FullScreenMetrics
import dev.pepotech.pepomote.ui.components.GamePadHeaderText
import dev.pepotech.pepomote.ui.components.HeaderCollapse
import dev.pepotech.pepomote.ui.components.KeyboardButton
import dev.pepotech.pepomote.ui.components.KeyboardDialog
import dev.pepotech.pepomote.ui.components.LocalPressRegistry
import dev.pepotech.pepomote.ui.components.NoticeBanner
import dev.pepotech.pepomote.ui.components.PadCross
import dev.pepotech.pepomote.ui.components.PadSelector
import dev.pepotech.pepomote.ui.components.ReconnectingLabel
import dev.pepotech.pepomote.ui.components.RoundButton
import dev.pepotech.pepomote.ui.components.ShoulderButton
import dev.pepotech.pepomote.ui.theme.PepoColors
import dev.pepotech.pepomote.ui.components.padMetrics
import dev.pepotech.pepomote.ui.components.rememberPressRegistry
import dev.pepotech.pepomote.ui.components.rememberScreenReader
import dev.pepotech.pepomote.ui.components.slideCanvas
import dev.pepotech.pepomote.control.AppPrefs
import dev.pepotech.pepomote.control.PadAim
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import dev.pepotech.pepomote.R

/**
 * GamePad de Wii U (modo Cemu), siempre apaisado. Como el mando real: L/ZL
 * arriba a la izquierda y R/ZR a la derecha; stick izquierdo y cruceta a la
 * izquierda; stick derecho y rombo A/B/X/Y a la derecha; la pantalla táctil
 * en el centro con −, Home, +, TV/Pad y Soplar debajo. Todo escalado al
 * tamaño real de la pantalla. Como Pro Controller (jugadores 2-4) no hay
 * táctil, ni Soplar, ni TV/Pad. Con el ajuste «GamePad sin pantalla» tampoco
 * hay táctil (ni doble pantalla) y los botones crecen.
 *
 * Se enseña de forma optimista: conectando («Conectando…») o esperando el
 * eco de `mode cemu` («Activando Wii U…») los controles van atenuados e
 * inertes y el motor sigue emitiendo 72 bytes. Con el modo confirmado, el
 * motor emite como GamePad (80 bytes, sensores remapeados al marco apaisado);
 * al salir se suelta todo y el motor vuelve a lo de antes.
 *
 * Doble pantalla: siendo el GamePad (Jugador 1, no Pro) y con el modo
 * confirmado se abre el canal de pantalla ([ScreenLink]) y la zona táctil
 * pinta la pantalla del GamePad de Cemu que manda el receptor. Se cierra al
 * salir, al pasar a Pro/Mando de Wii, al perder el enlace o al irse la app a
 * segundo plano.
 */
@Composable
fun GamePadScreen(link: UiLink, onDisconnect: () -> Unit) {
    GamePadContent(link, onDisconnect)
}

internal class DirectDsuPadUi(
    val title: String,
    val motion: dev.pepotech.pepomote.sensor.MotionEngine,
    val controls: @Composable () -> Unit
)

private val LocalDirectDsuPad = androidx.compose.runtime.compositionLocalOf<DirectDsuPadUi?> { null }

@Composable
internal fun DirectDsuPad(ui: DirectDsuPadUi, onExit: () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalDirectDsuPad provides ui) {
        GamePadContent(UiLink.Disconnected, onExit)
    }
}

@Composable
private fun GamePadContent(link: UiLink, onDisconnect: () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    // Diseño personalizado: perfil activo (o el original), y el borrador
    // mientras se edita
    val profiles by PadProfileStore.profiles.collectAsState()
    val activeName by PadProfileStore.active.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<PadProfile?>(null) }
    var draftOldName by remember { mutableStateOf<String?>(null) }
    // «Deshacer» del editor: estados anteriores del borrador (los 30 últimos)
    val undo = remember { mutableStateListOf<PadProfile>() }
    var snap by remember { mutableStateOf(AppPrefs.editorSnap(context)) }
    val pushUndo: () -> Unit = {
        draft?.let { d ->
            if (undo.lastOrNull() != d) undo.add(d)
            if (undo.size > 30) undo.removeAt(0)
        }
    }
    var gearFor by remember { mutableStateOf<String?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var showProfiles by remember { mutableStateOf(false) }
    // Atrás durante la edición: se cancela (no se sale del mando)
    androidx.activity.compose.BackHandler(enabled = editing) {
        editing = false
        draft = null
    }
    val connected = link as? UiLink.Connected
    val intent by LinkState.intent.collectAsState()
    // Modo ratón (mando universal): el receptor en modo puntero, esta pantalla sigue
    val direct = LocalDirectDsuPad.current
    val requestedMouse by LinkState.padMouse.collectAsState()
    val padMouse = direct == null && requestedMouse
    // Por Bluetooth (sin receptor): siempre el mando universal, y siempre listo
    val btPad = LocalBtPad.current != null
    // Con el receptor de RevolutionMote+ el modo ratón no cambia el modo del
    // PC; por Bluetooth, el ratón es el del propio móvil
    val mouseMode = padMouse && (btPad || connected?.supportsKbm == true || connected?.mode == LinkState.MODE_POINTER)
    // Modo ratón por el modo puntero del PC (receptor de PepoTech)
    val pointerMouse = mouseMode && !btPad && connected?.mode == LinkState.MODE_POINTER
    val wantedMode = when {
        direct != null -> LinkState.MODE_SWITCH
        padMouse || btPad -> LinkState.MODE_GAMEPAD
        else -> Route.displayMode(link, intent)
    }
    val switchPad = wantedMode == LinkState.MODE_SWITCH
    // RetroArch: el mismo mando apaisado con etiquetas de RetroPad (L2/R2,
    // Select/Start, Menú y avance rápido); paquetes como los de Switch
    val retroPad = wantedMode == LinkState.MODE_RETROARCH
    // Mando universal: el mismo mando, con las letras de Xbox en su sitio
    val xboxPad = wantedMode == LinkState.MODE_GAMEPAD
    val operative = (Route.isGamePad(link) && connected?.mode == wantedMode) || mouseMode || btPad || direct != null
    val pro = switchPad || retroPad || xboxPad || connected?.pad == LinkState.PAD_PRO
    // RetroArch: la plantilla de la consola del juego cargado (o la elegida a
    // mano); fuera de RetroArch, el RetroPad de siempre (nada cambia)
    val retroChoice by LinkState.retroLayoutChoice.collectAsState()
    val layout = when {
        xboxPad -> RetroLayouts.XBOX
        retroPad -> RetroLayouts.byId(LinkState.effectiveRetroLayout(connected, retroChoice)) ?: RetroLayouts.RETROPAD
        else -> RetroLayouts.RETROPAD
    }
    val engine = if (direct != null) direct.motion else LinkState.motion
    val rotation = rememberDisplayRotation()
    val screen by ScreenLink.client.collectAsState()
    // Primera vez: el lado del apaisado lo ha elegido el sensor; se pregunta
    // si es el bueno y se guarda para siempre (Ajustes lo cambia; aparte del
    // lado del mando + Nunchuk). Al salir sin confirmar, la prueba se olvida
    val sideSaved by GamePadSide.saved.collectAsState()
    val sideProvisional by GamePadSide.provisional.collectAsState()
    DisposableEffect(Unit) {
        onDispose { GamePadSide.setProvisional(null) }
    }

    // «Teclado»: texto para el teclado en pantalla de Cemu (GamePad y Pro)
    var keyboardOpen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            ButtonState.reset() // nada queda pulsado, inclinado ni tocado
        }
    }

    // Solo con el modo confirmado el motor emite como GamePad; si el modo se
    // va (eco de otro modo, Mando de Wii) o se sale, vuelve lo de antes.
    DisposableEffect(engine, operative, wantedMode, connected?.pad, pointerMouse) {
        ButtonState.reset()
        // En modo ratón los paquetes son los del puntero (los de siempre)
        if (engine != null && operative && !pointerMouse) {
            val prevKind = engine.kind
            val prevRotation = engine.rotation
            engine.rotation = rotation
            engine.kind = if (switchPad || retroPad || xboxPad) SenderKind.SWITCH else SenderKind.GAMEPAD
            onDispose {
                engine.kind = prevKind
                engine.rotation = prevRotation
                ButtonState.reset()
            }
        } else {
            onDispose { }
        }
    }
    // El móvil puede girar 180° entre los dos apaisados: el remapeo lo sigue
    LaunchedEffect(engine, rotation, operative) {
        if (operative) engine?.rotation = rotation
    }

    // Ajustes «GamePad sin pantalla táctil» y «pantalla completa»: se leen al
    // entrar (Ajustes es otra pantalla)
    val noScreenPref = remember { AppPrefs.gamePadNoScreen(context) }
    val fullScreenPref = remember { AppPrefs.gamePadFullScreen(context) }
    val fullScreenKb = remember { AppPrefs.gamePadFullScreenKeyboard(context) }
    // Mando universal: ¿mover el móvil mueve el stick derecho? Se pregunta la
    // primera vez que el modo se confirma y se cambia en Ajustes; sin elegir
    // va apagado
    // El giro crudo al PC: en el mando universal va SIEMPRE a cero, porque
    // apuntar con el giro se calcula aquí ([GyroAim]) y llega como stick
    // derecho. Solo con el modo confirmado: sin el eco los paquetes todavía
    // alimentan lo de antes (el puntero) y el giro a cero le congelaría el cursor
    SideEffect { engine?.padAim = !(xboxPad && operative && !pointerMouse) }
    // Al salir vuelve encendido, que es lo que esperan los demás modos
    DisposableEffect(engine) { onDispose { engine?.padAim = true } }

    // Mando físico: con el modo confirmado sus botones van a este mando, cada
    // uno al hueco del rombo que ocupa en la plantilla
    DisposableEffect(operative, layout.id) {
        PhysicalPad.setFace(layout.face.associate { it.slot to it.bit })
        PhysicalPad.target = if (operative) PhysicalPad.Target.PAD else PhysicalPad.Target.NONE
        onDispose { PhysicalPad.target = PhysicalPad.Target.NONE }
    }

    // Diseño personalizado: en los mandos sin pantalla táctil (universal,
    // Pro, Switch, RetroArch). El GamePad de Cemu lleva su pantalla en medio.
    val customAllowed = pro
    val shownProfile: PadProfile? = when {
        editing -> draft
        customAllowed -> profiles.firstOrNull { it.name == activeName }
        else -> null
    }
    // Cámara en el espacio libre y giroscopio: los del perfil, o los del
    // diseño original (Ajustes)
    var globalLook by remember { mutableStateOf(AppPrefs.globalLook(context)) }
    var globalGyro by remember { mutableStateOf(AppPrefs.globalGyro(context)) }
    val lookCfg = shownProfile?.look ?: globalLook
    val gyroCfg = shownProfile?.gyro ?: globalGyro
    var showPadSettings by remember { mutableStateOf(false) }
    var padSettingsTab by remember { mutableIntStateOf(0) }
    var centerTouchpad by remember { mutableStateOf(AppPrefs.padCenterTouchpad(context)) }
    var showMenu by remember { mutableStateOf(false) }
    val orientationLock by OrientationLock.state.collectAsState()
    fun setLook(l: LookConfig) {
        val d = draft
        if (editing && d != null) draft = d.copy(look = l)
        else {
            val p = shownProfile
            if (p != null) PadProfileStore.save(context, p.copy(look = l)) else {
                globalLook = l
                AppPrefs.setGlobalLook(context, l)
            }
        }
    }
    fun setGyro(g: GyroConfig) {
        val d = draft
        val withButton: (PadProfile) -> PadProfile = { p ->
            // Activar con el botón 🎯: si el diseño no lo tiene, se pone
            if (g.needsButton && p.elements.none { it.kind == ElementKind.GYRO }) {
                p.add(PadProfiles.newElement(AddOption(ElementKind.GYRO)).copy(x = 0.62f, y = 0.42f))
            } else p
        }
        if (editing && d != null) draft = withButton(d.copy(gyro = g))
        else {
            val p = shownProfile
            if (p != null) PadProfileStore.save(context, withButton(p.copy(gyro = g))) else {
                globalGyro = g
                AppPrefs.setGlobalGyro(context, g)
            }
        }
    }
    var globalMouse by remember { mutableStateOf(AppPrefs.globalMouse(context)) }
    fun setMouse(mc: MouseConfig) {
        val d = draft
        if (editing && d != null) draft = d.copy(mouse = mc)
        else {
            val p = shownProfile
            if (p != null) PadProfileStore.save(context, p.copy(mouse = mc)) else {
                globalMouse = mc
                AppPrefs.setGlobalMouse(context, mc)
            }
        }
    }
    // Apuntar con el giro: solo el mando universal confirmado y sin el teclado abierto
    // El giro, en el móvil: cámara en modo mando, cursor relativo en modo ratón
    val gyroLive = xboxPad && operative && !keyboardOpen
    val mouseCfg = shownProfile?.mouse ?: globalMouse
    SideEffect {
        GyroAim.config = gyroCfg
        GyroAim.mouseConfig = mouseCfg
        GyroAim.mouse = mouseMode
        dev.pepotech.pepomote.control.Precision.bindBit = if (xboxPad) gyroCfg.precisionBit else 0
        dev.pepotech.pepomote.control.Precision.amount = gyroCfg.precisionAmount
    }
    DisposableEffect(Unit) { onDispose { dev.pepotech.pepomote.control.Precision.bindBit = 0 } }
    // Teclado y ratón: con el receptor de RevolutionMote+ van por el canal de
    // control a la vez que el mando (y las teclas sueltas siempre); con el de
    // PepoTech, el modo ratón pasa el PC a puntero. El cursor siempre en
    // relativo (giro y touchpads calculados aquí): no se descentra
    // Por Bluetooth el teclado y el ratón van en el mismo dispositivo que el
    // mando: antes esta pantalla dejaba el ratón sin salida (Kbm.backend = NONE)
    // y el botón mando/ratón, las teclas y el touchpad no hacían nada
    val kbmCapable = (btPad || connected?.supportsKbm == true) && operative
    DisposableEffect(mouseMode, kbmCapable, btPad) {
        Kbm.backend = when {
            btPad -> Kbm.Backend.BT
            kbmCapable -> Kbm.Backend.APP
            mouseMode -> Kbm.Backend.POINTER
            else -> Kbm.Backend.NONE
        }
        PointerTrackpad.sensitivity = 1f
        PointerTrackpad.active = mouseMode && !kbmCapable
        // Modo ratón con el receptor nuevo: A y B son los clics y no llegan
        // al mando virtual (antes A pulsaba el botón A del mando de Xbox
        // del PC, y Windows lo tomaba como su menú)
        if (mouseMode && kbmCapable) {
            ButtonState.intercept = { bit, down ->
                when (bit) {
                    ButtonState.A -> { Kbm.button(0, down); true }
                    ButtonState.B -> { Kbm.button(1, down); true }
                    else -> false
                }
            }
        }
        onDispose {
            ButtonState.intercept = null
            PointerTrackpad.active = false
            // Por Bluetooth lo apaga BtPad al salir
            if (!btPad) Kbm.backend = Kbm.Backend.NONE
        }
    }
    DisposableEffect(Unit) { onDispose { GyroAim.mouse = false } }

    // Telemetría ligera para el indicador visual del giroscopio (leída solo en
    // fase de dibujo y limitada a ~30 fps, sin abrir sensores duplicados)
    val gyroDotX = remember { mutableFloatStateOf(0f) }
    val gyroDotY = remember { mutableFloatStateOf(0f) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val lastIndicatorMs = remember { LongArray(1) }
    val remapA = remember { FloatArray(3) }
    val remapG = remember { FloatArray(3) }
    fun pushGyroIndicator(g: FloatArray, a: FloatArray, r: Int) {
        val now = SystemClock.uptimeMillis()
        if (now - lastIndicatorMs[0] < 33L) return
        lastIndicatorMs[0] = now
        Frame.remapAccel(a, r, remapA)
        Frame.remapGyro(g, r, remapG)
        // Combina inclinación suave con velocidad angular para que se note el giro al instante
        val rx = (remapA[0] / 9.81f - remapG[1] * 0.28f).coerceIn(-1f, 1f)
        val ry = (-remapA[1] / 9.81f + remapG[0] * 0.28f).coerceIn(-1f, 1f)
        mainHandler.post {
            gyroDotX.floatValue = rx
            gyroDotY.floatValue = ry
        }
    }
    LaunchedEffect(gyroCfg.enabled, gyroLive) {
        if (!gyroCfg.enabled || !gyroLive) {
            gyroDotX.floatValue = 0f
            gyroDotY.floatValue = 0f
        }
    }

    // Sin receptor no hay motor de sensores: por Bluetooth, una única lectura
    // alimenta a la vez GyroAim y el indicador visual
    DisposableEffect(engine == null && btPad && gyroLive) {
        if (engine != null || !btPad || !gyroLive) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accel = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> System.arraycopy(e.values, 0, accel, 0, 3)
                    Sensor.TYPE_GYROSCOPE -> {
                        val rot = view.display?.rotation ?: 0
                        GyroAim.onSample(e.values, accel, rot)
                        if (GyroAim.config.enabled) pushGyroIndicator(e.values, accel, rot)
                    }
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
    DisposableEffect(engine, gyroLive) {
        if (engine != null && gyroLive) {
            GyroAim.active = true
            engine.gyroListener = { g, a, r, _ ->
                GyroAim.onSample(g, a, r)
                if (GyroAim.config.enabled) pushGyroIndicator(g, a, r)
            }
        }
        onDispose {
            GyroAim.active = false
            engine?.gyroListener = null
        }
    }
    val defaultName = stringResource(R.string.ed_default_name)
    val touchpadName = stringResource(R.string.preset_touchpad)
    val presetNames = mapOf(
        PadPreset.XBOX to stringResource(R.string.preset_xbox),
        PadPreset.NINTENDO to stringResource(R.string.preset_nintendo),
        PadPreset.PLAYSTATION to stringResource(R.string.preset_playstation)
    )
    fun presetName(p: PadPreset): String = presetNames[p] ?: defaultName
    var showPresets by remember { mutableStateOf(false) }
    val copySuffix = stringResource(R.string.ed_copy_suffix)
    fun profileNames(): List<String> = PadProfileStore.profiles.value.map { it.name }
    fun factoryProfile(name: String): PadProfile {
        val sh = layout.shoulders
        return PadProfiles.factory(
            name = name,
            hasLeftStick = layout.leftStick,
            hasRightStick = layout.rightStick == RightStick.ANALOG,
            stickClicks = layout.stickClicks,
            shoulderBits = listOfNotNull(
                ButtonState.L.takeIf { !(retroPad || xboxPad) || sh.l != null },
                ButtonState.ZL.takeIf { !(retroPad || xboxPad) || sh.l2 != null },
                ButtonState.R.takeIf { !(retroPad || xboxPad) || sh.r != null },
                ButtonState.ZR.takeIf { !(retroPad || xboxPad) || sh.r2 != null }
            ),
            centerBits = layout.center.map { it.bit },
            hasCapture = switchPad || retroPad
        ).let { p ->
            // El stick derecho nuevo arranca como el de Ajustes (stick o trackpad, con sus valores)
            val trackpad = AppPrefs.rightStickMode(context) == AppPrefs.RIGHT_STICK_MODE_TRACKPAD
            p.copy(
                elements = p.elements.map { e ->
                    if (e.kind != ElementKind.STICK_R) e else e.copy(
                        trackpad = trackpad,
                        deadzone = AppPrefs.rightStickDeadzone(context),
                        antiDeadzone = AppPrefs.rightStickAntiDeadzone(context),
                        sensitivity = AppPrefs.trackpadSensitivity(context),
                        inertia = AppPrefs.trackpadInertia(context)
                    )
                },
                look = globalLook,
                gyro = globalGyro
            ).let { q ->
                // Mando universal: el interruptor mando / ratón, en el centro
                if (xboxPad) q.add(PadElement(ElementKind.MODE_TOGGLE, 0.5f, 0.55f, 0.15f)) else q
            }
        }
    }
    // El perfil Touchpad (o cualquiera marcado así) arranca en modo ratón
    LaunchedEffect(activeName, xboxPad) {
        if (xboxPad && PadProfileStore.activeProfile()?.startMouse == true && !LinkState.padMouse.value) {
            LinkState.setPadMouse(true)
        }
    }
    // Editar: el perfil activo, o uno nuevo con el diseño de fábrica
    fun startEditing(from: PadProfile?) {
        val base = from ?: PadProfileStore.activeProfile()
        draft = base ?: factoryProfile(PadProfiles.uniqueName(defaultName, profileNames()))
        draftOldName = base?.name
        gearFor = null
        editing = true
    }
    // Doble pantalla: solo el GamePad (no un Pro Controller, que no tiene),
    // con el modo confirmado y sin el ajuste «GamePad sin pantalla»
    // El mando universal NO es Cemu: pedir ahí la doble pantalla dejaba el
    // mando en negro a pantalla completa y sin botones.
    val wantScreen = operative && !switchPad && !retroPad && !xboxPad &&
        connected?.pad == LinkState.PAD_GAMEPAD && !noScreenPref
    // Pantalla completa: solo la pantalla de Cemu y el táctil (mando real en
    // el PC). Nunca sin el modo confirmado: el estado «Activando Wii U…»
    // sigue con cabecera y «Salir»
    val fullScreen = wantScreen && fullScreenPref

    // Receptor anterior a 1.6: no confirma «solo pantalla» ni en el ok ni
    // con el eco; se avisa una vez (a los 2 s, por si el eco llega tarde)
    var warnedOld by remember { mutableStateOf(false) }
    LaunchedEffect(fullScreen, connected?.screenOnly) {
        if (fullScreen && connected?.screenOnly == null && !warnedOld) {
            kotlinx.coroutines.delay(2000)
            warnedOld = true
            LinkState.publishNotice(context.getString(R.string.fullscreen_old_receiver))
        }
    }

    // Capa de pulsación de la pantalla: cada botón dice dónde está y, con
    // «Pulsar deslizando», el dedo pasa de uno a otro sin levantarlo
    val press = rememberPressRegistry()
    DisposableEffect(press) { onDispose { press.releaseAll() } }

    // Sin el modo confirmado (controles inertes) o a pantalla completa (no
    // hay botones) la capa no pulsa nada
    SideEffect { press.enabled = operative && !fullScreen && !editing }

    // La cabecera plegable avisa de si está desplegada (la pregunta del lado
    // ocupa el mismo sitio) y de cuánto mide, para poner la pregunta justo
    // debajo cuando la cabecera no se va a plegar sola
    var headerExpanded by remember { mutableStateOf(true) }
    var headerBox by remember { mutableStateOf(0.dp) }
    // Con lector de pantalla la cabecera se queda abierta hasta que la cierren:
    // ahí la pregunta no puede esperar a que se pliegue o no saldría nunca
    // Sin el eco del modo la tarjeta no se pliega sola (ver GamePadCollapsibleHeader)
    val autoCollapse = operative && HeaderCollapse.autoCollapses(link is UiLink.Connected, rememberScreenReader())

    val padActions = PadActions(
        mouseMode = mouseMode,
        mouse = mouseCfg,
        onKeyboard = { if (Route.showsKeyboard(link)) keyboardOpen = true },
        onToggleMouse = { LinkState.setPadMouse(!LinkState.padMouse.value) },
        keysAvailable = kbmCapable
    )
    CompositionLocalProvider(LocalPressRegistry provides press, LocalPadActions provides padActions) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(if (fullScreen) Color.Black else PepoColors.Background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .slideCanvas()
        ) {
            // En modo 2 Joy-Con (Dual Joy-Con), cada mitad del mando muestra el
            // acento azul/rojo característico de los dos Joy-Con en la interfaz
            if (switchPad && connected?.pad == LinkState.PAD_JOYCONS) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                dev.pepotech.pepomote.ui.components.SwitchJoyConLeftColor.copy(alpha = 0.08f),
                                RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 10.dp, bottomEnd = 10.dp)
                            )
                            .border(
                                2.dp,
                                dev.pepotech.pepomote.ui.components.SwitchJoyConLeftColor.copy(alpha = 0.55f),
                                RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 10.dp, bottomEnd = 10.dp)
                            )
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                dev.pepotech.pepomote.ui.components.SwitchJoyConRightColor.copy(alpha = 0.08f),
                                RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 28.dp, bottomEnd = 28.dp)
                            )
                            .border(
                                2.dp,
                                dev.pepotech.pepomote.ui.components.SwitchJoyConRightColor.copy(alpha = 0.55f),
                                RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 28.dp, bottomEnd = 28.dp)
                            )
                    )
                }
            }
            // Medidas (PadMetrics, las mismas que en iOS): en una tablet los topes
            // crecen con k y los pads llenan la columna; en cualquier móvil con
            // pantalla, lo de siempre; sin pantalla, en fila o apilado según cuál
            // dé pads más grandes
            val showCenterTouchpad = xboxPad && centerTouchpad
            val m = padMetrics(maxWidth.value, maxHeight.value, noScreenPref, pro && !showCenterTouchpad, switchPad, retroPad, layout.needs())
            val gap = m.gap.dp
            val k = m.k
            val headerH = m.headerH.dp
            val selectorH = m.selectorH.dp
            val bodyH = m.bodyH.dp
            val sideW = m.sideW.dp
            val shoulderH = m.shoulderH.dp
            val shoulderW = m.shoulderW.dp
            val padSize = m.padSize.dp
            val clickSize = m.clickSize.dp
            val dpadSize = m.dpadSize.dp
            val faceBox = m.faceBox.dp
            val touchW = m.touchW.dp
            val touchH = m.touchH.dp

            // Tamaño que se pide al PC: como máximo la resolución nativa (854×480)
            // o, si la zona táctil es más estrecha, su ancho real en píxeles
            // físicos con el alto 16:9; en pantalla completa, el área entera
            // (estable: no depende de cada fotograma). Al salir (o cambiar) se
            // retira.
            val density = LocalDensity.current
            val touchPx = with(density) { touchW.roundToPx() }
            val (reqW, reqH) = if (fullScreen) {
                FullScreenMetrics.streamRequest(with(density) { maxWidth.roundToPx() }, with(density) { maxHeight.roundToPx() })
            } else {
                val w = minOf(ScreenClient.NATIVE_WIDTH, touchPx)
                w to w * 9 / 16
            }
            DisposableEffect(wantScreen, reqW, reqH) {
                if (wantScreen) {
                    ScreenLink.request(reqW, reqH)
                    onDispose { ScreenLink.release() }
                } else {
                    onDispose { }
                }
            }

            if (fullScreen) {
                FullScreenGamePad(screen, showKeyboard = fullScreenKb, onKeyboard = { keyboardOpen = true })
            } else Column(Modifier.fillMaxSize()) {
                // El hueco de la cabecera: la de verdad va al final del Box,
                // por encima de todo, y aquí solo se le guarda el sitio
                Spacer(Modifier.height(headerH))
                Spacer(Modifier.height(gap))
                // Qué mando soy en Cemu: debajo de la cabecera, centrado
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(selectorH),
                    contentAlignment = Alignment.Center
                ) {
                    // El mando universal no elige mando de Cemu: el receptor
                    // ni siquiera acepta `pad` en ese modo.
                    if (connected != null && connected.mode == wantedMode && !xboxPad) {
                        PadSelector(connected, compact = true)
                    }
                }
                Spacer(Modifier.height(gap))

                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(bodyH)
                        // Modo ratón: A o B mantenidos y deslizando = arrastrar
                        .clickButtonDrag(mouseMode && kbmCapable && !editing, mouseCfg.padSens)
                        // Modo mando con cámara en el espacio libre: pulsar un
                        // botón y deslizar el dedo también gira
                        .buttonLook(!mouseMode && !editing && lookCfg.zone != LookZone.OFF && customAllowed, lookCfg)
                ) {
                    val shown = shownProfile
                    if (shown != null) {
                        key(layout.id) {
                            if (mouseMode && lookCfg.zone != LookZone.OFF) {
                                MouseFreeLayer(Modifier.matchParentSize(), mouseCfg.padSens, mouseCfg.inertia)
                            }
                            CustomPadCanvas(
                                lookEnabled = !mouseMode,
                                profile = shown,
                                layout = layout,
                                editing = editing,
                                onElementChange = { old, new -> draft = draft?.replace(old, new) },
                                onGear = { gearFor = it.id },
                                onGestureStart = pushUndo,
                                onGestureEnd = { },
                                snap = snap,
                                modifier = Modifier.alpha(if (operative || editing) 1f else 0.4f)
                            )
                            if (xboxPad && !editing && shown.elements.none { it.kind == ElementKind.GYRO }) {
                                GyroQuickIndicator(
                                    enabled = gyroCfg.enabled,
                                    compact = false,
                                    tiltX = { gyroDotX.floatValue },
                                    tiltY = { gyroDotY.floatValue },
                                    onToggle = {
                                        Haptics.tap(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                        setGyro(gyroCfg.copy(enabled = !gyroCfg.enabled))
                                    },
                                    onLongPress = {
                                        Haptics.tap(view, HapticFeedbackConstants.LONG_PRESS)
                                        padSettingsTab = 1
                                        showPadSettings = true
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 4.dp)
                                )
                            }
                        }
                    } else {
                    // Cámara en el espacio libre, debajo de los controles
                    if (mouseMode && lookCfg.zone != LookZone.OFF) {
                        MouseFreeLayer(Modifier.matchParentSize(), mouseCfg.padSens, mouseCfg.inertia)
                    }
                    else if (customAllowed) LookSurface(lookCfg, Modifier.matchParentSize())
                    // Cada plantilla es un trazado nuevo: ningún botón hereda el bit de otro
                    key(layout.id) { Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (operative) 1f else 0.4f),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        // Izquierda: L y ZL en la esquina, stick (+ L3), cruceta. En
                        // fila: L3 junto a los gatillos y stick y cruceta uno al lado
                        // del otro, abajo
                        Column(
                            modifier = Modifier
                                .width(sideW)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.Start,
                            verticalArrangement = Arrangement.Top
                        ) {
                            // Hombros y stick según la plantilla (RetroArch): sin
                            // stick, la cruceta ocupa su hueco y crece
                            val lLabel = if (retroPad || xboxPad) layout.shoulders.l else "L"
                            val zlLabel = if (retroPad || xboxPad) layout.shoulders.l2 else "ZL"
                            val shoulders: @Composable () -> Unit = {
                                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                    if (lLabel != null) ShoulderButton(lLabel, ButtonState.L, shoulderW, shoulderH, textSize = (16 * k).roundToInt(), isTrigger = false)
                                    if (zlLabel != null) ShoulderButton(zlLabel, ButtonState.ZL, shoulderW, shoulderH, textSize = (16 * k).roundToInt(), isTrigger = true)
                                }
                            }
                            val shouldersBox: @Composable () -> Unit = { shoulders() }
                            val click: @Composable () -> Unit = {
                                if (layout.stickClicks) RoundButton("L3", clickSize, ButtonState.STICK_L, textSize = (12 * k).roundToInt())
                            }
                            val stick: @Composable () -> Unit = {
                                if (layout.leftStick) AnalogStick(padSize) { x, y -> ButtonState.setStick(x, y) }
                            }
                            val stickBox: @Composable () -> Unit = { stick() }
                            val dpadBox: @Composable () -> Unit = { PadCross(sizeDp = dpadSize) }
                            if (m.row) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(gap)
                                ) {
                                    shouldersBox()
                                    click()
                                }
                                Spacer(Modifier.weight(1f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
                                ) {
                                    stickBox()
                                    dpadBox()
                                }
                            } else {
                                shouldersBox()
                                Spacer(Modifier.weight(1f))
                                if (layout.leftStick) {
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(gap)
                                    ) {
                                        stickBox()
                                        click()
                                    }
                                    if (k > 1f) Spacer(Modifier.height(gap * 2)) else Spacer(Modifier.weight(1f))
                                }
                                dpadBox()
                                if (!layout.leftStick) Spacer(Modifier.weight(1f))
                            }
                        }

                        // Centro: en el mando universal lleva LEDs de jugador, touchpad
                        // opcional arriba con Back/Guía/Start debajo e indicador interactivo
                        // de giroscopio abajo. En Wii U/Switch/RetroArch mantiene su trazado.
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Top
                        ) {
                            val rowGap = m.rowGap.dp
                            val pillW = m.pillW.dp
                            val pillH = m.pillH.dp
                            val roundBtn = m.roundBtn.dp
                            val home: @Composable () -> Unit = {
                                RoundButton(
                                    label = stringResource(if (retroPad) R.string.retro_menu else R.string.home_btn),
                                    sizeDp = roundBtn,
                                    bit = ButtonState.HOME,
                                    textSize = ((if (retroPad) 10 else 12) * k).roundToInt(),
                                    icon = if (retroPad) null else R.drawable.ic_nav_home
                                )
                            }
                            val centers: List<@Composable () -> Unit> = if (retroPad || xboxPad) {
                                val own: List<@Composable () -> Unit> = layout.center.map { c ->
                                    { RoundButton(retroLabel(c.label), roundBtn, c.bit, textSize = (9 * k).roundToInt()) }
                                }
                                if (own.size >= 2) listOf(own[0], home) + own.drop(1) else listOf(home) + own
                            } else listOf(
                                { RoundButton("−", roundBtn, ButtonState.MINUS, textSize = (19 * k).roundToInt()) },
                                home,
                                { RoundButton("+", roundBtn, ButtonState.PLUS, textSize = (19 * k).roundToInt()) }
                            )
                            val tv: @Composable () -> Unit = { ShoulderButton(stringResource(R.string.tv_pad), ButtonState.SCREEN, pillW, pillH, textSize = (12 * k).roundToInt()) }
                            val blow: @Composable () -> Unit = { ShoulderButton(stringResource(R.string.blow), ButtonState.MIC, pillW, pillH, textSize = (12 * k).roundToInt()) }
                            val capture: @Composable () -> Unit = { ShoulderButton(stringResource(if (retroPad) R.string.retro_ff else R.string.capture), ButtonState.SCREEN, pillW, pillH, textSize = (12 * k).roundToInt()) }

                            if (xboxPad) {
                                val playerNum = (connected?.player ?: 1).coerceIn(1, 4)
                                PlayerLedBar(
                                    player = playerNum,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                if (showCenterTouchpad) {
                                    Spacer(Modifier.height(gap))
                                    val padW = touchW.coerceAtMost((m.centerW - 8f).coerceAtLeast(80f).dp)
                                    val padH = (bodyH * 0.48f).coerceIn(72.dp, 148.dp)
                                    MousePad(
                                        w = padW,
                                        h = padH,
                                        mouseMode = mouseMode,
                                        sensitivity = if (mouseMode) mouseCfg.padSens else lookCfg.sensitivity,
                                        antiDeadzone = lookCfg.antiDeadzone,
                                        inertia = if (mouseMode) mouseCfg.inertia else lookCfg.inertia
                                    )
                                    Spacer(Modifier.height(gap))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(rowGap)
                                    ) {
                                        for (c in centers) c()
                                    }
                                    Spacer(Modifier.weight(1f))
                                } else if (m.row) {
                                    Spacer(Modifier.weight(1f))
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(gap)
                                    ) {
                                        for (c in centers) c()
                                    }
                                    Spacer(Modifier.weight(1f))
                                } else {
                                    Spacer(Modifier.weight(1f))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(rowGap)
                                    ) {
                                        for (c in centers) c()
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                                GyroQuickIndicator(
                                    enabled = gyroCfg.enabled,
                                    compact = m.row && m.centerW < 96f,
                                    tiltX = { gyroDotX.floatValue },
                                    tiltY = { gyroDotY.floatValue },
                                    onToggle = {
                                        Haptics.tap(view, HapticFeedbackConstants.KEYBOARD_TAP)
                                        setGyro(gyroCfg.copy(enabled = !gyroCfg.enabled))
                                    },
                                    onLongPress = {
                                        Haptics.tap(view, HapticFeedbackConstants.LONG_PRESS)
                                        padSettingsTab = 1
                                        showPadSettings = true
                                    },
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                                if (m.row) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(gap)
                                    ) {
                                        for (c in centers) c()
                                        if (switchPad || retroPad) capture()
                                        if (!pro) {
                                            tv()
                                            blow()
                                        }
                                    }
                                } else {
                                    if (pro) {
                                        Text(
                                            if (retroPad) layout.name else stringResource(R.string.pro_controller),
                                            style = MaterialTheme.typography.bodyMedium,
                                            textAlign = TextAlign.Center
                                        )
                                        // Tablet: la fila pegada al texto (un bloque centrado)
                                        if (k > 1f) Spacer(Modifier.height(gap * 3)) else Spacer(Modifier.weight(1f))
                                    } else if (!m.noScreen) {
                                        TouchScreen(touchW, touchH, screen)
                                        // Tablet: la fila pegada a la pantalla (un bloque centrado)
                                        if (k > 1f) Spacer(Modifier.height(gap * 3)) else Spacer(Modifier.weight(1f))
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(rowGap)
                                    ) {
                                        if (switchPad || retroPad) capture() else if (!pro) tv()
                                        for (c in centers) c()
                                        if (!pro) blow()
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                            }
                        }

                        // Derecha: R y ZR en la esquina, (R3 +) stick, rombo A/B/X/Y.
                        // En fila: R3 junto a los gatillos y rombo y stick uno al lado
                        // del otro, abajo
                        Column(
                            modifier = Modifier
                                .width(sideW)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.Top
                        ) {
                            val rLabel = if (retroPad || xboxPad) layout.shoulders.r else "R"
                            val zrLabel = if (retroPad || xboxPad) layout.shoulders.r2 else "ZR"
                            val shoulders: @Composable () -> Unit = {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(gap)
                                ) {
                                    if (rLabel != null) ShoulderButton(rLabel, ButtonState.R, shoulderW, shoulderH, textSize = (16 * k).roundToInt(), isTrigger = false)
                                    if (zrLabel != null) ShoulderButton(zrLabel, ButtonState.ZR, shoulderW, shoulderH, textSize = (16 * k).roundToInt(), isTrigger = true)
                                }
                            }
                            val shouldersBox: @Composable () -> Unit = { shoulders() }
                            val click: @Composable () -> Unit = {
                                if (layout.stickClicks) RoundButton("R3", clickSize, ButtonState.STICK_R, textSize = (12 * k).roundToInt())
                            }
                            // El hueco del stick derecho: stick, modo trackpad, botones C de N64 o nada
                            val stick: @Composable () -> Unit = {
                                when (layout.rightStick) {
                                    RightStick.ANALOG -> {
                                        if (AppPrefs.rightStickMode(context) == AppPrefs.RIGHT_STICK_MODE_TRACKPAD) {
                                            RightStickTrackpad(
                                                inertia = AppPrefs.trackpadInertia(context),
                                                sizeDp = padSize,
                                                sensitivity = AppPrefs.trackpadSensitivity(context),
                                                antiDeadzone = AppPrefs.rightStickAntiDeadzone(context)
                                            ) { x, y -> ButtonState.setStick2(x, y) }
                                        } else {
                                            AnalogStick(
                                                padSize,
                                                deadzone = AppPrefs.rightStickDeadzone(context),
                                                antiDeadzone = AppPrefs.rightStickAntiDeadzone(context),
                                                sensitivity = AppPrefs.trackpadSensitivity(context)
                                            ) { x, y -> ButtonState.setStick2(x, y) }
                                        }
                                    }
                                    RightStick.CBUTTONS -> CButtons(padSize) { x, y -> ButtonState.setStick2(x, y) }
                                    RightStick.NONE -> Unit
                                }
                            }
                            val stickBox: @Composable () -> Unit = { stick() }
                            val faceClusterBox: @Composable () -> Unit = {
                                if (xboxPad) UniversalFaceCluster(layout, FaceStyle.XBOX, faceBox, faceBox)
                                else FaceCluster(layout, faceBox, faceBox)
                            }
                            val hasRight = layout.rightStick != RightStick.NONE
                            if (m.row) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(gap)
                                ) {
                                    click()
                                    shouldersBox()
                                }
                                Spacer(Modifier.weight(1f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)
                                ) {
                                    faceClusterBox()
                                    stickBox()
                                }
                            } else {
                                shouldersBox()
                                Spacer(Modifier.weight(1f))
                                if (hasRight) {
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(gap)
                                    ) {
                                        click()
                                        stickBox()
                                    }
                                    if (k > 1f) Spacer(Modifier.height(gap * 2)) else Spacer(Modifier.weight(1f))
                                }
                                faceClusterBox()
                                if (!hasRight) Spacer(Modifier.weight(1f))
                            }
                        }
                    } }
                    }

                    if (!operative && !editing) {
                        // Inerte hasta que el receptor confirme el modo: nada llega a los controles
                        Box(
                            Modifier
                                .matchParentSize()
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) awaitPointerEvent()
                                    }
                                }
                        )
                    }
                }
            }

            // La pregunta del lado va donde la cabecera desplegada: se espera a
            // que se pliegue (si no, una encima de la otra) y, cuando no se
            // pliega sola, se pone justo bajo la tarjeta. A pantalla completa
            // no hay cabecera y la pregunta sale sin más
            if (sideSaved == LandscapeSide.Unset && (fullScreen || !headerExpanded || !autoCollapse)) {
                val shown = LandscapeSide.effective(LandscapeSide.current(rotation), sideProvisional)
                SideAskCard(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            top = when {
                                fullScreen -> 8.dp
                                headerExpanded -> headerBox + 4.dp
                                else -> headerH + gap
                            }
                        ),
                    title = stringResource(if (retroPad) R.string.side_ask_retroarch else if (switchPad) R.string.side_ask_switch else R.string.side_ask_gamepad),
                    onFlip = { GamePadSide.setProvisional(shown.flipped()) },
                    onKeep = { GamePadSide.save(context, shown) }
                )
            }

            // El giro del mando universal se pregunta donde el lado y después
            // de él: una pregunta cada vez. En el mando universal no hay
            // pantalla completa (esa es la de Cemu), así que aquí solo se
            // espera a la cabecera
            NoticeBanner(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (fullScreen) 8.dp else headerH + selectorH + gap * 2)
            )

            if (keyboardOpen && Route.showsKeyboard(link)) {
                KeyboardDialog(
                    onSend = { LinkState.sendText?.invoke(it) },
                    onClose = { keyboardOpen = false },
                    switchPad = switchPad,
                    retroPad = retroPad,
                    universalPad = xboxPad
                )
            }

            // Cabecera plegable, la última del Box: desplegada tapa al
            // selector, a los controles y a los avisos (y no al revés). A
            // pantalla completa no hay cabecera: manda el mando del PC
            if (!fullScreen && !editing) {
                GamePadCollapsibleHeader(
                    link = link,
                    operative = operative,
                    wantedMode = wantedMode,
                    screen = screen,
                    onKeyboard = if (operative && Route.showsKeyboard(link)) {
                        { keyboardOpen = true }
                    } else null,
                    onExpandedChange = { headerExpanded = it },
                    onDisconnect = onDisconnect,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .onSizeChanged { headerBox = with(density) { it.height.toDp() } }
                )
            }

            // «☰ Mando», encima de la cabecera: arriba a la derecha no hay controles
            if (!editing && !fullScreen) {
                if (customAllowed) {
                    PadMenuButton(
                        mouse = mouseMode,
                        onClick = { showMenu = true },
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp)
                    )
                } else {
                    OrientationLockButton(Modifier.align(Alignment.TopEnd).padding(end = 4.dp))
                }
            }
            // Pistas de primera vez: el modo ratón y sus gestos; el editor
            if (mouseMode && !editing) {
                OneTimeHint("pad_mouse", stringResource(R.string.hint_pad_mouse), Modifier.align(Alignment.BottomCenter))
            } else if (editing) {
                OneTimeHint("editor", stringResource(R.string.hint_editor), Modifier.align(Alignment.BottomCenter))
            }
            if (showMenu) {
                PadMenuDialog(
                    mouseOn = if (xboxPad) padMouse else null,
                    onMouseToggle = { LinkState.setPadMouse(!LinkState.padMouse.value) },
                    activeName = activeName,
                    locked = orientationLock != AppPrefs.ORIENTATION_FREE,
                    gyroOn = if (xboxPad) gyroCfg.enabled else null,
                    onLock = { OrientationLock.toggle(context, rotation) },
                    onProfiles = { showMenu = false; showProfiles = true },
                    onGyroToggle = { setGyro(gyroCfg.copy(enabled = !gyroCfg.enabled)) },
                    onPadSettings = { showMenu = false; padSettingsTab = 0; showPadSettings = true },
                    onEdit = { showMenu = false; startEditing(null) },
                    onDismiss = { showMenu = false },
                    side = sideSaved,
                    // Izquierda → derecha → según el sensor → izquierda…
                    onSide = {
                        GamePadSide.save(
                            context,
                            when (sideSaved) {
                                dev.pepotech.pepomote.service.LandscapeSide.Left -> dev.pepotech.pepomote.service.LandscapeSide.Right
                                dev.pepotech.pepomote.service.LandscapeSide.Right -> dev.pepotech.pepomote.service.LandscapeSide.Sensor
                                else -> dev.pepotech.pepomote.service.LandscapeSide.Left
                            }
                        )
                    }
                )
            }

            val d = draft
            if (editing && d != null) {
                EditorToolbar(
                    profile = d,
                    onAdd = { showAdd = true },
                    onProfiles = { showProfiles = true },
                    onPadSettings = { padSettingsTab = 0; showPadSettings = true },
                    onOpacity = { draft = d.copy(opacity = it) },
                    onReset = { pushUndo(); draft = factoryProfile(d.name) },
                    onCancel = {
                        editing = false
                        draft = null
                        undo.clear()
                    },
                    onSave = {
                        PadProfileStore.save(context, d, draftOldName)
                        editing = false
                        draft = null
                        undo.clear()
                    },
                    canUndo = undo.isNotEmpty(),
                    onUndo = { if (undo.isNotEmpty()) draft = undo.removeAt(undo.lastIndex) },
                    snap = snap,
                    onSnap = {
                        snap = !snap
                        AppPrefs.setEditorSnap(context, snap)
                    },

                    modifier = Modifier.align(Alignment.TopCenter)
                )
                val target = d.elements.firstOrNull { it.id == gearFor }
                if (target != null) {
                    ElementSettingsDialog(
                        element = target,
                        profile = d,
                        layout = layout,
                        onChange = { new ->
                            pushUndo()
                            val fixed = PadProfiles.clampElement(new)
                            draft = d.replace(target, fixed)
                            gearFor = fixed.id
                        },
                        onRemove = {
                            pushUndo()
                            draft = d.remove(target)
                            gearFor = null
                        },
                        onDismiss = { gearFor = null },
                        onFaceStyle = if (xboxPad) ({ style: String -> pushUndo(); draft = d.copy(faceStyle = style) }) else null
                    )
                }
                if (showAdd) {
                    AddControlDialog(
                        options = PadProfiles.addable(d, layout.faceBits()),
                        layout = layout,
                        onPick = {
                            val el = PadProfiles.newElement(it)
                            pushUndo()
                            draft = d.add(
                                when (el.kind) {
                                    ElementKind.KEY -> el.copy(key = PadProfiles.freeKey(d))
                                    ElementKind.MACRO -> el.copy(key = PadProfiles.freeMacro(d) ?: el.key)
                                    else -> el
                                }
                            )
                            showAdd = false
                        },
                        onDismiss = { showAdd = false }
                    )
                }
            }
            if (showPresets) {
                PresetDialog(
                    onPick = { preset ->
                        showPresets = false
                        val base = when (preset) {
                            PadPreset.TOUCHPAD -> PadProfiles.touchpad(PadProfiles.uniqueName(touchpadName, profileNames()), globalLook, globalGyro)
                            else -> factoryProfile(PadProfiles.uniqueName(presetName(preset), profileNames())).copy(
                                faceStyle = when (preset) {
                                    PadPreset.NINTENDO -> FaceStyle.NINTENDO
                                    PadPreset.PLAYSTATION -> FaceStyle.PLAYSTATION
                                    else -> FaceStyle.XBOX
                                }
                            )
                        }
                        draft = base
                        draftOldName = null
                        undo.clear()
                        editing = true
                    },
                    onDismiss = { showPresets = false }
                )
            }
            if (showPadSettings) {
                PadSettingsDialog(
                    look = lookCfg,
                    gyro = gyroCfg,
                    mouse = if (xboxPad) mouseCfg else null,
                    onMouse = { setMouse(it) },
                    showGyro = xboxPad,
                    onLook = { setLook(it) },
                    onGyro = { setGyro(it) },
                    onDismiss = { showPadSettings = false },
                    initialTab = padSettingsTab,
                    centerTouchpad = centerTouchpad,
                    onCenterTouchpad = {
                        centerTouchpad = it
                        AppPrefs.setPadCenterTouchpad(context, it)
                    }
                )
            }
            if (showProfiles) {
                ProfilesDialog(
                    profiles = profiles,
                    current = if (editing) draft?.name else activeName,
                    allowOriginal = !editing,
                    onPick = { name ->
                        if (editing) {
                            profiles.firstOrNull { it.name == name }?.let {
                                draft = it
                                draftOldName = it.name
                            }
                        } else {
                            PadProfileStore.activate(context, name)
                        }
                        showProfiles = false
                    },
                    onNew = {
                        showProfiles = false
                        // Mando universal: elegir de qué diseño se parte
                        if (xboxPad) {
                            showPresets = true
                        } else {
                            draft = factoryProfile(PadProfiles.uniqueName(defaultName, profileNames()))
                            draftOldName = null
                            editing = true
                        }
                    },
                    onDuplicate = { p ->
                        PadProfileStore.save(context, p.copy(name = PadProfiles.uniqueName(p.name + copySuffix, profileNames())))
                    },
                    onRename = { p, n ->
                        if (n != p.name && n !in profileNames()) {
                            PadProfileStore.save(context, p.copy(name = n), oldName = p.name)
                            if (draft?.name == p.name) {
                                draft = draft?.copy(name = n)
                                draftOldName = n
                            }
                        } else if (draft != null && draftOldName == null && draft?.name == p.name) {
                            draft = draft?.copy(name = n)
                        }
                    },
                    onDelete = { p ->
                        PadProfileStore.delete(context, p.name)
                        if (draftOldName == p.name) draftOldName = null
                    },
                    onDismiss = { showProfiles = false }
                )
            }
        }
    }
}

/**
 * «Pantalla del GamePad a pantalla completa»: solo la pantalla de Cemu,
 * ajustada a su proporción real sobre fondo negro, con el táctil sobre la
 * imagen (un gesto que empieza en las bandas negras se ignora) y, si el
 * ajuste lo pide, el botón de teclado arriba a la derecha. Sin sticks ni
 * botones: el mando real va en el PC. Atrás vuelve a Inicio.
 */
@Composable
private fun FullScreenGamePad(screen: ScreenClient<Bitmap>?, showKeyboard: Boolean, onKeyboard: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        FullScreenTouch(screen, Modifier.fillMaxSize())
        if (showKeyboard) {
            KeyboardButton(
                compact = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .alpha(0.7f),
                onClick = onKeyboard
            )
        }
    }
}

/**
 * La pantalla del GamePad a pantalla completa: mismo dibujado y mismo ACK de
 * fotograma que [TouchScreen], pero el rectángulo de la imagen (16:9 mientras
 * no hay fotograma) lo da [FullScreenMetrics] y el táctil se mapea sobre él.
 */
@Composable
private fun FullScreenTouch(screen: ScreenClient<Bitmap>?, modifier: Modifier) {
    val view = LocalView.current
    var finger by remember { mutableStateOf<Offset?>(null) }
    val dot = 14.dp
    val image = screen?.image?.collectAsState()
    val status = screen?.status?.collectAsState()
    val hasImage by remember(image) { derivedStateOf { image?.value != null } }
    val paint = remember { Paint().apply { isFilterBitmap = true } }
    val dst = remember { RectF() }
    fun rectFor(w: Float, h: Float): FitRect {
        val bmp = image?.value?.bitmap
        return FullScreenMetrics.fitRect(w, h, bmp?.width?.toFloat() ?: 0f, bmp?.height?.toFloat() ?: 0f)
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .drawBehind {
                val img = image?.value ?: return@drawBehind
                val r = rectFor(size.width, size.height)
                if (r.w <= 0f || r.h <= 0f) return@drawBehind
                dst.set(r.x, r.y, r.x + r.w, r.y + r.h)
                drawIntoCanvas { it.nativeCanvas.drawBitmap(img.bitmap, null, dst, paint) }
                screen?.shown(img.seq)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val r = rectFor(size.width.toFloat(), size.height.toFloat())
                    if (!FullScreenMetrics.contains(r, down.position.x, down.position.y)) {
                        // en las bandas negras: no es un toque en la pantalla del GamePad
                        return@awaitEachGesture
                    }
                    fun report(pos: Offset, isDown: Boolean) {
                        val (fx, fy) = FullScreenMetrics.fraction(r, pos.x, pos.y)
                        ButtonState.setTouch(fx, fy, isDown)
                    }
                    down.consume()
                    Haptics.tap(view, HapticFeedbackConstants.CLOCK_TICK)
                    var last = down.position
                    finger = last
                    report(last, true)
                    drag(down.id) { change ->
                        change.consume()
                        last = change.position
                        finger = last
                        report(last, true)
                    }
                    finger = null
                    report(last, false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (!hasImage) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.touch_screen),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PepoColors.TextDim
                )
                if (screen != null) {
                    Text(
                        screenStatusText(status?.value),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = PepoColors.TextDim,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp, start = 12.dp, end = 12.dp)
                    )
                }
            }
        }
        finger?.let { p ->
            val half = with(LocalDensity.current) { (dot / 2).toPx() }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset((p.x - half).roundToInt(), (p.y - half).roundToInt()) }
                    .size(dot)
                    .background(PepoColors.Blue, CircleShape)
            )
        }
    }
}

/**
 * Cabecera plegable del GamePad (Wii U, Pro Controller y Switch): en la banda
 * de cabecera, centrada, la pastilla con el modo («Wii U», «Switch») y, a su
 * lado, «Teclado», que se ve siempre y está a un toque mientras se juega.
 *
 * Al tocar la pastilla se despliega la tarjeta con lo que antes iba apretado
 * en una línea: el PC y «Salir», el estado («J1 · GamePad · 23 ms», o
 * «Activando Wii U…») con el ritmo de la doble pantalla, y los chips de modo
 * del Jugador 1. El teclado no entra en la tarjeta: se queda fuera.
 */
@Composable
internal fun GamePadCollapsibleHeader(
    link: UiLink,
    operative: Boolean,
    wantedMode: String,
    screen: ScreenClient<Bitmap>?,
    onKeyboard: (() -> Unit)?,
    onExpandedChange: (Boolean) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    CollapsibleHeader(
        link = link,
        // Por Bluetooth no hay enlace con el receptor: la pastilla dice lo que es
        label = LocalDirectDsuPad.current?.title ?: LocalBtPad.current?.title ?: GamePadHeaderText.handle(
            connected = link is UiLink.Connected,
            connecting = link is UiLink.Connecting,
            // el modo que se quiere: Wii U ya se lee aunque falte el eco
            mode = modeLabel(wantedMode),
            connectingText = stringResource(R.string.status_connecting),
            disconnectedText = stringResource(R.string.status_disconnected)
        ),
        modifier = modifier,
        // los 44 dp de la caja táctil de la pastilla son justo la banda de
        // cabecera (38) y su hueco (6): nada de debajo se mueve
        topPadding = 0.dp,
        beside = {
            // Texto para el teclado en pantalla de Cemu (GamePad y Pro): al
            // lado de la pastilla, nunca dentro de la tarjeta. Con la letra
            // grande no puede estirar la fila más allá de la banda (44 dp)
            if (onKeyboard != null) {
                KeyboardButton(compact = true, modifier = Modifier.heightIn(max = 44.dp), onClick = onKeyboard)
            }
        },
        onExpandedChange = onExpandedChange,
        // Esperando el eco del modo el mando está inerte: la tarjeta se queda
        // (es lo que explica el «Activando…» y donde están los chips y Salir)
        autoCollapse = operative
    ) {
        GamePadHeaderCard(link, operative, wantedMode, screen, onDisconnect)
    }
}

/** Las filas de la tarjeta del GamePad, una debajo de otra. */
@Composable
private fun GamePadHeaderCard(
    link: UiLink,
    operative: Boolean,
    wantedMode: String,
    screen: ScreenClient<Bitmap>?,
    onDisconnect: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val localTitle = LocalDirectDsuPad.current?.title ?: LocalBtPad.current?.title
        if (link is UiLink.Reconnecting) {
            ReconnectingLabel(link, MaterialTheme.typography.bodyMedium)
        } else {
            Text(
                when {
                    localTitle != null -> localTitle
                    else -> when (link) {
                    is UiLink.Connected -> link.pcName
                    is UiLink.Connecting -> stringResource(R.string.status_connecting)
                    else -> stringResource(R.string.status_disconnected)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                // un nombre de PC largo no echa a «Salir» fuera de la tarjeta
                modifier = Modifier.widthIn(max = 160.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = onDisconnect) {
            Text(stringResource(R.string.exit), color = PepoColors.Error, style = MaterialTheme.typography.bodyMedium)
        }
    }
    // Por Bluetooth: el estado y a qué equipo conectarse
    LocalBtPad.current?.controls?.invoke()
    LocalDirectDsuPad.current?.controls?.invoke()
    if (link is UiLink.Connected) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val retroChoice by LinkState.retroLayoutChoice.collectAsState()
            val padName = when {
                wantedMode == LinkState.MODE_RETROARCH -> RetroLayouts.byId(LinkState.wouldBeRetroLayout(link, retroChoice))?.name ?: stringResource(R.string.retropad)
                wantedMode == LinkState.MODE_GAMEPAD -> stringResource(R.string.mode_gamepad)
                wantedMode == LinkState.MODE_SWITCH && link.pad == LinkState.PAD_JOYCONS -> stringResource(R.string.switch_layout_dual)
                wantedMode == LinkState.MODE_SWITCH || link.pad == LinkState.PAD_PRO -> stringResource(R.string.pro_controller)
                else -> stringResource(R.string.gamepad)
            }
            Text(
                GamePadHeaderText.status(
                    operative = operative,
                    player = link.player,
                    padName = padName,
                    rttMs = link.rttMs,
                    activating = stringResource(
                        when (wantedMode) {
                            LinkState.MODE_SWITCH -> R.string.activating_switch
                            LinkState.MODE_RETROARCH -> R.string.activating_retroarch
                            LinkState.MODE_GAMEPAD -> R.string.activating_gamepad
                            else -> R.string.activating_wiiu
                        }
                    )
                ),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            // Barato: el cliente lo publica una vez por segundo
            val fps = screen?.fps?.collectAsState()?.value ?: 0
            if (fps > 0) {
                Text(
                    stringResource(R.string.screen_fps, fps),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    maxLines = 1
                )
            }
        }
        // RetroArch: el juego cargado (lo que RetroArch acaba de abrir, según el PC)
        if (wantedMode == LinkState.MODE_RETROARCH && link.game != null && link.game.title.isNotEmpty()) {
            Text(
                listOf(link.game.title, link.game.core).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = PepoColors.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val hasControls = link.slot == 0 ||
            (wantedMode == LinkState.MODE_SWITCH && link.supportsSwitch) ||
            (operative && Route.isRetroArch(link))
        if (hasControls) {
            androidx.compose.material3.HorizontalDivider(color = PepoColors.CardBorder.copy(alpha = 0.6f))
        }
        if (link.slot == 0) {
            // Mientras se espera el eco, Wii U ya va marcado (es lo pedido)
            ModeChips(
                current = if (operative) link.mode else wantedMode,
                supportsCemu = link.supportsCemu,
                supportsSwitch = link.supportsSwitch,
                supportsRetroArch = link.supportsRetroArch,
                supportsGamepad = link.supportsGamepad,
                androidReceiver = link.platform == "android",
                compact = true
            )
        }
        // Switch / Switch 2: selector de layout (Pro, 2 Joy-Con, 1 Joy-Con vertical I/D)
        if (wantedMode == LinkState.MODE_SWITCH && link.supportsSwitch) {
            val ctx = LocalContext.current
            dev.pepotech.pepomote.ui.components.SwitchLayoutBar(
                current = link.pad,
                compact = true,
                onSelect = { next ->
                    if (next == LinkState.PAD_JOYCON_L || next == LinkState.PAD_JOYCON_R) {
                        AppPrefs.setJoyConSide(ctx, next)
                        LinkState.setPadMouse(false)
                    }
                    AppPrefs.setPad(ctx, LinkState.MODE_SWITCH, next)
                    if (link.mode == LinkState.MODE_SWITCH) {
                        LinkState.sendPad?.invoke(next)
                    } else if (next == LinkState.PAD_JOYCON_L || next == LinkState.PAD_JOYCON_R) {
                        LinkState.requestJoyCon(next)
                    }
                }
            )
        }
        // RetroArch: guardar/cargar estado, ranura, rebobinar, pausa…
        if (operative && Route.isRetroArch(link)) {
            dev.pepotech.pepomote.ui.components.RetroArchHotkeys(link, compact = true)
        }
    }
}


/**
 * Pantalla táctil del GamePad: rectángulo 16:9 con marco fino. Un solo
 * dedo; mientras esté, su posición dentro del rectángulo (recortada a 0..1)
 * va como fracción 0..65535 con FLAG_TOUCH; al soltar, sin dedo.
 *
 * Con el canal de pantalla abierto pinta la imagen del GamePad de Cemu
 * ocupando la zona entera (la fuente es 16:9; si no lo fuera, letterbox
 * centrado), con filtro lineal y solo en la fase de dibujo: cada imagen
 * invalida el dibujo, no la composición. Al pintarla avisa al cliente
 * ([ScreenClient.shown]) y entonces sale la confirmación al receptor. Sin
 * imagen: la etiqueta de siempre y la última línea de estado del receptor
 * (o «Conectando la pantalla…»). El mapeo táctil es el mismo con o sin imagen.
 */
@Composable
private fun TouchScreen(width: Dp, height: Dp, screen: ScreenClient<Bitmap>?) {
    val view = LocalView.current
    var finger by remember { mutableStateOf<Offset?>(null) }
    val shape = RoundedCornerShape(10.dp)
    val dot = 14.dp
    val image = screen?.image?.collectAsState()
    val status = screen?.status?.collectAsState()
    val hasImage by remember(image) { derivedStateOf { image?.value != null } }
    val paint = remember { Paint().apply { isFilterBitmap = true } }
    val dst = remember { RectF() }

    Box(
        modifier = Modifier
            .size(width, height)
            .clip(shape)
            .background(PepoColors.Card, shape)
            .drawBehind {
                val img = image?.value ?: return@drawBehind
                val bmp = img.bitmap
                val bw = bmp.width.toFloat()
                val bh = bmp.height.toFloat()
                if (bw <= 0f || bh <= 0f) return@drawBehind
                // Escalada a la zona conservando la proporción; un 16:9 de
                // verdad la cubre entera (sin hilo de fondo por el redondeo)
                val scale = minOf(size.width / bw, size.height / bh)
                val dw = (bw * scale).let { if (it > size.width - 1f) size.width else it }
                val dh = (bh * scale).let { if (it > size.height - 1f) size.height else it }
                val left = (size.width - dw) / 2f
                val top = (size.height - dh) / 2f
                dst.set(left, top, left + dw, top + dh)
                drawIntoCanvas { it.nativeCanvas.drawBitmap(bmp, null, dst, paint) }
                screen?.shown(img.seq)
            }
            .border(1.5.dp, if (finger != null) PepoColors.Glow else PepoColors.CardBorder, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun report(pos: Offset, down: Boolean) {
                        val fx = (pos.x / size.width).coerceIn(0f, 1f)
                        val fy = (pos.y / size.height).coerceIn(0f, 1f)
                        ButtonState.setTouch((fx * 65535f).roundToInt(), (fy * 65535f).roundToInt(), down)
                    }
                    val down = awaitFirstDown()
                    down.consume()
                    Haptics.tap(view, HapticFeedbackConstants.CLOCK_TICK)
                    var last = down.position
                    finger = last
                    report(last, true)
                    drag(down.id) { change ->
                        change.consume()
                        last = change.position
                        finger = last
                        report(last, true)
                    }
                    finger = null
                    report(last, false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (!hasImage) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.touch_screen), style = MaterialTheme.typography.bodyMedium)
                if (screen != null) {
                    Text(
                        screenStatusText(status?.value),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp, start = 12.dp, end = 12.dp)
                    )
                }
            }
        }
        finger?.let { p ->
            val half = with(LocalDensity.current) { (dot / 2).toPx() }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset((p.x - half).roundToInt(), (p.y - half).roundToInt()) }
                    .size(dot)
                    .background(PepoColors.Blue, CircleShape)
            )
        }
    }
}

/**
 * Rotación actual de la pantalla (`Surface.ROTATION_*`). Sigue tanto el
 * cambio de configuración (vertical → apaisado al entrar) como el giro de
 * 180° entre los dos apaisados, que no cambia la configuración pero sí la
 * pantalla (DisplayManager lo avisa).
 */
@Composable
internal fun rememberDisplayRotation(): Int {
    val view = LocalView.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var rotation by remember { mutableIntStateOf(view.display?.rotation ?: Surface.ROTATION_0) }

    LaunchedEffect(configuration) {
        rotation = view.display?.rotation ?: rotation
    }
    DisposableEffect(view) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                rotation = view.display?.rotation ?: rotation
            }
        }
        dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose { dm.unregisterDisplayListener(listener) }
    }
    return rotation
}

/** Estado del canal de pantalla, traducido (los centinelas de [ScreenClient]). */
@Composable
private fun screenStatusText(status: String?): String = when {
    status == null -> stringResource(R.string.screen_connecting)
    status == ScreenClient.STATUS_UNAVAILABLE -> stringResource(R.string.screen_unavailable)
    status == ScreenClient.STATUS_RECONNECTING -> stringResource(R.string.screen_reconnecting)
    status.startsWith(ScreenClient.STATUS_DETAIL) -> stringResource(R.string.screen_unavailable_detail, status.removePrefix(ScreenClient.STATUS_DETAIL))
    else -> status
}

/**
 * Barra física de 4 LEDs de jugador (J1–J4) en el centro del mando universal.
 * Enciende el LED del jugador activo con el acento elegido ([PepoColors.Blue]).
 */
@Composable
private fun PlayerLedBar(player: Int, modifier: Modifier = Modifier) {
    val accent = PepoColors.Blue
    val off = PepoColors.CardBorder.copy(alpha = 0.7f)
    val housing = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .background(PepoColors.Card.copy(alpha = 0.9f), housing)
            .border(1.dp, PepoColors.CardBorder, housing)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (slot in 1..4) {
            val lit = slot == player
            Box(
                Modifier
                    .size(width = 6.dp, height = 4.dp)
                    .drawBehind {
                        if (lit) {
                            drawCircle(
                                color = accent.copy(alpha = 0.35f),
                                radius = size.maxDimension * 1.15f
                            )
                        }
                    }
                    .background(if (lit) accent else off, RoundedCornerShape(2.dp))
            )
        }
    }
}

/**
 * Indicador interactivo de giroscopio en tiempo real en la parte inferior central:
 * - Refleja en vivo la inclinación/giro del móvil leyendo [tiltX]/[tiltY] solo en
 *   fase de dibujo (cero recomposiciones).
 * - Toque corto: activa o bloquea el giroscopio al instante.
 * - Mantener pulsado: abre Ajustes del mando directo en la pestaña Movimiento.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GyroQuickIndicator(
    enabled: Boolean,
    compact: Boolean,
    tiltX: () -> Float,
    tiltY: () -> Float,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val desc = stringResource(R.string.pad_gyro_quick_cd)
    val accent = PepoColors.Blue
    val dim = PepoColors.TextDim
    val border = if (enabled) accent else PepoColors.CardBorder
    val shape = if (compact) CircleShape else RoundedCornerShape(16.dp)

    Row(
        modifier = modifier
            .clip(shape)
            .background(PepoColors.Card.copy(alpha = 0.92f), shape)
            .border(1.4.dp, border, shape)
            .combinedClickable(
                onClick = onToggle,
                onLongClick = onLongPress
            )
            .semantics(mergeDescendants = true) { contentDescription = desc }
            .padding(
                horizontal = if (compact) 5.dp else 9.dp,
                vertical = 5.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (enabled) {
            Canvas(Modifier.size(20.dp)) {
                val r = size.minDimension / 2f
                val c = center
                // Aro exterior y cruceta de referencia
                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = r - 1.dp.toPx(),
                    center = c,
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawLine(
                    color = dim.copy(alpha = 0.35f),
                    start = Offset(c.x - r * 0.55f, c.y),
                    end = Offset(c.x + r * 0.55f, c.y),
                    strokeWidth = 0.8.dp.toPx()
                )
                drawLine(
                    color = dim.copy(alpha = 0.35f),
                    start = Offset(c.x, c.y - r * 0.55f),
                    end = Offset(c.x, c.y + r * 0.55f),
                    strokeWidth = 0.8.dp.toPx()
                )
                // Punto vivo de inclinación/giro acotado al círculo interior
                var tx = tiltX()
                var ty = tiltY()
                val mag = kotlin.math.hypot(tx, ty)
                if (mag > 1f) {
                    tx /= mag
                    ty /= mag
                }
                val travel = r * 0.58f
                val dotCenter = Offset(c.x + tx * travel, c.y + ty * travel)
                drawCircle(color = accent.copy(alpha = 0.30f), radius = 5.dp.toPx(), center = dotCenter)
                drawCircle(color = accent, radius = 2.8.dp.toPx(), center = dotCenter)
            }
        } else {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                Ico(R.drawable.ms_lock, dim, 15.dp)
            }
        }
        if (!compact) {
            Text(
                text = stringResource(if (enabled) R.string.pad_gyro_on else R.string.pad_gyro_locked),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (enabled) accent else dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

