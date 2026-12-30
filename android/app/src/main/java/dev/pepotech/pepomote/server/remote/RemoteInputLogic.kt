package dev.pepotech.pepomote.server.remote

import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.hypot

/** Eventos decodificados del mensaje de control `{"m":"kbm","ev":[...]}`. */
sealed class RemoteKbmEvent {
    data class Move(val dx: Int, val dy: Int) : RemoteKbmEvent()
    data class Button(val index: Int, val down: Boolean) : RemoteKbmEvent()
    data class Wheel(val units: Int) : RemoteKbmEvent()
    data class WheelH(val units: Int) : RemoteKbmEvent()
    data class Touch(val phase: Int, val nx: Float, val ny: Float) : RemoteKbmEvent()
    data class Key(val name: String, val down: Boolean) : RemoteKbmEvent()
    data object Center : RemoteKbmEvent()
    data object ReleaseAll : RemoteKbmEvent()
}

/** Operaciones atómicas para inyectar texto Unicode en un `InputConnection`. */
sealed class RemoteTextOp {
    data class Commit(val text: String) : RemoteTextOp()
    data class Backspace(val count: Int) : RemoteTextOp()
    data object Enter : RemoteTextOp()
    data object Tab : RemoteTextOp()
}

/** Acciones de puntero y gestos táctiles que ejecuta el servicio de accesibilidad. */
sealed class RemoteCursorAction {
    data class MoveCursor(val x: Float, val y: Float) : RemoteCursorAction()
    data class PressState(val x: Float, val y: Float, val pressed: Boolean) : RemoteCursorAction()
    data class Tap(val x: Float, val y: Float) : RemoteCursorAction()
    data class LongPress(val x: Float, val y: Float) : RemoteCursorAction()
    data class DragStart(val x: Float, val y: Float) : RemoteCursorAction()
    data class DragMove(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float) : RemoteCursorAction()
    data class DragEnd(val fromX: Float, val fromY: Float, val toX: Float, val toY: Float) : RemoteCursorAction()
    data class Scroll(val x: Float, val y: Float, val dxPx: Float, val dyPx: Float) : RemoteCursorAction()
    data class PinchZoom(val x: Float, val y: Float, val zoomIn: Boolean) : RemoteCursorAction()
    data class SwipePage(val toRight: Boolean) : RemoteCursorAction()
    data object GlobalBack : RemoteCursorAction()
    data object GlobalHome : RemoteCursorAction()
    data object GlobalRecents : RemoteCursorAction()
    data object GlobalNotifications : RemoteCursorAction()
    data object GlobalQuickSettings : RemoteCursorAction()
    data object GlobalScreenshot : RemoteCursorAction()
}

enum class RemoteMediaKey { PLAY_PAUSE, NEXT, PREVIOUS, MUTE, VOLUME_UP, VOLUME_DOWN }
enum class RemoteGlobalKey { BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT, PAGE_NEXT, PAGE_PREV }
enum class RemoteEditorCmd { SELECT_ALL, COPY, CUT, PASTE }

/** Acciones resultantes de pulsar o soltar teclas desde `kbm`. */
sealed class RemoteKeyAction {
    data class Media(val key: RemoteMediaKey) : RemoteKeyAction()
    data class Global(val action: RemoteGlobalKey) : RemoteKeyAction()
    data class Editor(val cmd: RemoteEditorCmd) : RemoteKeyAction()
    data class KeyEventCode(val keyCode: Int, val metaState: Int, val down: Boolean) : RemoteKeyAction()
}

/** Resultado del despacho remoto en el servidor Android. */
enum class RemoteDispatchResult {
    OK,
    MISSING_ACCESSIBILITY,
    MISSING_KEYBOARD
}

/** Decodifica lotes `ev` del protocolo `kbm` ignorando entradas mal formadas. */
object RemoteKbmParser {
    private const val MAX_EVENTS = 128

