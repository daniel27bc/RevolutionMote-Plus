package dev.pepotech.pepomote.control

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import dev.pepotech.pepomote.service.BtHidForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors

/**
 * El móvil como teclado, ratón o mando Bluetooth de verdad (perfil HID Device,
 * Android 9+). El PC, la tele o la tablet lo emparejan desde su Bluetooth sin
 * instalar nada.
 *
 * Usa perfiles separados ([BtHidProfile.KBM] vs [BtHidProfile.GAMEPAD]) y
 * responde a todas las peticiones del protocolo HID (`GET_REPORT`,
 * `SET_REPORT` de LEDs, `SET_PROTOCOL` Boot/Report y desconexión virtual) para
 * evitar cortes al segundo o teclados sin respuesta en hosts estrictos.
 *
 * Ojo: un teclado Bluetooth manda TECLAS, no letras. El texto se teclea con
 * la distribución estadounidense (QWERTY US); para enviar texto Unicode real
 * a otro Android usa el modo Servidor por Wi-Fi.
 */
@SuppressLint("MissingPermission")
object BtHid {
    enum class Status { UNSUPPORTED, OFF, NO_PERMISSION, STARTING, READY, CONNECTING, CONNECTED }

    data class State(val status: Status, val host: String? = null)

    private val _state = MutableStateFlow(State(Status.OFF))
    val state: StateFlow<State> = _state

    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var adapter: BluetoothAdapter? = null
    private var activeProfile: BtHidProfile = BtHidProfile.KBM
    @Volatile
    private var protocolMode: Byte = BtHidSpec.PROTOCOL_REPORT_MODE
    @Volatile
    private var ledState: Byte = 0
    @Volatile
    private var registered = false
    private var regRetried = false
    private var sessionToken = 0

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "bt-hid").apply { isDaemon = true } }
    private val mainHandler = Handler(Looper.getMainLooper())

    // Estado de los informes (también se devuelven en onGetReport)
    private var buttons = 0
    private var wheelAcc = 0
    private var modifiers = 0
    private val keys = ArrayList<Int>()
    private var consumer = 0
    @Volatile private var lastKeyboard = BtHidSpec.EMPTY_KEYBOARD.copyOf()
    @Volatile private var lastMouse = BtHidSpec.EMPTY_MOUSE.copyOf()
    @Volatile private var lastConsumer = BtHidSpec.EMPTY_CONSUMER.copyOf()
    @Volatile private var lastPad: ByteArray? = null

    /** Informes pendientes (el texto va tecla a tecla, a ritmo del tick). */
    private val outbox = ConcurrentLinkedQueue<Pair<Int, ByteArray>>()

    /** ¿Este móvil puede hacer de teclado y ratón Bluetooth? */
    fun supported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        return (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter != null
    }

    /** Permisos que hay que pedir antes de [start] (Android 12+). */
    val permissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT, android.Manifest.permission.BLUETOOTH_ADVERTISE)
        } else emptyArray()

    /** Nombres con los que se ve el móvil mientras hace de mando o de teclado. */
    const val NAME_KBM = "RevolutionMote+ Teclado"
    const val NAME_PAD = "RevolutionMote+ Mando"

    private const val PREFS = "bt_hid"
    private const val KEY_ORIGINAL_NAME = "originalName"
    private const val REG_WATCHDOG_MS = 4500L

    private var appContext: Context? = null
    private var btWatcher: BroadcastReceiver? = null

    /**
     * Se anuncia con el perfil HID pedido ([BtHidProfile.KBM] o
     * [BtHidProfile.GAMEPAD]). Idempotente para el mismo perfil; si cambia el
     * perfil, re-registra limpiamente el descriptor SDP.
     */
    fun start(context: Context, profile: BtHidProfile = BtHidProfile.KBM) {
        if (Build.VERSION.SDK_INT < 28) {
            _state.value = State(Status.UNSUPPORTED)
            return
        }
        val app = context.applicationContext
        appContext = app
        if (hid != null && activeProfile == profile && _state.value.status != Status.OFF) {
            rename(profile.visibleName)
            return
        }
        if (hid != null && activeProfile != profile) {
            stopInternal(restoreOriginalName = false)
        }
        activeProfile = profile
        regRetried = false
        protocolMode = BtHidSpec.PROTOCOL_REPORT_MODE
        ledState = 0
        registered = false
        val token = ++sessionToken

        val manager = app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val a = manager?.adapter
        if (a == null) {
            _state.value = State(Status.UNSUPPORTED)
            return
        }
        adapter = a
        watchBluetooth(app)
        if (!a.isEnabled) {
            _state.value = State(Status.OFF)
            return
        }
        _state.value = State(Status.STARTING)
        BtHidForegroundService.start(app, profile)
        val ok = try {
            a.getProfileProxy(app, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                    if (Build.VERSION.SDK_INT < 28 || p != BluetoothProfile.HID_DEVICE) return
                    val h = proxy as BluetoothHidDevice
                    if (token != sessionToken) {
                        runCatching { a.closeProfileProxy(BluetoothProfile.HID_DEVICE, h) }
                        return
                    }
                    hid = h
                    register(h, profile, token)
                }

                override fun onServiceDisconnected(p: Int) {
                    if (token != sessionToken) return
                    hid = null
                    host = null
                    registered = false
                    protocolMode = BtHidSpec.PROTOCOL_REPORT_MODE
                    _state.value = State(Status.OFF)
                }
            }, BluetoothProfile.HID_DEVICE)
        } catch (_: SecurityException) {
            BtHidForegroundService.stop(app)
            _state.value = State(Status.NO_PERMISSION)
            return
        }
        if (!ok) {
            BtHidForegroundService.stop(app)
            _state.value = State(Status.UNSUPPORTED)
            return
        }
        rename(profile.visibleName)
    }

    /** Compatibilidad para llamadores por nombre visible. */
    fun start(context: Context, visibleName: String) {
        val profile = if (visibleName == NAME_PAD) BtHidProfile.GAMEPAD else BtHidProfile.KBM
        start(context, profile)
    }

    /** Re-registra el perfil HID desde cero (útil si el stack Bluetooth se quedó atascado). */
    fun restart(context: Context) {
        val profile = activeProfile
        stopInternal(restoreOriginalName = false)
        start(context, profile)
    }

    /** Pone el nombre visible, guardando antes el del móvil (una sola vez). */
    private fun rename(visibleName: String) {
        val a = adapter ?: return
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        try {
            val current = a.name
            if (!prefs.contains(KEY_ORIGINAL_NAME) && current != null && current != NAME_KBM && current != NAME_PAD) {
                prefs.edit().putString(KEY_ORIGINAL_NAME, current).commit()
            }
            if (current != visibleName) a.setName(visibleName)
        } catch (_: SecurityException) {
        }
    }

    /** Devuelve al móvil su nombre de siempre, si se le cambió. */
    fun restoreName(context: Context) {
        if (hid != null) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val original = prefs.getString(KEY_ORIGINAL_NAME, null) ?: return
        val a = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return
        try {
            if (a.isEnabled && a.setName(original)) prefs.edit().remove(KEY_ORIGINAL_NAME).apply()
        } catch (_: SecurityException) {
        }
    }

    /**
     * Observa emparejamientos nuevos y encendido/apagado de Bluetooth:
     * - Al emparejar con una tablet/Android, conecta activamente con doble
     *   reintento (1,2 s y 3,5 s) por si el descubrimiento SDP tarda.
     * - Al encender Bluetooth con la pantalla abierta, arranca el perfil solo.
     */
    private fun watchBluetooth(context: Context) {
        if (btWatcher != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                        if (state != BluetoothDevice.BOND_BONDED) return
                        val device: BluetoothDevice = (if (Build.VERSION.SDK_INT >= 33) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }) ?: return
                        val token = sessionToken
                        mainHandler.postDelayed({
                            if (token == sessionToken && host == null) connect(device)
                        }, 1200)
                        mainHandler.postDelayed({
                            if (token == sessionToken && host == null) connect(device)
                        }, 3500)
                    }
                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        val btState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                        when (btState) {
                            BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                                host = null
                                registered = false
                                _state.value = State(Status.OFF)
                            }
                            BluetoothAdapter.STATE_ON -> {
                                if (hid == null && appContext != null && _state.value.status == Status.OFF) {
                                    start(appContext!!, activeProfile)
                                }
                            }
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        btWatcher = receiver
    }

    @RequiresApi(28)
    private fun register(h: BluetoothHidDevice, profile: BtHidProfile, token: Int) {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            profile.sdpName,
            profile.sdpDescription,
            "RevolutionMote+",
            profile.subclass,
            BtHidSpec.descriptor(profile)
        )
        // En algunas ROMs (HyperOS/MIUI), un registro anterior sin cerrar
        // bloquea el nuevo hasta pasar un unregisterApp() previo.
        val watchdog = Runnable {
            if (token == sessionToken && !registered && !regRetried && hid === h) {
                regRetried = true
                runCatching { h.unregisterApp() }
                mainHandler.postDelayed({
                    if (token == sessionToken && !registered && hid === h) {
                        register(h, profile, token)
                    }
                }, 400)
            }
        }
        mainHandler.postDelayed(watchdog, REG_WATCHDOG_MS)

        try {
            val ok = h.registerApp(sdp, null, null, executor, object : BluetoothHidDevice.Callback() {
                override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, isRegistered: Boolean) {
                    if (token != sessionToken) return
                    mainHandler.removeCallbacks(watchdog)
                    registered = isRegistered
                    if (isRegistered) {
                        protocolMode = BtHidSpec.PROTOCOL_REPORT_MODE
                        _state.value = State(Status.READY)
                        // Si ya estaba emparejado con este equipo, que vuelva solo
                        pluggedDevice?.let { dev ->
                            mainHandler.postDelayed({
                                if (token == sessionToken && host == null) runCatching { h.connect(dev) }
                            }, 250)
                        }
                    } else if (_state.value.status != Status.UNSUPPORTED) {
                        host = null
                        _state.value = State(Status.OFF)
                    }
                }

                override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
                    if (token != sessionToken) return
                    when (state) {
                        BluetoothProfile.STATE_CONNECTING -> {
                            _state.value = State(Status.CONNECTING, nameOf(device))
                        }
                        BluetoothProfile.STATE_CONNECTED -> {
                            host = device
                            protocolMode = BtHidSpec.PROTOCOL_REPORT_MODE
                            _state.value = State(Status.CONNECTED, nameOf(device))
                        }
                        BluetoothProfile.STATE_DISCONNECTED -> {
                            if (host == null || host == device) {
                                host = null
                                protocolMode = BtHidSpec.PROTOCOL_REPORT_MODE
                                outbox.clear()
                                _state.value = State(if (registered) Status.READY else Status.OFF)
                            }
                        }
                    }
                }

                override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
                    if (token != sessionToken) return
                    val reply = BtHidSpec.replyForGetReport(
                        profile = profile,
                        protocolMode = protocolMode,
                        type = type,
                        id = id.toInt() and 0xFF,
                        lastKeyboard = lastKeyboard,
                        lastMouse = lastMouse,
                        lastConsumer = lastConsumer,
                        lastGamepad = lastPad ?: BtPadReport.NEUTRAL,
                        ledState = ledState
                    )
                    runCatching {
                        if (reply != null) {
                            val trimmed = if (bufferSize > 0 && reply.size > bufferSize) reply.copyOf(bufferSize) else reply
                            h.replyReport(device, type, id, trimmed)
                        } else {
                            h.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
                        }
                    }
                }

                override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray?) {
                    if (token != sessionToken) return
                    val res = BtHidSpec.handleSetReport(type, id.toInt() and 0xFF, data)
                    res.ledState?.let { ledState = it }
                    runCatching { h.reportError(device, res.handshake) }
                }

                override fun onSetProtocol(device: BluetoothDevice, protocol: Byte) {
                    if (token != sessionToken) return
                    protocolMode = protocol
                }

                override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray?) {
                    if (token != sessionToken) return
                    val id = reportId.toInt() and 0xFF
                    if ((id == BtHidSpec.ID_KEYBOARD || id == 0) && data != null && data.isNotEmpty()) {
                        ledState = data[0]
                    }
                }

                override fun onVirtualCableUnplug(device: BluetoothDevice) {
                    if (token != sessionToken) return
                    if (host == device) {
                        host = null
                        protocolMode = BtHidSpec.PROTOCOL_REPORT_MODE
                        outbox.clear()
                        _state.value = State(if (registered) Status.READY else Status.OFF)
                    }
                }
            })
            if (!ok) {
                mainHandler.removeCallbacks(watchdog)
                _state.value = State(Status.UNSUPPORTED)
            }
        } catch (_: SecurityException) {
            mainHandler.removeCallbacks(watchdog)
            _state.value = State(Status.NO_PERMISSION)
        }
    }

    /** Equipos ya emparejados con el móvil (para conectarse a uno con un toque). */
    fun bonded(): List<BluetoothDevice> = try {
        adapter?.bondedDevices?.toList().orEmpty()
    } catch (_: SecurityException) {
        emptyList()
    }

    /** Nombre del equipo (o su dirección si no se puede leer). */
    fun nameOf(device: BluetoothDevice): String = try {
        device.name ?: device.address
    } catch (_: SecurityException) {
        device.address
    }

    fun connect(device: BluetoothDevice) {
        if (Build.VERSION.SDK_INT < 28) return
        val h = hid ?: return
        try {
            if (host != null && host != device) runCatching { h.disconnect(host) }
            _state.value = State(Status.CONNECTING, nameOf(device))
            if (!h.connect(device) && host == null) {
                _state.value = State(if (registered) Status.READY else Status.OFF)
            }
        } catch (_: SecurityException) {
        }
    }

    fun stop() = stopInternal(restoreOriginalName = true)

    private fun stopInternal(restoreOriginalName: Boolean) {
        sessionToken++
        mainHandler.removeCallbacksAndMessages(null)
        releaseAll()
        pump()
        outbox.clear()
        val oldHid = hid
        val oldAdapter = adapter
        if (Build.VERSION.SDK_INT >= 28 && oldHid != null) {
            try {
                host?.let { oldHid.disconnect(it) }
                oldHid.unregisterApp()
            } catch (_: SecurityException) {
            }
            // Cerrar el proxy evita que HyperOS/MIUI deje el perfil bloqueado al volver a abrirlo
            runCatching { oldAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, oldHid) }
        }
        hid = null
        host = null
        registered = false
        protocolMode = BtHidSpec.PROTOCOL_REPORT_MODE
        _state.value = State(Status.OFF)
        appContext?.let { c ->
            BtHidForegroundService.stop(c)
            if (restoreOriginalName) {
                btWatcher?.let { runCatching { c.unregisterReceiver(it) } }
                btWatcher = null
                restoreName(c)
            }
        }
    }

    // --- Ratón ---

    fun move(dx: Int, dy: Int) {
        var x = dx
        var y = dy
        // Los informes van de −127 a 127: un movimiento grande se parte
        while (x != 0 || y != 0) {
            val sx = x.coerceIn(-127, 127)
            val sy = y.coerceIn(-127, 127)
            val report = byteArrayOf(buttons.toByte(), sx.toByte(), sy.toByte(), 0)
            lastMouse = byteArrayOf(buttons.toByte(), 0, 0, 0)
            outbox += BtHidSpec.ID_MOUSE to report
            x -= sx
            y -= sy
        }
    }

    fun mouseButton(index: Int, down: Boolean) {
        buttons = if (down) buttons or (1 shl index) else buttons and (1 shl index).inv()
        val report = byteArrayOf(buttons.toByte(), 0, 0, 0)
        lastMouse = report
        outbox += BtHidSpec.ID_MOUSE to report
    }

    /** Rueda en 1/120 de muesca; aquí cuenta por muescas. */
    fun wheel(units: Int) {
        wheelAcc += units
        val notches = wheelAcc / 120
        if (notches == 0) return
        wheelAcc -= notches * 120
        lastMouse = byteArrayOf(buttons.toByte(), 0, 0, 0)
        outbox += BtHidSpec.ID_MOUSE to byteArrayOf(buttons.toByte(), 0, 0, notches.coerceIn(-127, 127).toByte())
    }

    // --- Mando ---

    /** El estado del mando ([BtPadReport.build]); solo sale si cambió. */
    fun gamepad(report: ByteArray) {
        if (!BtHidSpec.supportsReportId(activeProfile, BtHidSpec.ID_GAMEPAD)) return
        if (lastPad?.contentEquals(report) == true) return
        lastPad = report
        outbox += BtHidSpec.ID_GAMEPAD to report
    }

    // --- Teclado ---

    fun key(name: String, down: Boolean) {
        val media = HidKeys.consumerBit(name)
        if (media != 0) {
            consumer = if (down) consumer or media else consumer and media.inv()
            val report = byteArrayOf(consumer.toByte())
            lastConsumer = report
            outbox += BtHidSpec.ID_CONSUMER to report
            return
        }
        val mod = HidKeys.modifierBit(name)
        if (mod != 0) {
            modifiers = if (down) modifiers or mod else modifiers and mod.inv()
        } else {
            val code = HidKeys.usage(name) ?: return
            if (down) {
                if (code !in keys && keys.size < 6) keys += code
            } else {
                keys.remove(code)
            }
        }
        val report = keyboardReport(modifiers, keys)
        lastKeyboard = report
        outbox += BtHidSpec.ID_KEYBOARD to report
    }

    /** Teclea un texto (QWERTY US), tecla a tecla. */
    fun type(text: String) {
        for (c in text) {
            val (code, shift) = HidKeys.forChar(c) ?: continue
            val mods = modifiers or (if (shift) HidKeys.SHIFT else 0)
            outbox += BtHidSpec.ID_KEYBOARD to keyboardReport(mods, listOf(code))
            val released = keyboardReport(modifiers, keys)
            lastKeyboard = released
            outbox += BtHidSpec.ID_KEYBOARD to released
        }
    }

    fun releaseAll() {
        buttons = 0
        modifiers = 0
        keys.clear()
        wheelAcc = 0
        lastMouse = BtHidSpec.EMPTY_MOUSE.copyOf()
        lastKeyboard = BtHidSpec.EMPTY_KEYBOARD.copyOf()
        outbox += BtHidSpec.ID_MOUSE to lastMouse
        outbox += BtHidSpec.ID_KEYBOARD to lastKeyboard
        if (consumer != 0) {
            consumer = 0
            lastConsumer = BtHidSpec.EMPTY_CONSUMER.copyOf()
            outbox += BtHidSpec.ID_CONSUMER to lastConsumer
        }
        if (lastPad != null) {
            lastPad = null
            if (BtHidSpec.supportsReportId(activeProfile, BtHidSpec.ID_GAMEPAD)) {
                outbox += BtHidSpec.ID_GAMEPAD to BtPadReport.NEUTRAL
            }
        }
    }

    private fun keyboardReport(mods: Int, codes: List<Int>): ByteArray {
        val r = ByteArray(8)
        r[0] = mods.toByte()
        for ((i, c) in codes.take(6).withIndex()) r[2 + i] = c.toByte()
        return r
    }

    /** Quedan informes por mandar (el reloj de [Kbm] no puede dormirse). */
    val pending: Boolean get() = outbox.isNotEmpty()

    /**
     * Manda lo pendiente (lo llama el tick de [Kbm], cada 8 ms). Como mucho
     * unos pocos informes de teclado por vuelta, para que el texto no se
     * coma letras en equipos lentos.
     */
    @Synchronized
    fun pump() {
        if (Build.VERSION.SDK_INT < 28) return
        val h = hid ?: run { outbox.clear(); return }
        val d = host ?: run { outbox.clear(); return }
        var keyboard = 0
        while (true) {
            val next = outbox.peek() ?: break
            if (next.first == BtHidSpec.ID_KEYBOARD && keyboard >= 2) break
            outbox.poll()
            if (next.first == BtHidSpec.ID_KEYBOARD) keyboard++
            val wire = BtHidSpec.wireReport(activeProfile, protocolMode, next.first, next.second) ?: continue
            try {
                h.sendReport(d, wire.first, wire.second)
            } catch (_: SecurityException) {
                outbox.clear()
                return
            }
        }
    }
}

