package dev.pepotech.pepomote.server.remote

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/** Estado actual de los dos permisos locales para controlar este Android por Wi-Fi. */
data class RemoteInputStatus(
    val accessibilityActive: Boolean = false,
    val imeEnabled: Boolean = false,
    val imeSelected: Boolean = false,
    val imeBound: Boolean = false
) {
    val keyboardReady: Boolean get() = imeSelected || imeBound
    val anyReady: Boolean get() = accessibilityActive || keyboardReady
}

/**
 * Puente seguro entre hilos que recibe eventos `kbm` y `text` desde
 * [dev.pepotech.pepomote.server.core.ReceiverCore] y los entrega al servicio
 * de accesibilidad (ratón/gestos), al teclado virtual (IME) y al gestor de
 * audio del sistema.
 */
object RemoteInputHub {
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val cursor = RemoteCursorEngine()
    private val keyTracker = RemoteKeyTracker()

    @Volatile
    private var mouseService: RemoteMouseAccessibilityService? = null

    @Volatile
    private var imeService: RemoteKeyboardImeService? = null

    private val _status = MutableStateFlow(RemoteInputStatus())
    val status: StateFlow<RemoteInputStatus> = _status.asStateFlow()

    internal fun attachMouse(service: RemoteMouseAccessibilityService, width: Int, height: Int) {
        synchronized(lock) {
            mouseService = service
            cursor.resize(width, height)
        }
        _status.value = _status.value.copy(accessibilityActive = true)
    }

    internal fun detachMouse(service: RemoteMouseAccessibilityService) {
        synchronized(lock) {
            if (mouseService === service) mouseService = null
            cursor.handle(RemoteKbmEvent.ReleaseAll)
        }
        _status.value = _status.value.copy(accessibilityActive = false)
    }

    internal fun updateScreenSize(width: Int, height: Int) {
        val action = synchronized(lock) { cursor.resize(width, height) }
        mouseService?.let { svc -> main.post { svc.applyAction(action) } }
    }

    internal fun attachIme(service: RemoteKeyboardImeService) {
        imeService = service
        _status.value = _status.value.copy(imeBound = true, imeEnabled = true, imeSelected = true)
    }

    internal fun detachIme(service: RemoteKeyboardImeService) {
        if (imeService === service) imeService = null
        _status.value = _status.value.copy(imeBound = false)
    }

    /** Relee el estado real de Accesibilidad e IME desde los ajustes del sistema. */
    fun refreshStatus(context: Context): RemoteInputStatus {
        val app = context.applicationContext
        val a11yActive = mouseService != null || isAccessibilityEnabled(app)
        val imeId = ComponentName(app, RemoteKeyboardImeService::class.java).flattenToShortString()
        val fullImeId = ComponentName(app, RemoteKeyboardImeService::class.java).flattenToString()

        val imeEnabled = runCatching {
            val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.any { it.id == imeId || it.id == fullImeId } == true
        }.getOrDefault(false)

        val imeSelected = runCatching {
            val current = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            current == imeId || current == fullImeId
        }.getOrDefault(false)

        val next = RemoteInputStatus(
            accessibilityActive = a11yActive,
            imeEnabled = imeEnabled || imeService != null,
            imeSelected = imeSelected || imeService != null,
            imeBound = imeService != null
        )
        _status.value = next
        return next
    }

    private fun isAccessibilityEnabled(context: Context): Boolean = runCatching {
        val enabled = Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        if (!enabled) return false
        val setting = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val shortName = ComponentName(context, RemoteMouseAccessibilityService::class.java).flattenToShortString()
        val fullName = ComponentName(context, RemoteMouseAccessibilityService::class.java).flattenToString()
        setting.split(':').any { it.equals(shortName, ignoreCase = true) || it.equals(fullName, ignoreCase = true) }
    }.getOrDefault(false)

    /** Ejecuta un lote `kbm` llegado por Wi-Fi. */
    fun dispatchKbm(context: Context, eventsArray: JSONArray?): RemoteDispatchResult {
        val events = RemoteKbmParser.parse(eventsArray)
        if (events.isEmpty()) return RemoteDispatchResult.OK

        var missingAccessibility = false
        var missingKeyboard = false
        val nowMs = SystemClock.uptimeMillis()
        val cursorBatch = ArrayList<RemoteCursorAction>(events.size)

        fun flushCursorBatch(svc: RemoteMouseAccessibilityService?) {
            if (cursorBatch.isEmpty()) return
            val target = svc ?: mouseService
            if (target == null) {
                cursorBatch.clear()
                return
            }
            val coalesced = RemoteActionCoalescer.coalesce(ArrayList(cursorBatch))
            cursorBatch.clear()
            main.post { coalesced.forEach(target::applyAction) }
        }

        for (event in events) {
            when (event) {
                is RemoteKbmEvent.Move,
                is RemoteKbmEvent.Button,
                is RemoteKbmEvent.Wheel,
                is RemoteKbmEvent.WheelH,
                is RemoteKbmEvent.Touch,
                RemoteKbmEvent.Center -> {
                    val svc = mouseService
                    if (svc == null) {
                        missingAccessibility = true
                    } else {
                        val actions = synchronized(lock) { cursor.handle(event, nowMs) }
                        if (actions.isNotEmpty()) cursorBatch.addAll(actions)
                    }
                }
                is RemoteKbmEvent.Key -> {
                    flushCursorBatch(mouseService)
                    val action = synchronized(lock) {
                        val act = keyTracker.onKey(event.name, event.down)
                        cursor.setCtrlHeld(keyTracker.isCtrlHeld)
                        act
                    } ?: continue
                    when (action) {
                        is RemoteKeyAction.Media -> handleMedia(context.applicationContext, action.key)
                        is RemoteKeyAction.Global -> {
                            val svc = mouseService
                            if (svc == null) missingAccessibility = true
                            else main.post { svc.performGlobal(action.action) }
                        }
                        is RemoteKeyAction.Editor -> {
                            val ime = imeService
                            if (ime == null) missingKeyboard = true
                            else main.post { ime.performEditorCommand(action.cmd) }
                        }
                        is RemoteKeyAction.KeyEventCode -> {
                            val ime = imeService
                            if (ime != null) {
                                main.post { ime.sendRemoteKey(action.keyCode, action.metaState, action.down) }
                            } else if (action.keyCode == RemoteKeyTracker.KEYCODE_ESCAPE && action.down) {
                                // Sin teclado activo, Esc actúa como Atrás si está el servicio de accesibilidad
                                val svc = mouseService
                                if (svc != null) main.post { svc.performGlobal(RemoteGlobalKey.BACK) }
                                else missingKeyboard = true
                            } else if (action.down) {
                                missingKeyboard = true
                            }
                        }
                    }
                }
                RemoteKbmEvent.ReleaseAll -> {
                    val actions = synchronized(lock) {
                        keyTracker.releaseAll()
                        cursor.setCtrlHeld(false)
                        cursor.handle(RemoteKbmEvent.ReleaseAll, nowMs)
                    }
                    if (actions.isNotEmpty()) cursorBatch.addAll(actions)
                }
            }
        }
        flushCursorBatch(mouseService)
        return when {
            missingAccessibility -> RemoteDispatchResult.MISSING_ACCESSIBILITY
            missingKeyboard -> RemoteDispatchResult.MISSING_KEYBOARD
            else -> RemoteDispatchResult.OK
        }
    }