    fun parse(array: JSONArray?): List<RemoteKbmEvent> {
        if (array == null || array.length() == 0) return emptyList()
        val count = array.length().coerceAtMost(MAX_EVENTS)
        val out = ArrayList<RemoteKbmEvent>(count)
        for (i in 0 until count) {
            val ev = array.optJSONArray(i) ?: continue
            when (ev.optString(0)) {
                "mv" -> {
                    val dx = ev.optInt(1, 0).coerceIn(-2000, 2000)
                    val dy = ev.optInt(2, 0).coerceIn(-2000, 2000)
                    if (dx != 0 || dy != 0) out += RemoteKbmEvent.Move(dx, dy)
                }
                "btn" -> {
                    val idx = ev.optInt(1, -1)
                    if (idx in 0..2) out += RemoteKbmEvent.Button(idx, ev.optBoolean(2, false))
                }
                "wh" -> {
                    val units = ev.optInt(1, 0).coerceIn(-2400, 2400)
                    if (units != 0) out += RemoteKbmEvent.Wheel(units)
                }
                "whx" -> {
                    val units = ev.optInt(1, 0).coerceIn(-2400, 2400)
                    if (units != 0) out += RemoteKbmEvent.WheelH(units)
                }
                "tch" -> {
                    val phase = ev.optInt(1, -1)
                    if (phase in 0..3) {
                        val nx = ev.optDouble(2, Double.NaN).toFloat()
                        val ny = ev.optDouble(3, Double.NaN).toFloat()
                        if (nx.isFinite() && ny.isFinite()) {
                            out += RemoteKbmEvent.Touch(phase, nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
                        }
                    }
                }
                "key" -> {
                    val name = ev.optString(1, "")
                    if (name.isNotEmpty() && name.length <= 32) {
                        out += RemoteKbmEvent.Key(name, ev.optBoolean(2, false))
                    }
                }
                "ctr" -> out += RemoteKbmEvent.Center
                "rel" -> out += RemoteKbmEvent.ReleaseAll
            }
        }
        return out
    }
}

/**
 * Convierte el texto enviado por el móvil (tanto en bloque como en modo
 * directo de [dev.pepotech.pepomote.control.KbmLiveInput] con `\b` y `\n`) en
 * operaciones limpias para el teclado virtual remoto.
 */
object RemoteTextParser {
    fun parse(text: String): List<RemoteTextOp> {
        if (text.isEmpty()) return emptyList()
        val ops = ArrayList<RemoteTextOp>()
        val buf = StringBuilder()
        var backspaces = 0

        fun flushBuf() {
            if (buf.isNotEmpty()) {
                ops += RemoteTextOp.Commit(buf.toString())
                buf.setLength(0)
            }
        }

        fun flushBackspaces() {
            if (backspaces > 0) {
                ops += RemoteTextOp.Backspace(backspaces)
                backspaces = 0
            }
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            when (c) {
                '\b' -> {
                    flushBuf()
                    backspaces++
                }
                '\r' -> {
                    flushBuf()
                    flushBackspaces()
                    ops += RemoteTextOp.Enter
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                }
                '\n' -> {
                    flushBuf()
                    flushBackspaces()
                    ops += RemoteTextOp.Enter
                }
                '\t' -> {
                    flushBuf()
                    flushBackspaces()
                    ops += RemoteTextOp.Tab
                }
                else -> {
                    flushBackspaces()
                    buf.append(c)
                }
            }
            i++
        }
        flushBuf()
        flushBackspaces()
        return ops
    }
}

/**
 * Estado puro del puntero virtual en la pantalla del receptor Android:
 * posición acotada, clic corto, pulsación larga, arrastre continuo, rueda
 * como desplazamiento táctil y `Ctrl + rueda` como pellizco de zoom.
 */
class RemoteCursorEngine(
    width: Int = 1080,
    height: Int = 1920
) {
    companion object {
        const val DRAG_SLOP_PX = 10f
        const val DRAG_STEP_PX = 2f
        const val LONG_PRESS_MS = 450L
        const val WHEEL_TRIGGER = 36
        const val SCROLL_PX_PER_NOTCH = 300f
        const val MAX_SCROLL_PX = 640f
    }

    var width: Int = width.coerceAtLeast(1)
        private set
    var height: Int = height.coerceAtLeast(1)
        private set
    var x: Float = this.width / 2f
        private set
    var y: Float = this.height / 2f
        private set

    private var leftDown = false
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var downAtMs = 0L
    private var lastDragX = 0f
    private var lastDragY = 0f
    private var wheelAcc = 0
    private var wheelHAcc = 0
    private var zoomAcc = 0
    private var ctrlHeld = false

    fun resize(newWidth: Int, newHeight: Int): RemoteCursorAction.MoveCursor {
        width = newWidth.coerceAtLeast(1)
        height = newHeight.coerceAtLeast(1)
        x = x.coerceIn(0f, (width - 1).toFloat())
        y = y.coerceIn(0f, (height - 1).toFloat())
        return RemoteCursorAction.MoveCursor(x, y)
    }

    fun setCtrlHeld(held: Boolean) {
        ctrlHeld = held
        if (!held) zoomAcc = 0
    }

    fun handle(event: RemoteKbmEvent, nowMs: Long = 0L): List<RemoteCursorAction> {
        val actions = ArrayList<RemoteCursorAction>(2)
        when (event) {
            is RemoteKbmEvent.Move -> {
                val nx = (x + event.dx).coerceIn(0f, (width - 1).toFloat())
                val ny = (y + event.dy).coerceIn(0f, (height - 1).toFloat())
                if (nx != x || ny != y) {
                    x = nx
                    y = ny
                    actions += RemoteCursorAction.MoveCursor(x, y)
                    if (leftDown) {
                        if (!dragging && hypot(x - downX, y - downY) >= DRAG_SLOP_PX) {
                            dragging = true
                            lastDragX = x
                            lastDragY = y
                            actions += RemoteCursorAction.DragStart(downX, downY)
                            actions += RemoteCursorAction.DragMove(downX, downY, x, y)
                        } else if (dragging && hypot(x - lastDragX, y - lastDragY) >= DRAG_STEP_PX) {
                            actions += RemoteCursorAction.DragMove(lastDragX, lastDragY, x, y)
                            lastDragX = x
                            lastDragY = y
                        }
                    }
                }
            }
            is RemoteKbmEvent.Button -> when (event.index) {
                0 -> if (event.down) {
                    if (!leftDown) {
                        leftDown = true
                        dragging = false
                        downX = x
                        downY = y
                        downAtMs = nowMs
                        lastDragX = x
                        lastDragY = y
                        // Feedback visual inmediato en el cursor al iniciar la pulsación
                        actions += RemoteCursorAction.PressState(x, y, pressed = true)
                    }
                } else if (leftDown) {
                    val wasDragging = dragging
                    val heldMs = (nowMs - downAtMs).coerceAtLeast(0L)
                    leftDown = false
                    dragging = false
                    actions += RemoteCursorAction.PressState(x, y, pressed = false)
                    actions += when {
                        wasDragging -> RemoteCursorAction.DragEnd(lastDragX, lastDragY, x, y)
                        heldMs >= LONG_PRESS_MS -> RemoteCursorAction.LongPress(x, y)
                        else -> RemoteCursorAction.Tap(x, y)
                    }
                }
                1 -> if (!event.down) {
                    // Clic derecho = Atrás en Android (como KDE Connect)
                    actions += RemoteCursorAction.GlobalBack
                }
                2 -> if (!event.down) {
                    // Clic central = Inicio en Android
                    actions += RemoteCursorAction.GlobalHome
                }
            }
            is RemoteKbmEvent.Wheel -> {
                if (ctrlHeld) {
                    zoomAcc += event.units
                    if (abs(zoomAcc) >= WHEEL_TRIGGER) {
                        val zoomIn = zoomAcc > 0
                        zoomAcc = 0
                        actions += RemoteCursorAction.PinchZoom(x, y, zoomIn)
                    }
                } else {
                    wheelAcc += event.units
                    if (abs(wheelAcc) >= WHEEL_TRIGGER) {
                        // Sentido táctil natural: 2 dedos arriba (+units) deslizan el dedo hacia arriba (-dy);
                        // 2 dedos abajo (-units) deslizan hacia abajo (+dy) y desde el borde superior bajan notificaciones.
                        val dy = (-((wheelAcc / 120f) * SCROLL_PX_PER_NOTCH)).coerceIn(-MAX_SCROLL_PX, MAX_SCROLL_PX)
                        wheelAcc = 0
                        if (dy > 0f && y <= height * 0.14f) {
                            actions += RemoteCursorAction.GlobalNotifications
                        } else if (abs(dy) >= 24f) {
                            actions += RemoteCursorAction.Scroll(x, y, 0f, dy)
                        }
                    }
                }
            }
            is RemoteKbmEvent.WheelH -> {
                wheelHAcc += event.units
                if (abs(wheelHAcc) >= WHEEL_TRIGGER) {
                    // Sentido táctil natural: 2 dedos izquierda (-units) deslizan hacia la izquierda (panel derecho)
                val dx = ((wheelHAcc / 120f) * (SCROLL_PX_PER_NOTCH * 1.45f)).coerceIn(-MAX_SCROLL_PX, MAX_SCROLL_PX)
                wheelHAcc = 0
                if (abs(dx) >= 24f) actions += RemoteCursorAction.Scroll(x, y, dx, 0f)
            }
            }
            is RemoteKbmEvent.Touch -> {
                val tx = (event.nx * (width - 1)).coerceIn(0f, (width - 1).toFloat())
                val ty = (event.ny * (height - 1)).coerceIn(0f, (height - 1).toFloat())
                x = tx
                y = ty
                when (event.phase) {
                    0 -> {
                        leftDown = true
                        dragging = false
                        downX = tx
                        downY = ty
                        downAtMs = nowMs
                        lastDragX = tx
                        lastDragY = ty
                    }
                    1 -> if (leftDown) {
                        if (!dragging && hypot(tx - downX, ty - downY) >= DRAG_SLOP_PX) {
                            dragging = true
                            lastDragX = tx
                            lastDragY = ty
                            actions += RemoteCursorAction.DragStart(downX, downY)
                            actions += RemoteCursorAction.DragMove(downX, downY, tx, ty)
                        } else if (dragging && hypot(tx - lastDragX, ty - lastDragY) >= DRAG_STEP_PX) {
                            actions += RemoteCursorAction.DragMove(lastDragX, lastDragY, tx, ty)
                            lastDragX = tx
                            lastDragY = ty
                        }
                    }
                    2 -> if (leftDown) {
                        val wasDragging = dragging
                        val heldMs = (nowMs - downAtMs).coerceAtLeast(0L)
                        leftDown = false
                        dragging = false
                        actions += when {
                            wasDragging -> RemoteCursorAction.DragEnd(lastDragX, lastDragY, tx, ty)
                            heldMs >= LONG_PRESS_MS -> RemoteCursorAction.LongPress(tx, ty)
                            else -> RemoteCursorAction.Tap(tx, ty)
                        }
                    }
                    3 -> {
                        if (leftDown && dragging) {
                            actions += RemoteCursorAction.DragEnd(lastDragX, lastDragY, tx, ty)
                        }
                        leftDown = false
                        dragging = false
                    }
                }
            }
            RemoteKbmEvent.Center -> {
                x = width / 2f
                y = height / 2f
                actions += RemoteCursorAction.MoveCursor(x, y)
            }
            RemoteKbmEvent.ReleaseAll -> {
                if (leftDown) {
                    actions += RemoteCursorAction.PressState(x, y, pressed = false)
                    if (dragging) {
                        actions += RemoteCursorAction.DragEnd(lastDragX, lastDragY, x, y)
                    }
                }
                leftDown = false
                dragging = false
                wheelAcc = 0
                wheelHAcc = 0
                zoomAcc = 0
                ctrlHeld = false
            }
            is RemoteKbmEvent.Key -> Unit
        }
        return actions
    }
}

/**
 * Compacta movimientos consecutivos del cursor dentro de un mismo lote para
 * evitar trabajo redundante en el hilo principal sin alterar el orden de
 * clics, arrastres ni desplazamientos.
 */
object RemoteActionCoalescer {
    fun coalesce(actions: List<RemoteCursorAction>): List<RemoteCursorAction> {
        if (actions.size <= 1) return actions
        val out = ArrayList<RemoteCursorAction>(actions.size)
        for (action in actions) {
            if (action is RemoteCursorAction.MoveCursor && out.isNotEmpty() && out.last() is RemoteCursorAction.MoveCursor) {
                out[out.lastIndex] = action
            } else {
                out += action
            }
        }
        return out
    }
}

/**
 * Traduce códigos `KeyboardEvent.code` + modificadores a acciones de Android
 * (multimedia, navegación global, atajos de edición y códigos `KeyEvent`).
 */
class RemoteKeyTracker {
    // Constantes exactas de android.view.KeyEvent para funcionar en tests JVM puros
    companion object {
        const val META_SHIFT_ON = 0x1
        const val META_ALT_ON = 0x2
        const val META_CTRL_ON = 0x1000
        const val META_META_ON = 0x10000

        const val KEYCODE_HOME = 3
        const val KEYCODE_BACK = 4
        const val KEYCODE_0 = 7
        const val KEYCODE_A = 29
        const val KEYCODE_COMMA = 55
        const val KEYCODE_PERIOD = 56
        const val KEYCODE_TAB = 61
        const val KEYCODE_SPACE = 62
        const val KEYCODE_ENTER = 66
        const val KEYCODE_DEL = 67
        const val KEYCODE_GRAVE = 68
        const val KEYCODE_MINUS = 69
        const val KEYCODE_EQUALS = 70
        const val KEYCODE_LEFT_BRACKET = 71
        const val KEYCODE_RIGHT_BRACKET = 72
        const val KEYCODE_BACKSLASH = 73
        const val KEYCODE_SEMICOLON = 74
        const val KEYCODE_APOSTROPHE = 75
        const val KEYCODE_SLASH = 76
        const val KEYCODE_PAGE_UP = 92
        const val KEYCODE_PAGE_DOWN = 93
        const val KEYCODE_ESCAPE = 111
        const val KEYCODE_FORWARD_DEL = 112
        const val KEYCODE_CAPS_LOCK = 115
        const val KEYCODE_INSERT = 124
        const val KEYCODE_MOVE_HOME = 122
        const val KEYCODE_MOVE_END = 123
        const val KEYCODE_F1 = 131
        const val KEYCODE_NUM_LOCK = 143
        const val KEYCODE_NUMPAD_0 = 144
        const val KEYCODE_NUMPAD_DIVIDE = 154
        const val KEYCODE_NUMPAD_MULTIPLY = 155
        const val KEYCODE_NUMPAD_SUBTRACT = 156
        const val KEYCODE_NUMPAD_ADD = 157
        const val KEYCODE_NUMPAD_DOT = 158
        const val KEYCODE_NUMPAD_ENTER = 160
        const val KEYCODE_DPAD_UP = 19
        const val KEYCODE_DPAD_DOWN = 20
        const val KEYCODE_DPAD_LEFT = 21
        const val KEYCODE_DPAD_RIGHT = 22
    }