/** Códigos de uso HID (página de teclado) por nombre `KeyboardEvent.code`. */
object HidKeys {
    const val SHIFT = 0x02

    fun modifierBit(name: String): Int = when (name) {
        "ControlLeft" -> 0x01
        "ShiftLeft" -> 0x02
        "AltLeft" -> 0x04
        "MetaLeft" -> 0x08
        "ControlRight" -> 0x10
        "ShiftRight" -> 0x20
        "AltRight" -> 0x40
        "MetaRight" -> 0x80
        else -> 0
    }

    /** Bit de una tecla multimedia en el informe Consumer (0 = no lo es). */
    fun consumerBit(name: String): Int = when (name) {
        "MediaPlayPause" -> 0x01
        "MediaTrackNext" -> 0x02
        "MediaTrackPrevious" -> 0x04
        "AudioVolumeMute" -> 0x08
        "AudioVolumeUp" -> 0x10
        "AudioVolumeDown" -> 0x20
        else -> 0
    }

    fun usage(name: String): Int? {
        if (name.length == 4 && name.startsWith("Key") && name[3] in 'A'..'Z') return 0x04 + (name[3] - 'A')
        if (name.length == 6 && name.startsWith("Digit") && name[5] in '0'..'9') {
            return if (name[5] == '0') 0x27 else 0x1E + (name[5] - '1')
        }
        if (name.startsWith("F")) name.drop(1).toIntOrNull()?.let { n -> if (n in 1..12) return 0x3A + n - 1 }
        if (name.length == 7 && name.startsWith("Numpad") && name[6] in '0'..'9') {
            return if (name[6] == '0') 0x62 else 0x59 + (name[6] - '1')
        }
        return when (name) {
            "NumLock" -> 0x53
            "NumpadDivide" -> 0x54
            "NumpadMultiply" -> 0x55
            "NumpadSubtract" -> 0x56
            "NumpadAdd" -> 0x57
            "NumpadDecimal" -> 0x63
            "Enter", "NumpadEnter" -> 0x28
            "Escape" -> 0x29
            "Backspace" -> 0x2A
            "Tab" -> 0x2B
            "Space" -> 0x2C
            "Minus" -> 0x2D
            "Equal" -> 0x2E
            "BracketLeft" -> 0x2F
            "BracketRight" -> 0x30
            "Backslash" -> 0x31
            "Semicolon" -> 0x33
            "Quote" -> 0x34
            "Backquote" -> 0x35
            "Comma" -> 0x36
            "Period" -> 0x37
            "Slash" -> 0x38
            "CapsLock" -> 0x39
            "PrintScreen" -> 0x46
            "Pause" -> 0x48
            "Insert" -> 0x49
            "Home" -> 0x4A
            "PageUp" -> 0x4B
            "Delete" -> 0x4C
            "End" -> 0x4D
            "PageDown" -> 0x4E
            "ArrowRight" -> 0x4F
            "ArrowLeft" -> 0x50
            "ArrowDown" -> 0x51
            "ArrowUp" -> 0x52
            "IntlBackslash" -> 0x64
            "ContextMenu" -> 0x65
            else -> null
        }
    }

