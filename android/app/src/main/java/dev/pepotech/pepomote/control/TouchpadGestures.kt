package dev.pepotech.pepomote.control

import kotlin.math.abs
import kotlin.math.hypot

/** Qué hace el deslizamiento horizontal con 3 dedos en el touchpad. */
object ThreeFingerSwipeMode {
    /** Cambiar entre ventanas abiertas (`Alt+Tab` / `Alt+Shift+Tab`). */
    const val WINDOWS = "windows"

    /** Cambiar de escritorio virtual (`Win+Ctrl+←/→`). */
    const val DESKTOPS = "desktops"

    fun normalize(raw: String?): String =
        if (raw == DESKTOPS) DESKTOPS else WINDOWS
}

/** Acción de teclado resultante de un gesto multitáctil de 3 o 4 dedos. */
enum class TouchpadAction {
    TASK_VIEW,
    SHOW_DESKTOP,
    NEXT_WINDOW,
    PREV_WINDOW,
    NEXT_DESKTOP,
    PREV_DESKTOP;

    /** Combinación de teclas (`KeyboardEvent.code`) que espera el receptor o Bluetooth HID. */
    fun keys(): Array<String> = when (this) {
        TASK_VIEW -> arrayOf("MetaLeft", "Tab")
        SHOW_DESKTOP -> arrayOf("MetaLeft", "KeyD")
        NEXT_WINDOW -> arrayOf("AltLeft", "Tab")
        PREV_WINDOW -> arrayOf("AltLeft", "ShiftLeft", "Tab")
        NEXT_DESKTOP -> arrayOf("MetaLeft", "ControlLeft", "ArrowRight")
        PREV_DESKTOP -> arrayOf("MetaLeft", "ControlLeft", "ArrowLeft")
    }
}

/** Aviso visual breve sobre el touchpad al dispararse un gesto multitáctil. */
enum class TouchpadFeedback {
    RIGHT_CLICK,
    MIDDLE_CLICK,
    ZOOM_IN,
    ZOOM_OUT,
    TASK_VIEW,
    SHOW_DESKTOP,
    SWITCH_WINDOW,
    SWITCH_DESKTOP
}

/**
 * Clasificador puro de gestos multitáctiles de 2, 3 y 4 dedos del touchpad.
 *
 * Separa de forma limpia el pellizco (zoom) del desplazamiento vertical con
 * 2 dedos (rueda) bloqueando el modo elegido en cuanto se supera un umbral,
 * de modo que pellizcar despacio nunca dispara la rueda ni un clic derecho
 * accidental al levantar los dedos.
 */