    private var ctrl = false
    private var shift = false
    private var alt = false
    private var meta = false

    val isCtrlHeld: Boolean get() = ctrl

    fun releaseAll() {
        ctrl = false
        shift = false
        alt = false
        meta = false
    }

    fun onKey(name: String, down: Boolean): RemoteKeyAction? {
        when (name) {
            "ControlLeft", "ControlRight" -> { ctrl = down; return null }
            "ShiftLeft", "ShiftRight" -> { shift = down; return null }
            "AltLeft", "AltRight" -> { alt = down; return null }
            "MetaLeft", "MetaRight" -> { meta = down; return null }
        }

        // Multimedia y volumen: se disparan al pulsar
        val media = when (name) {
            "MediaPlayPause" -> RemoteMediaKey.PLAY_PAUSE
            "MediaTrackNext" -> RemoteMediaKey.NEXT
            "MediaTrackPrevious" -> RemoteMediaKey.PREVIOUS
            "AudioVolumeMute" -> RemoteMediaKey.MUTE
            "AudioVolumeUp" -> RemoteMediaKey.VOLUME_UP
            "AudioVolumeDown" -> RemoteMediaKey.VOLUME_DOWN
            else -> null
        }
        if (media != null) return if (down) RemoteKeyAction.Media(media) else null

        // Atajos de sistema (también activados por los gestos multitáctiles del touchpad)
        if (down) {
            if (meta && ctrl && name == "ArrowRight") return RemoteKeyAction.Global(RemoteGlobalKey.PAGE_NEXT)
            if (meta && ctrl && name == "ArrowLeft") return RemoteKeyAction.Global(RemoteGlobalKey.PAGE_PREV)
            if (meta && name == "KeyD") return RemoteKeyAction.Global(RemoteGlobalKey.NOTIFICATIONS)
            if (meta && name == "KeyN") return RemoteKeyAction.Global(RemoteGlobalKey.QUICK_SETTINGS)
            if ((meta || alt) && name == "Tab") return RemoteKeyAction.Global(RemoteGlobalKey.RECENTS)
            if (name == "PrintScreen") return RemoteKeyAction.Global(RemoteGlobalKey.SCREENSHOT)
            if (ctrl && !alt && !meta) {
                when (name) {
                    "KeyA" -> return RemoteKeyAction.Editor(RemoteEditorCmd.SELECT_ALL)
                    "KeyC" -> return RemoteKeyAction.Editor(RemoteEditorCmd.COPY)
                    "KeyX" -> return RemoteKeyAction.Editor(RemoteEditorCmd.CUT)
                    "KeyV" -> return RemoteKeyAction.Editor(RemoteEditorCmd.PASTE)
                }
            }
        } else {
            // Al soltar teclas ya consumidas como atajo global o de edición no mandamos KeyUp huérfano
            if ((meta && ctrl && (name == "ArrowRight" || name == "ArrowLeft")) ||
                (meta && (name == "KeyD" || name == "KeyN")) ||
                ((meta || alt) && name == "Tab") ||
                name == "PrintScreen"
            ) return null
            if (ctrl && !alt && !meta && name in setOf("KeyA", "KeyC", "KeyX", "KeyV")) return null
        }

        val code = androidKeyCode(name) ?: return null
        val metaState = (if (shift) META_SHIFT_ON else 0) or
            (if (alt) META_ALT_ON else 0) or
            (if (ctrl) META_CTRL_ON else 0) or
            (if (meta) META_META_ON else 0)
        return RemoteKeyAction.KeyEventCode(code, metaState, down)
    }