    /** Carácter → (uso HID, con mayúsculas) en QWERTY US; null si no tiene tecla. */
    fun forChar(c: Char): Pair<Int, Boolean>? = when (c) {
        in 'a'..'z' -> (0x04 + (c - 'a')) to false
        in 'A'..'Z' -> (0x04 + (c - 'A')) to true
        in '1'..'9' -> (0x1E + (c - '1')) to false
        '0' -> 0x27 to false
        ' ' -> 0x2C to false
        '\n' -> 0x28 to false
        '\t' -> 0x2B to false
        '\b' -> 0x2A to false
        '-' -> 0x2D to false
        '_' -> 0x2D to true
        '=' -> 0x2E to false
        '+' -> 0x2E to true
        '[' -> 0x2F to false
        '{' -> 0x2F to true
        ']' -> 0x30 to false
        '}' -> 0x30 to true
        '\\' -> 0x31 to false
        '|' -> 0x31 to true
        ';' -> 0x33 to false
        ':' -> 0x33 to true
        '\'' -> 0x34 to false
        '"' -> 0x34 to true
        '`' -> 0x35 to false
        '~' -> 0x35 to true
        ',' -> 0x36 to false
        '<' -> 0x36 to true
        '.' -> 0x37 to false
        '>' -> 0x37 to true
        '/' -> 0x38 to false
        '?' -> 0x38 to true
        '!' -> 0x1E to true
        '@' -> 0x1F to true
        '#' -> 0x20 to true
        '$' -> 0x21 to true
        '%' -> 0x22 to true
        '^' -> 0x23 to true
        '&' -> 0x24 to true
        '*' -> 0x25 to true
        '(' -> 0x26 to true
        ')' -> 0x27 to true
        else -> null
    }
}