    /** Escribe texto Unicode (o borrado/Intro del modo directo) mediante el IME remoto. */
    fun dispatchText(text: String): RemoteDispatchResult {
        val ops = RemoteTextParser.parse(text)
        if (ops.isEmpty()) return RemoteDispatchResult.OK
        val ime = imeService ?: return RemoteDispatchResult.MISSING_KEYBOARD
        main.post { ime.applyTextOps(ops) }
        return RemoteDispatchResult.OK
    }

    /** Escribe texto en el portapapeles local del servidor Android. */
    fun clipboardSet(context: Context, text: String): dev.pepotech.pepomote.server.core.ClipboardOpResult {
        if (!dev.pepotech.pepomote.control.ClipboardTransfer.valid(text)) {
            return dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("invalid_text")
        }
        val app = context.applicationContext
        return runOnMainSync {
            runCatching {
                val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    ?: return@runCatching dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
                cm.setPrimaryClip(android.content.ClipData.newPlainText("RevolutionMote+", text))
                dev.pepotech.pepomote.server.core.ClipboardOpResult.Ok()
            }.getOrElse {
                dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
            }
        } ?: dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
    }

    /** Lee texto del portapapeles local del servidor Android (Android 10+ requiere ventana en foco). */
    fun clipboardGet(context: Context): dev.pepotech.pepomote.server.core.ClipboardOpResult {
        val app = context.applicationContext
        return runOnMainSync {
            runCatching {
                val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    ?: return@runCatching dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
                val clip = cm.primaryClip
                if (clip == null || clip.itemCount == 0) {
                    return@runCatching dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("empty")
                }
                val value = clip.getItemAt(0).coerceToText(app)?.toString().orEmpty()
                when {
                    value.isEmpty() -> dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("empty")
                    !dev.pepotech.pepomote.control.ClipboardTransfer.valid(value) ->
                        dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("invalid_text")
                    else -> dev.pepotech.pepomote.server.core.ClipboardOpResult.Ok(value)
                }
            }.getOrElse {
                dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
            }
        } ?: dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
    }

    /** Abre un enlace http(s) en el navegador predeterminado del servidor Android. */
    fun openUrl(context: Context, url: String): dev.pepotech.pepomote.server.core.ClipboardOpResult {
        val normalized = dev.pepotech.pepomote.control.ClipboardTransfer.extractHttpUrl(url)
            ?: return dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("invalid_url")
        val launcher: Context = mouseService ?: context.applicationContext
        return runOnMainSync {
            runCatching {
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(normalized))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                launcher.startActivity(intent)
                dev.pepotech.pepomote.server.core.ClipboardOpResult.Ok()
            }.getOrElse {
                dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
            }
        } ?: dev.pepotech.pepomote.server.core.ClipboardOpResult.Error("unavailable")
    }

    private fun <T> runOnMainSync(block: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val latch = java.util.concurrent.CountDownLatch(1)
        var out: T? = null
        main.post {
            try { out = block() } finally { latch.countDown() }
        }
        return if (latch.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS)) out else null
    }

    /** Suelta cualquier gesto o modificador pendiente al parar el servidor. */
    fun reset() {
        val actions = synchronized(lock) {
            keyTracker.releaseAll()
            cursor.handle(RemoteKbmEvent.ReleaseAll, SystemClock.uptimeMillis())
        }
        mouseService?.let { svc ->
            main.post {
                actions.forEach(svc::applyAction)
                svc.hideCursorNow()
            }
        }
    }

    private fun handleMedia(context: Context, key: RemoteMediaKey) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            when (key) {
                RemoteMediaKey.VOLUME_UP ->
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                RemoteMediaKey.VOLUME_DOWN ->
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                RemoteMediaKey.MUTE ->
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                RemoteMediaKey.PLAY_PAUSE -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                RemoteMediaKey.NEXT -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_NEXT)
                RemoteMediaKey.PREVIOUS -> dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            }
        }
    }

    private fun dispatchMediaKey(audio: AudioManager, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }
}
