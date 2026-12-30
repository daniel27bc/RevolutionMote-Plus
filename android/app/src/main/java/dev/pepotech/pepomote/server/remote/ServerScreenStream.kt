package dev.pepotech.pepomote.server.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import dev.pepotech.pepomote.net.ScreenFrames
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Codificador puro de tramas binarias del canal de pantalla (`PMPS`, PROTOCOL.md §4.4).
 * Compatible byte a byte con [ScreenFrames].
 */
object ScreenFrameEncoder {
    private val MAGIC = "PMPS".toByteArray(Charsets.US_ASCII)

    fun encode(type: Int, payload: ByteArray, length: Int = payload.size): ByteArray {
        val len = length.coerceAtLeast(0)
        val out = ByteArray(ScreenFrames.HEADER_LEN + len)
        System.arraycopy(MAGIC, 0, out, 0, 4)
        out[4] = type.toByte()
        ByteBuffer.wrap(out, 5, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(len)
        if (len > 0) System.arraycopy(payload, 0, out, ScreenFrames.HEADER_LEN, len)
        return out
    }
}

/**
 * Calcula un tamaño par y proporcional que encaje dentro de `maxW × maxH`
 * para mantener la compresión JPEG rápida y sin bandas negras.
 */
object ScreenSizePlanner {
    const val MIN_EDGE = 64
    const val MAX_EDGE = 1080

    fun fit(srcW: Int, srcH: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
        val sw = srcW.coerceAtLeast(MIN_EDGE)
        val sh = srcH.coerceAtLeast(MIN_EDGE)
        val limitW = maxW.coerceIn(MIN_EDGE, MAX_EDGE)
        val limitH = maxH.coerceIn(MIN_EDGE, MAX_EDGE)
        val scale = minOf(1f, limitW.toFloat() / sw, limitH.toFloat() / sh)
        val w = ((sw * scale).roundToInt() and 1.inv()).coerceAtLeast(MIN_EDGE)
        val h = ((sh * scale).roundToInt() and 1.inv()).coerceAtLeast(MIN_EDGE)
        return w to h
    }
}

/**
 * Captura opcional de pantalla del Servidor Android mediante [MediaProjection]
 * para servirla por el mismo canal `screen` que usa Wii U ([dev.pepotech.pepomote.net.ScreenClient]).
 *
 * Solo captura mientras el usuario la activa explícitamente en el dispositivo
 * servidor; si se detiene o el sistema revoca la proyección, cierra los
 * recursos y avisa a los clientes conectados.
 */
object ScreenCaptureHub {
    private const val CAPTURE_MAX_EDGE = 960
    private const val ACK_TIMEOUT_MS = 4000
    private const val KEEPALIVE_WAIT_MS = 1500L

    private val lock = Object()
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var latestBitmap: Bitmap? = null
    private var frameSeq = 0L

    fun isAvailable(): Boolean = _active.value

    fun start(context: Context, mediaProjection: MediaProjection): Boolean {
        stop()
        val (srcW, srcH, dpi) = readDisplayMetrics(context)
        val (capW, capH) = ScreenSizePlanner.fit(srcW, srcH, CAPTURE_MAX_EDGE, CAPTURE_MAX_EDGE)
        val thread = HandlerThread("RevolutionMote-screen-cap").apply { start() }
        val handler = Handler(thread.looper)

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                stop()
            }
        }
        return runCatching {
            mediaProjection.registerCallback(callback, handler)
            val reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
            reader.setOnImageAvailableListener({ r -> onImage(r, capW, capH) }, handler)
            val display = mediaProjection.createVirtualDisplay(
                "RevolutionMote-Screen",
                capW,
                capH,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
            synchronized(lock) {
                projection = mediaProjection
                imageReader = reader
                virtualDisplay = display
                captureThread = thread
                frameSeq = 0L
                _active.value = true
                lock.notifyAll()
            }
            true
        }.onFailure {
            runCatching { mediaProjection.stop() }
            thread.quitSafely()
            stop()
        }.getOrDefault(false)
    }

    fun stop() {
        val oldProjection: MediaProjection?
        val oldDisplay: VirtualDisplay?
        val oldReader: ImageReader?
        val oldThread: HandlerThread?
        val oldBitmap: Bitmap?
        synchronized(lock) {
            _active.value = false
            oldProjection = projection
            oldDisplay = virtualDisplay
            oldReader = imageReader
            oldThread = captureThread
            oldBitmap = latestBitmap
            projection = null
            virtualDisplay = null
            imageReader = null
            captureThread = null
            latestBitmap = null
            lock.notifyAll()
        }
        runCatching { oldDisplay?.release() }
        runCatching { oldReader?.close() }
        runCatching { oldProjection?.stop() }
        runCatching { oldThread?.quitSafely() }
        runCatching { oldBitmap?.recycle() }
    }

