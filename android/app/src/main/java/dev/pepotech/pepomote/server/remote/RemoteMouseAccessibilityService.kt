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
        private const val SCROLL_DURATION_MS = 110L
        private const val PINCH_DURATION_MS = 180L
        private const val MAX_QUEUED_SCROLL_PX = 680f
    }

    private val main = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var cursorContainer: FrameLayout? = null
    private var cursorView: CursorOverlayView? = null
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
        view.translationX = pendingCursorX
        view.translationY = pendingCursorY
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
        cursorView?.visibility = View.INVISIBLE
        cursorVisible = false
    }

    internal fun applyAction(action: RemoteCursorAction) {
        when (action) {
            is RemoteCursorAction.MoveCursor -> showCursorAt(action.x, action.y)
            is RemoteCursorAction.Tap -> {
                showCursorAt(action.x, action.y)
                dispatchTap(action.x, action.y, TAP_DURATION_MS)
            }
            is RemoteCursorAction.LongPress -> {
                showCursorAt(action.x, action.y)
                dispatchTap(action.x, action.y, LONG_PRESS_DURATION_MS)
            }
            is RemoteCursorAction.DragStart -> {
                showCursorAt(action.x, action.y)
                val path = Path().apply { moveTo(action.x, action.y) }
                val stroke = GestureDescription.StrokeDescription(path, 0L, DRAG_SEGMENT_MS, true)
                dragStroke = stroke
                dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
            }
            is RemoteCursorAction.DragMove -> {
                showCursorAt(action.toX, action.toY)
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
        val sizePx = (28 * density).toInt().coerceAtLeast(24)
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
        val view = CursorOverlayView(this).apply {
            visibility = View.INVISIBLE
            translationX = screenW / 2f
            translationY = screenH / 2f
        }
        val container = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            addView(view, FrameLayout.LayoutParams(sizePx, sizePx, Gravity.TOP or Gravity.START))
        }
        runCatching {
            manager.addView(container, params)
            cursorContainer = container
            cursorView = view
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

    /** Puntero flecha de alto contraste (borde oscuro y relleno blanco). */
    private class CursorOverlayView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 15, 23, 42)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * resources.displayMetrics.density
            strokeJoin = Paint.Join.ROUND
        }
        private val arrow = Path()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val s = minOf(w, h).toFloat()
            arrow.reset()
            arrow.moveTo(s * 0.08f, s * 0.08f)
            arrow.lineTo(s * 0.08f, s * 0.86f)
            arrow.lineTo(s * 0.31f, s * 0.64f)
            arrow.lineTo(s * 0.49f, s * 0.94f)
            arrow.lineTo(s * 0.62f, s * 0.87f)
            arrow.lineTo(s * 0.44f, s * 0.58f)
            arrow.lineTo(s * 0.76f, s * 0.58f)
            arrow.close()
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawPath(arrow, fillPaint)
            canvas.drawPath(arrow, strokePaint)
        }
    }
}