    fun androidKeyCode(name: String): Int? {
        if (name.length == 4 && name.startsWith("Key") && name[3] in 'A'..'Z') {
            return KEYCODE_A + (name[3] - 'A')
        }
        if (name.length == 6 && name.startsWith("Digit") && name[5] in '0'..'9') {
            return KEYCODE_0 + (name[5] - '0')
        }
        if (name.startsWith("F")) {
            name.drop(1).toIntOrNull()?.let { n -> if (n in 1..12) return KEYCODE_F1 + n - 1 }
        }
        if (name.length == 7 && name.startsWith("Numpad") && name[6] in '0'..'9') {
            return KEYCODE_NUMPAD_0 + (name[6] - '0')
        }
        return when (name) {
            "Enter" -> KEYCODE_ENTER
            "NumpadEnter" -> KEYCODE_NUMPAD_ENTER
            "Escape" -> KEYCODE_ESCAPE
            "Backspace" -> KEYCODE_DEL
            "Delete" -> KEYCODE_FORWARD_DEL
            "Tab" -> KEYCODE_TAB
            "Space" -> KEYCODE_SPACE
            "ArrowUp" -> KEYCODE_DPAD_UP
            "ArrowDown" -> KEYCODE_DPAD_DOWN
            "ArrowLeft" -> KEYCODE_DPAD_LEFT
            "ArrowRight" -> KEYCODE_DPAD_RIGHT
            "Home" -> KEYCODE_MOVE_HOME
            "End" -> KEYCODE_MOVE_END
            "PageUp" -> KEYCODE_PAGE_UP
            "PageDown" -> KEYCODE_PAGE_DOWN
            "Insert" -> KEYCODE_INSERT
            "CapsLock" -> KEYCODE_CAPS_LOCK
            "NumLock" -> KEYCODE_NUM_LOCK
            "Minus" -> KEYCODE_MINUS
            "Equal" -> KEYCODE_EQUALS
            "BracketLeft" -> KEYCODE_LEFT_BRACKET
            "BracketRight" -> KEYCODE_RIGHT_BRACKET
            "Backslash", "IntlBackslash" -> KEYCODE_BACKSLASH
            "Semicolon" -> KEYCODE_SEMICOLON
            "Quote" -> KEYCODE_APOSTROPHE
            "Backquote" -> KEYCODE_GRAVE
            "Comma" -> KEYCODE_COMMA
            "Period" -> KEYCODE_PERIOD
            "Slash" -> KEYCODE_SLASH
            "NumpadDivide" -> KEYCODE_NUMPAD_DIVIDE
            "NumpadMultiply" -> KEYCODE_NUMPAD_MULTIPLY
            "NumpadSubtract" -> KEYCODE_NUMPAD_SUBTRACT
            "NumpadAdd" -> KEYCODE_NUMPAD_ADD
            "NumpadDecimal" -> KEYCODE_NUMPAD_DOT
            else -> null
        }
    }
}