    /**
     * Sirve tramas JPEG (`PMPS`) sobre un socket TCP bloqueante que ya recibió
     * `{"m":"screen","ok":true}\n`. Espera 1 byte `ACK` tras cada imagen para
     * mantener siempre 1 trama en vuelo (sin cola de latencia).
     */
    fun serveStream(socket: Socket, maxW: Int, maxH: Int, quality: Int, stoppedStatus: String) {
        val q = quality.coerceIn(30, 90)
        val outBuf = ByteArrayOutputStream(64 * 1024)
        var lastSentSeq = -1L
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = ACK_TIMEOUT_MS
            val input = socket.getInputStream()
            val output = socket.getOutputStream()

            while (_active.value && !socket.isClosed) {
                val frame: Pair<Long, Bitmap>? = synchronized(lock) {
                    if (!_active.value) return@synchronized null
                    if (frameSeq == lastSentSeq || latestBitmap == null) {
                        runCatching { lock.wait(KEEPALIVE_WAIT_MS) }
                    }
                    if (!_active.value) return@synchronized null
                    val bmp = latestBitmap
                    if (bmp != null && !bmp.isRecycled && frameSeq != lastSentSeq) {
                        frameSeq to bmp.copy(Bitmap.Config.ARGB_8888, false)
                    } else null
                }

                if (!_active.value) {
                    val statusBytes = stoppedStatus.toByteArray(Charsets.UTF_8)
                    output.write(ScreenFrameEncoder.encode(ScreenFrames.TYPE_STATUS, statusBytes))
                    output.flush()
                    break
                }

                if (frame == null) {
                    output.write(ScreenFrameEncoder.encode(ScreenFrames.TYPE_KEEPALIVE, ByteArray(0)))
                    output.flush()
                    continue
                }

                val (seq, bmp) = frame
                try {
                    val (tw, th) = ScreenSizePlanner.fit(bmp.width, bmp.height, maxW, maxH)
                    val encoded = if (tw != bmp.width || th != bmp.height) {
                        val scaled = Bitmap.createScaledBitmap(bmp, tw, th, true)
                        try {
                            outBuf.reset()
                            scaled.compress(Bitmap.CompressFormat.JPEG, q, outBuf)
                            outBuf.toByteArray()
                        } finally {
                            if (scaled !== bmp) scaled.recycle()
                        }
                    } else {
                        outBuf.reset()
                        bmp.compress(Bitmap.CompressFormat.JPEG, q, outBuf)
                        outBuf.toByteArray()
                    }
                    output.write(ScreenFrameEncoder.encode(ScreenFrames.TYPE_IMAGE, encoded))
                    output.flush()
                    lastSentSeq = seq
                    // Confirmación 1-en-vuelo de ScreenClient
                    if (input.read() < 0) break
                } finally {
                    bmp.recycle()
                }
            }
        } catch (_: Exception) {
            // Cliente desconectado o timeout de ACK
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun onImage(reader: ImageReader, width: Int, height: Int) {
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return
        try {
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * width
            val bmpW = width + rowPadding / pixelStride
            val raw = Bitmap.createBitmap(bmpW, height, Bitmap.Config.ARGB_8888)
            raw.copyPixelsFromBuffer(buffer)
            val cropped = if (bmpW != width) {
                val c = Bitmap.createBitmap(raw, 0, 0, width, height)
                raw.recycle()
                c
            } else raw
            synchronized(lock) {
                if (!_active.value) {
                    cropped.recycle()
                    return
                }
                val prev = latestBitmap
                latestBitmap = cropped
                frameSeq++
                lock.notifyAll()
                prev?.recycle()
            }
        } catch (_: Exception) {
        } finally {
            runCatching { image.close() }
        }
    }

    private fun readDisplayMetrics(context: Context): Triple<Int, Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val dpi = context.resources.displayMetrics.densityDpi.coerceAtLeast(160)
        if (wm != null && Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            if (b.width() > 0 && b.height() > 0) return Triple(b.width(), b.height(), dpi)
        }
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm?.defaultDisplay?.getRealMetrics(dm)
        val w = dm.widthPixels.takeIf { it > 0 } ?: 1080
        val h = dm.heightPixels.takeIf { it > 0 } ?: 1920
        return Triple(w, h, dpi)
    }
}