class TwoFingerTracker(
    private val pinchLockDp: Float = PINCH_LOCK_DP,
    private val scrollLockDp: Float = SCROLL_LOCK_DP,
    private val zoomStepDp: Float = ZOOM_STEP_DP
) {
    enum class Mode { UNDECIDED, SCROLL, ZOOM }

    /** Resultado incremental de un evento con 2 dedos apoyados. */
    data class Step(
        val wheelUnits: Int = 0,
        val wheelHUnits: Int = 0,
        val zoomUnits: Int = 0,
        val travelDp: Float = 0f,
        val mode: Mode = Mode.UNDECIDED
    )

    var mode: Mode = Mode.UNDECIDED
        private set

    private var lastSpanDp = -1f
    private var decideSpanAcc = 0f
    private var decideScrollXAcc = 0f
    private var decideScrollYAcc = 0f
    private var zoomAccDp = 0f
    private var scrollXAccPx = 0f
    private var scrollYAccPx = 0f

    fun reset() {
        mode = Mode.UNDECIDED
        lastSpanDp = -1f
        decideSpanAcc = 0f
        decideScrollXAcc = 0f
        decideScrollYAcc = 0f
        zoomAccDp = 0f
        scrollXAccPx = 0f
        scrollYAccPx = 0f
    }

    /**
     * Procesa una muestra con 2 dedos apoyados.
     * - [spanDp]: distancia entre ambos dedos en dp.
     * - [dyPx]: desplazamiento vertical medio en px (+ abajo).
     * - [density]: píxeles por dp.
     * - [allowZoom]: si están activos los gestos multitáctiles (si no, solo rueda).
     * - [dxPx]: desplazamiento horizontal medio en px (+ derecha).
     */
    fun update(spanDp: Float, dyPx: Float, density: Float, allowZoom: Boolean, dxPx: Float = 0f): Step {
        val safeDensity = density.coerceAtLeast(0.5f)
        val dxDp = dxPx / safeDensity
        val dyDp = dyPx / safeDensity
        val moveDp = hypot(dxDp, dyDp)
        val dSpan = if (lastSpanDp < 0f) 0f else spanDp - lastSpanDp
        lastSpanDp = spanDp
        val travel = maxOf(moveDp, abs(dSpan))

        if (!allowZoom) {
            mode = Mode.SCROLL
            return Step(
                wheelUnits = emitScrollY(dyPx),
                wheelHUnits = emitScrollX(dxPx),
                travelDp = travel,
                mode = mode
            )
        }

        if (mode == Mode.UNDECIDED) {
            decideSpanAcc += dSpan
            decideScrollXAcc += dxDp
            decideScrollYAcc += dyDp
            val absSpan = abs(decideSpanAcc)
            val absScroll = hypot(decideScrollXAcc, decideScrollYAcc)
            when {
                absSpan >= pinchLockDp && absSpan > absScroll * 1.15f -> {
                    mode = Mode.ZOOM
                    zoomAccDp = decideSpanAcc
                    return Step(zoomUnits = emitZoom(), travelDp = travel, mode = mode)
                }
                absScroll >= scrollLockDp && absScroll >= absSpan -> {
                    mode = Mode.SCROLL
                    // Consumir el desplazamiento acumulado al bloquearse en desplazamiento
                    return Step(
                        wheelUnits = emitScrollY(decideScrollYAcc * safeDensity),
                        wheelHUnits = emitScrollX(decideScrollXAcc * safeDensity),
                        travelDp = travel,
                        mode = mode
                    )
                }
                else -> return Step(travelDp = travel, mode = mode)
            }
        }

        return when (mode) {
            Mode.ZOOM -> {
                zoomAccDp += dSpan
                Step(zoomUnits = emitZoom(), travelDp = travel, mode = mode)
            }
            Mode.SCROLL -> Step(
                wheelUnits = emitScrollY(dyPx),
                wheelHUnits = emitScrollX(dxPx),
                travelDp = travel,
                mode = mode
            )
            Mode.UNDECIDED -> Step(travelDp = travel, mode = mode)
        }
    }

    private fun emitZoom(): Int {
        val steps = (zoomAccDp / zoomStepDp).toInt()
        if (steps == 0) return 0
        zoomAccDp -= steps * zoomStepDp
        return steps * 120
    }

    private fun emitScrollY(dyPx: Float): Int {
        scrollYAccPx += dyPx
        val steps = scrollYAccPx.toInt()
        if (steps == 0) return 0
        scrollYAccPx -= steps
        return -steps * 4
    }

    private fun emitScrollX(dxPx: Float): Int {
        scrollXAccPx += dxPx
        val steps = scrollXAccPx.toInt()
        if (steps == 0) return 0
        scrollXAccPx -= steps
        return steps * 4
    }

    companion object {
        const val PINCH_LOCK_DP = 10f
        const val SCROLL_LOCK_DP = 8f
        const val ZOOM_STEP_DP = 12f
    }
}

/**
 * Acumulador puro para el modo «Táctil directo» (1 dedo desliza la pantalla
 * en lugar de mover el cursor) y para invertir el sentido del scroll.
 */
class DirectTouchScroll {
    data class Step(val wheelUnits: Int = 0, val wheelHUnits: Int = 0)

