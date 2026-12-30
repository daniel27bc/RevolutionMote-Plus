package dev.pepotech.pepomote.server.remote

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout

/**
 * Servicio de accesibilidad para controlar otro Android por Wi-Fi sin
 * Bluetooth ni root (al estilo KDE Connect):
 * - Dibuja un cursor flotante ligero (`TYPE_ACCESSIBILITY_OVERLAY`) dentro de
 *   un contenedor transparente a pantalla completa y lo mueve por GPU
 *   (`translationX`/`translationY` en `Choreographer`), sin llamadas IPC a
 *   `WindowManager.updateViewLayout` por paquete.
 * - Convierte clics, pulsación larga, arrastre, rueda y pellizco en gestos
 *   táctiles nativos mediante [dispatchGesture].
 * - Ejecuta acciones globales (Atrás, Inicio, Recientes, Captura).
 *
 * No solicita permiso para leer el contenido de las ventanas ni contraseñas.
 */
class RemoteMouseAccessibilityService : AccessibilityService() {
    companion object {
        private const val HIDE_AFTER_MS = 5000L
        private const val TAP_DURATION_MS = 35L
        private const val LONG_PRESS_DURATION_MS = 560L
        private const val DRAG_SEGMENT_MS = 28L
        private const val SCROLL_DURATION_MS = 85L
        private const val PINCH_DURATION_MS = 180L
        private const val MAX_QUEUED_SCROLL_PX = 680f
    }

    private val main = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var cursorContainer: FrameLayout? = null
    private var cursorView: CursorOverlayView? = null
    private var cursorTipOffsetPx = 0f
    private var cursorVisible = false
    private var pendingCursorX = 0f
    private var pendingCursorY = 0f
    private var frameScheduled = false
    private var scrollInFlight = false
    private var pendingScrollX = 0f
    private var pendingScrollY = 0f
    private var pendingScrollDx = 0f
    private var pendingScrollDy = 0f
    private var dragStroke: GestureDescription.StrokeDescription? = null
    private var screenW = 1080
    private var screenH = 1920

