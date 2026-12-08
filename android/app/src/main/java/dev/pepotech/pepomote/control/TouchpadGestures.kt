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
        val zoomUnits: Int = 0,
        val travelDp: Float = 0f,
        val mode: Mode = Mode.UNDECIDED
    )

    var mode: Mode = Mode.UNDECIDED
        private set

    private var lastSpanDp = -1f
    private var decideSpanAcc = 0f
    private var decideScrollAcc = 0f
    private var zoomAccDp = 0f
    private var scrollAccPx = 0f

    fun reset() {
        mode = Mode.UNDECIDED
        lastSpanDp = -1f
        decideSpanAcc = 0f
        decideScrollAcc = 0f
        zoomAccDp = 0f
        scrollAccPx = 0f
    }

    /**
     * Procesa una muestra con 2 dedos apoyados.
     * - [spanDp]: distancia entre ambos dedos en dp.
     * - [dyPx]: desplazamiento vertical medio en px (+ abajo).
     * - [density]: píxeles por dp.
     * - [allowZoom]: si están activos los gestos multitáctiles (si no, solo rueda).
     */
    fun update(spanDp: Float, dyPx: Float, density: Float, allowZoom: Boolean): Step {
        val safeDensity = density.coerceAtLeast(0.5f)
        val dyDp = dyPx / safeDensity
        val dSpan = if (lastSpanDp < 0f) 0f else spanDp - lastSpanDp
        lastSpanDp = spanDp
        val travel = maxOf(abs(dyDp), abs(dSpan))

        if (!allowZoom) {
            mode = Mode.SCROLL
            return Step(wheelUnits = emitScroll(dyPx), travelDp = travel, mode = mode)
        }

        if (mode == Mode.UNDECIDED) {
            decideSpanAcc += dSpan
            decideScrollAcc += dyDp
            val absSpan = abs(decideSpanAcc)
            val absScroll = abs(decideScrollAcc)
            when {
                absSpan >= pinchLockDp && absSpan > absScroll * 1.15f -> {
                    mode = Mode.ZOOM
                    zoomAccDp = decideSpanAcc
                    return Step(zoomUnits = emitZoom(), travelDp = travel, mode = mode)
                }
                absScroll >= scrollLockDp && absScroll >= absSpan -> {
                    mode = Mode.SCROLL
                    // Consumir el desplazamiento acumulado al bloquearse en rueda
                    return Step(wheelUnits = emitScroll(decideScrollAcc * safeDensity), travelDp = travel, mode = mode)
                }
                else -> return Step(travelDp = travel, mode = mode)
            }
        }

        return when (mode) {
            Mode.ZOOM -> {
                zoomAccDp += dSpan
                Step(zoomUnits = emitZoom(), travelDp = travel, mode = mode)
            }
            Mode.SCROLL -> Step(wheelUnits = emitScroll(dyPx), travelDp = travel, mode = mode)
            Mode.UNDECIDED -> Step(travelDp = travel, mode = mode)
        }
    }

    private fun emitZoom(): Int {
        val steps = (zoomAccDp / zoomStepDp).toInt()
        if (steps == 0) return 0
        zoomAccDp -= steps * zoomStepDp
        return steps * 120
    }

    private fun emitScroll(dyPx: Float): Int {
        scrollAccPx += dyPx
        val steps = scrollAccPx.toInt()
        if (steps == 0) return 0
        scrollAccPx -= steps
        return -steps * 4
    }

    companion object {
        const val PINCH_LOCK_DP = 10f
        const val SCROLL_LOCK_DP = 8f
        const val ZOOM_STEP_DP = 12f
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