    private var accX = 0f
    private var accY = 0f

    fun reset() {
        accX = 0f
        accY = 0f
    }

    fun update(dxPx: Float, dyPx: Float, invert: Boolean = false): Step {
        accX += dxPx
        accY += dyPx
        val sx = accX.toInt()
        val sy = accY.toInt()
        accX -= sx
        accY -= sy
        val whY = applyInvert(-sy * GAIN, invert)
        val whX = applyInvert(sx * GAIN, invert)
        return Step(wheelUnits = whY, wheelHUnits = whX)
    }

    companion object {
        /** Ganancia del deslizamiento directo (8 unidades/px para responder a gestos cortos). */
        const val GAIN = 8

        fun applyInvert(units: Int, invert: Boolean): Int = if (invert) -units else units
    }
}

/** Clasifica un deslizamiento de 3 o 4 dedos según dirección y preferencia del usuario. */
object MultiFingerSwipeClassifier {
    fun classify(
        fingers: Int,
        swipeXdp: Float,
        swipeYdp: Float,
        thresholdDp: Float,
        threeFingerMode: String = ThreeFingerSwipeMode.WINDOWS
    ): TouchpadAction? {
        if (fingers < 3 || hypot(swipeXdp, swipeYdp) < thresholdDp) return null
        val horizontal = abs(swipeXdp) > abs(swipeYdp)
        if (!horizontal) {
            return if (swipeYdp > 0f) TouchpadAction.SHOW_DESKTOP else TouchpadAction.TASK_VIEW
        }
        val desktops = fingers >= 4 || ThreeFingerSwipeMode.normalize(threeFingerMode) == ThreeFingerSwipeMode.DESKTOPS
        return if (desktops) {
            if (swipeXdp > 0f) TouchpadAction.NEXT_DESKTOP else TouchpadAction.PREV_DESKTOP
        } else {
            if (swipeXdp > 0f) TouchpadAction.NEXT_WINDOW else TouchpadAction.PREV_WINDOW
        }
    }

    fun feedbackFor(action: TouchpadAction): TouchpadFeedback = when (action) {
        TouchpadAction.TASK_VIEW -> TouchpadFeedback.TASK_VIEW
        TouchpadAction.SHOW_DESKTOP -> TouchpadFeedback.SHOW_DESKTOP
        TouchpadAction.NEXT_WINDOW, TouchpadAction.PREV_WINDOW -> TouchpadFeedback.SWITCH_WINDOW
        TouchpadAction.NEXT_DESKTOP, TouchpadAction.PREV_DESKTOP -> TouchpadFeedback.SWITCH_DESKTOP
    }
}

/**
 * Mapea un punto táctil `(px, py)` dentro de un contenedor `(boxW, boxH)` a
 * coordenadas normalizadas `(0..1, 0..1)` sobre una imagen encajada con
 * `ContentScale.Fit` (sin distorsión). Si [requireInside] es true, devuelve
 * `null` si el toque cae en las bandas negras del encaje.
 */
object RemoteScreenTouchMap {
    fun normalize(
        px: Float,
        py: Float,
        boxW: Float,
        boxH: Float,
        imgW: Int,
        imgH: Int,
        requireInside: Boolean = false
    ): Pair<Float, Float>? {
        if (boxW <= 0f || boxH <= 0f || imgW <= 0 || imgH <= 0) return null
        val scale = minOf(boxW / imgW, boxH / imgH)
        val drawW = imgW * scale
        val drawH = imgH * scale
        val offX = (boxW - drawW) / 2f
        val offY = (boxH - drawH) / 2f
        if (requireInside && (px < offX || px > offX + drawW || py < offY || py > offY + drawH)) {
            return null
        }
        val nx = ((px - offX) / drawW).coerceIn(0f, 1f)
        val ny = ((py - offY) / drawH).coerceIn(0f, 1f)
        return nx to ny
    }
}