    private val hideRunnable = Runnable { hideCursorNow() }
    private val frameCallback = Choreographer.FrameCallback {
        frameScheduled = false
        val view = cursorView ?: return@FrameCallback
        view.translationX = pendingCursorX - cursorTipOffsetPx
        view.translationY = pendingCursorY - cursorTipOffsetPx
        if (!cursorVisible) {
            view.visibility = View.VISIBLE
            cursorVisible = true
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        readScreenSize()
        RemoteInputHub.attachMouse(this, screenW, screenH)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        readScreenSize()
        RemoteInputHub.updateScreenSize(screenW, screenH)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        main.removeCallbacks(hideRunnable)
        if (frameScheduled) {
            runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
            frameScheduled = false
        }
        scrollInFlight = false
        pendingScrollDx = 0f
        pendingScrollDy = 0f
        removeCursorOverlay()
        RemoteInputHub.detachMouse(this)
        super.onDestroy()
    }

    internal fun hideCursorNow() {
        main.removeCallbacks(hideRunnable)
        cursorView?.setPressedVisual(false)
        cursorView?.visibility = View.INVISIBLE
        cursorVisible = false
    }

    internal fun applyAction(action: RemoteCursorAction) {
        when (action) {
            is RemoteCursorAction.MoveCursor -> showCursorAt(action.x, action.y)
            is RemoteCursorAction.PressState -> {
                showCursorAt(action.x, action.y)
                cursorView?.setPressedVisual(action.pressed)
            }
            is RemoteCursorAction.Tap -> {
                showCursorAt(action.x, action.y)
                cursorView?.setPressedVisual(false)
                cursorView?.triggerTapRipple()
                dispatchTap(action.x, action.y, TAP_DURATION_MS)
            }
            is RemoteCursorAction.LongPress -> {
                showCursorAt(action.x, action.y)
                cursorView?.setPressedVisual(false)
                cursorView?.triggerLongPressRipple()
                dispatchTap(action.x, action.y, LONG_PRESS_DURATION_MS)
            }
            is RemoteCursorAction.DragStart -> {
                showCursorAt(action.x, action.y)
                cursorView?.setPressedVisual(true)
                val path = Path().apply { moveTo(action.x, action.y) }
                val stroke = GestureDescription.StrokeDescription(path, 0L, DRAG_SEGMENT_MS, true)
                dragStroke = stroke
                dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
            }
            is RemoteCursorAction.DragMove -> {
                showCursorAt(action.toX, action.toY)
                cursorView?.setPressedVisual(true)
                val prev = dragStroke
                val path = Path().apply {
                    moveTo(action.fromX, action.fromY)
                    lineTo(action.toX, action.toY)
                }
                val stroke = if (prev != null) {
                    runCatching { prev.continueStroke(path, 0L, DRAG_SEGMENT_MS, true) }.getOrNull()
                } else null
                val actual = stroke ?: GestureDescription.StrokeDescription(path, 0L, DRAG_SEGMENT_MS, true)
                dragStroke = actual
                dispatchGesture(GestureDescription.Builder().addStroke(actual).build(), null, null)
            }
            is RemoteCursorAction.DragEnd -> {
                showCursorAt(action.toX, action.toY)
                cursorView?.setPressedVisual(false)
                val prev = dragStroke
                dragStroke = null
                val path = Path().apply {
                    moveTo(action.fromX, action.fromY)
                    lineTo(action.toX, action.toY)
                }
                val finalStroke = if (prev != null) {
                    runCatching { prev.continueStroke(path, 0L, DRAG_SEGMENT_MS, false) }.getOrNull()
                } else null
                val actual = finalStroke ?: GestureDescription.StrokeDescription(path, 0L, DRAG_SEGMENT_MS, false)
                dispatchGesture(GestureDescription.Builder().addStroke(actual).build(), null, null)
            }
            is RemoteCursorAction.Scroll -> {
                showCursorAt(action.x, action.y)
                dispatchScroll(action.x, action.y, action.dxPx, action.dyPx)
            }
            is RemoteCursorAction.PinchZoom -> {
                showCursorAt(action.x, action.y)
                dispatchPinch(action.x, action.y, action.zoomIn)
            }
            is RemoteCursorAction.SwipePage -> dispatchPageSwipe(action.toRight)
            RemoteCursorAction.GlobalBack -> performGlobalAction(GLOBAL_ACTION_BACK)
            RemoteCursorAction.GlobalHome -> performGlobalAction(GLOBAL_ACTION_HOME)
            RemoteCursorAction.GlobalRecents -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            RemoteCursorAction.GlobalNotifications -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            RemoteCursorAction.GlobalQuickSettings -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            RemoteCursorAction.GlobalScreenshot -> {
                if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            }
        }
    }

    internal fun performGlobal(action: RemoteGlobalKey) {
        when (action) {
            RemoteGlobalKey.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            RemoteGlobalKey.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            RemoteGlobalKey.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            RemoteGlobalKey.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            RemoteGlobalKey.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            RemoteGlobalKey.PAGE_NEXT -> dispatchPageSwipe(toRight = false)
            RemoteGlobalKey.PAGE_PREV -> dispatchPageSwipe(toRight = true)
            RemoteGlobalKey.SCREENSHOT -> {
                if (Build.VERSION.SDK_INT >= 28) performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            }
        }
    }

    private fun dispatchPageSwipe(toRight: Boolean) {
        val y = (screenH * 0.5f).coerceIn(2f, (screenH - 2).coerceAtLeast(2).toFloat())
        val left = (screenW * 0.16f).coerceIn(2f, (screenW - 2).coerceAtLeast(2).toFloat())
        val right = (screenW * 0.84f).coerceIn(2f, (screenW - 2).coerceAtLeast(2).toFloat())
        val path = Path().apply {
            if (toRight) {
                moveTo(left, y)
                lineTo(right, y)
            } else {
                moveTo(right, y)
                lineTo(left, y)
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 210L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchTap(x: Float, y: Float, durationMs: Long) {
        val cx = x.coerceIn(1f, (screenW - 2).coerceAtLeast(1).toFloat())
        val cy = y.coerceIn(1f, (screenH - 2).coerceAtLeast(1).toFloat())
        val path = Path().apply { moveTo(cx, cy) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchScroll(x: Float, y: Float, dxPx: Float, dyPx: Float) {
        // Si ya hay un gesto de scroll en curso, acumulamos el resto para
        // lanzarlo en cuanto termine y evitar que Android lo cancele a medias.
        if (scrollInFlight) {
            pendingScrollX = x
            pendingScrollY = y
            pendingScrollDx = (pendingScrollDx + dxPx).coerceIn(-MAX_QUEUED_SCROLL_PX, MAX_QUEUED_SCROLL_PX)
            pendingScrollDy = (pendingScrollDy + dyPx).coerceIn(-MAX_QUEUED_SCROLL_PX, MAX_QUEUED_SCROLL_PX)
            return
        }
        val maxX = (screenW - 2).coerceAtLeast(2).toFloat()
        val maxY = (screenH - 2).coerceAtLeast(2).toFloat()
        // Si el cursor está pegado al borde en la dirección del gesto, desplazamos
        // ligeramente el origen hacia dentro para que el deslizamiento tenga recorrido real.
        var startX = x.coerceIn(2f, maxX)
        var startY = y.coerceIn(2f, maxY)
        if (dxPx < 0f && startX + dxPx < 2f) startX = (2f - dxPx).coerceIn(2f, maxX)
        else if (dxPx > 0f && startX + dxPx > maxX) startX = (maxX - dxPx).coerceIn(2f, maxX)
        if (dyPx < 0f && startY + dyPx < 2f) startY = (2f - dyPx).coerceIn(2f, maxY)
        else if (dyPx > 0f && startY + dyPx > maxY) startY = (maxY - dyPx).coerceIn(2f, maxY)

        val endX = (startX + dxPx).coerceIn(2f, maxX)
        val endY = (startY + dyPx).coerceIn(2f, maxY)
        if (startX == endX && startY == endY) return
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, SCROLL_DURATION_MS)
        scrollInFlight = true
        val dispatched = dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = finishScroll()
                override fun onCancelled(gestureDescription: GestureDescription?) = finishScroll()
            },
            main
        )
        if (!dispatched) scrollInFlight = false
    }

    private fun finishScroll() {
        scrollInFlight = false
        val dx = pendingScrollDx
        val dy = pendingScrollDy
        if (dx != 0f || dy != 0f) {
            pendingScrollDx = 0f
            pendingScrollDy = 0f
            dispatchScroll(pendingScrollX, pendingScrollY, dx, dy)
        }
    }

    private fun dispatchPinch(x: Float, y: Float, zoomIn: Boolean) {
        val minDim = minOf(screenW, screenH).toFloat()
        val near = (minDim * 0.06f).coerceIn(28f, 90f)
        val far = (minDim * 0.22f).coerceIn(110f, 280f)
        val startOffset = if (zoomIn) near else far
        val endOffset = if (zoomIn) far else near
        val maxX = (screenW - 2).coerceAtLeast(2).toFloat()
        val maxY = (screenH - 2).coerceAtLeast(2).toFloat()
        val cx = x.coerceIn(far + 4f, (maxX - far - 4f).coerceAtLeast(far + 4f))
        val cy = y.coerceIn(far + 4f, (maxY - far - 4f).coerceAtLeast(far + 4f))

        val p1 = Path().apply {
            moveTo((cx - startOffset).coerceIn(2f, maxX), (cy - startOffset).coerceIn(2f, maxY))
            lineTo((cx - endOffset).coerceIn(2f, maxX), (cy - endOffset).coerceIn(2f, maxY))
        }
        val p2 = Path().apply {
            moveTo((cx + startOffset).coerceIn(2f, maxX), (cy + startOffset).coerceIn(2f, maxY))
            lineTo((cx + endOffset).coerceIn(2f, maxX), (cy + endOffset).coerceIn(2f, maxY))
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p1, 0L, PINCH_DURATION_MS))
            .addStroke(GestureDescription.StrokeDescription(p2, 0L, PINCH_DURATION_MS))
            .build()
        dispatchGesture(gesture, null, null)
    }

    private fun showCursorAt(x: Float, y: Float) {
        ensureCursorOverlay()
        if (cursorView == null) return
        pendingCursorX = x
        pendingCursorY = y
        if (!frameScheduled) {
            frameScheduled = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
        main.removeCallbacks(hideRunnable)
        main.postDelayed(hideRunnable, HIDE_AFTER_MS)
    }

    private fun ensureCursorOverlay() {
        if (cursorContainer != null) return
        val manager = wm ?: return
        val density = resources.displayMetrics.density
        val arrowSizePx = (28f * density).coerceAtLeast(24f)
        // Margen superior/izquierdo para que los anillos de pulsación/ripple alrededor de la punta no se recorten
        val tipOffsetPx = 18f * density
        val viewSizePx = (tipOffsetPx + arrowSizePx + 8f * density).toInt().coerceAtLeast(52)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val view = CursorOverlayView(this, tipOffsetPx, arrowSizePx).apply {
            visibility = View.INVISIBLE
            translationX = screenW / 2f - tipOffsetPx
            translationY = screenH / 2f - tipOffsetPx
        }
        val container = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            addView(view, FrameLayout.LayoutParams(viewSizePx, viewSizePx, Gravity.TOP or Gravity.START))
        }
        runCatching {
            manager.addView(container, params)
            cursorContainer = container
            cursorView = view
            cursorTipOffsetPx = tipOffsetPx
        }
    }

    private fun removeCursorOverlay() {
        val container = cursorContainer ?: return
        cursorContainer = null
        cursorView = null
        cursorVisible = false
        runCatching { wm?.removeView(container) }
    }

    private fun readScreenSize() {
        val manager = wm ?: return
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = manager.currentWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) {
                screenW = bounds.width()
                screenH = bounds.height()
                return
            }
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        manager.defaultDisplay?.getRealMetrics(metrics)
        if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
            screenW = metrics.widthPixels
            screenH = metrics.heightPixels
        }
    }

    /**
     * Puntero flecha de alto contraste con feedback visual de estado en GPU
     * (sin llamadas a `WindowManager.updateViewLayout`):
     * - Reposo: flecha blanca clásica con borde oscuro.
     * - Pulsado / arrastrando: anillo y halo de acento en la punta + flecha al 90 % con tinte suave.
     * - Tap: anillo ripple breve (180 ms) que se expande y desvanece.
     * - LongPress: anillo doble más marcado (380 ms).
     */
    private class CursorOverlayView(
        context: Context,
        private val tipOffsetPx: Float,
        private val arrowSizePx: Float
    ) : View(context) {
        companion object {
            private const val TAP_RIPPLE_MS = 180L
            private const val LONG_PRESS_RIPPLE_MS = 380L
            private val ACCENT_RGB = Color.rgb(30, 136, 229)
            private val PRESSED_FILL = Color.rgb(219, 238, 255)
        }

        private val density = resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 15, 23, 42)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val pressGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 30, 136, 229)
            style = Paint.Style.FILL
        }
        private val pressRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ACCENT_RGB
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ACCENT_RGB
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * density
        }
        private val arrow = Path()

        private var pressedVisual = false
        private var rippleStartMs = 0L
        private var rippleDurationMs = 0L
        private var rippleDouble = false

        init {
            rebuildArrow()
        }

        fun setPressedVisual(pressed: Boolean) {
            if (pressedVisual == pressed) return
            pressedVisual = pressed
            invalidate()
        }

        fun triggerTapRipple() {
            rippleStartMs = SystemClock.uptimeMillis()
            rippleDurationMs = TAP_RIPPLE_MS
            rippleDouble = false
            invalidate()
        }

        fun triggerLongPressRipple() {
            rippleStartMs = SystemClock.uptimeMillis()
            rippleDurationMs = LONG_PRESS_RIPPLE_MS
            rippleDouble = true
            invalidate()
        }

        private fun rebuildArrow() {
            val s = arrowSizePx
            val ox = tipOffsetPx
            val oy = tipOffsetPx
            arrow.reset()
            arrow.moveTo(ox, oy)
            arrow.lineTo(ox, oy + s * 0.78f)
            arrow.lineTo(ox + s * 0.23f, oy + s * 0.56f)
            arrow.lineTo(ox + s * 0.41f, oy + s * 0.86f)
            arrow.lineTo(ox + s * 0.54f, oy + s * 0.79f)
            arrow.lineTo(ox + s * 0.36f, oy + s * 0.50f)
            arrow.lineTo(ox + s * 0.68f, oy + s * 0.50f)
            arrow.close()
        }

        override fun onDraw(canvas: Canvas) {
            val cx = tipOffsetPx
            val cy = tipOffsetPx

            // Ripple transitorio de Tap o LongPress centrado en la punta
            var animating = false
            if (rippleDurationMs > 0L) {
                val elapsed = (SystemClock.uptimeMillis() - rippleStartMs).coerceAtLeast(0L)
                val progress = elapsed.toFloat() / rippleDurationMs.toFloat()
                if (progress < 1f) {
                    animating = true
                    val eased = 1f - (1f - progress) * (1f - progress)
                    val maxRadius = (if (rippleDouble) 16f else 13f) * density
                    val outerRadius = 4f * density + eased * (maxRadius - 4f * density)
                    ripplePaint.strokeWidth = (if (rippleDouble) 2.6f else 2.2f) * density
                    ripplePaint.alpha = ((1f - progress) * 230f).toInt().coerceIn(0, 230)
                    canvas.drawCircle(cx, cy, outerRadius, ripplePaint)
                    if (rippleDouble) {
                        val innerProgress = ((progress - 0.18f) / 0.82f).coerceIn(0f, 1f)
                        if (innerProgress > 0f) {
                            val innerEased = 1f - (1f - innerProgress) * (1f - innerProgress)
                            val innerRadius = 3f * density + innerEased * (11f * density)
                            ripplePaint.strokeWidth = 2.0f * density
                            ripplePaint.alpha = ((1f - innerProgress) * 200f).toInt().coerceIn(0, 200)
                            canvas.drawCircle(cx, cy, innerRadius, ripplePaint)
                        }
                    }
                } else {
                    rippleDurationMs = 0L
                }
            }

            // Estado pulsado / arrastrando: halo y anillo fijo en la punta
            if (pressedVisual) {
                canvas.drawCircle(cx, cy, 8.5f * density, pressGlowPaint)
                canvas.drawCircle(cx, cy, 6.5f * density, pressRingPaint)
            }

            fillPaint.color = if (pressedVisual) PRESSED_FILL else Color.WHITE
            if (pressedVisual) {
                canvas.save()
                canvas.scale(0.9f, 0.9f, cx, cy)
                canvas.drawPath(arrow, fillPaint)
                canvas.drawPath(arrow, strokePaint)
                canvas.restore()
            } else {
                canvas.drawPath(arrow, fillPaint)
                canvas.drawPath(arrow, strokePaint)
            }

            if (animating) postInvalidateOnAnimation()
        }
    }
}
