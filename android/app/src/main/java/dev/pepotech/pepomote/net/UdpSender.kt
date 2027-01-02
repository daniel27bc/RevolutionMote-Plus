package dev.pepotech.pepomote.net

import android.os.SystemClock
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * Socket UDP caliente: envía INPUT, responde a los PING del receptor,
 * mide RTT con sus propios PING (1 Hz) y recibe los RUMBLE de la vibración
 * de los juegos.
 */
class UdpSender(
    host: String,
    port: Int,
    private val sessionId: Int,
    /**
     * RUMBLE del receptor para ESTA sesión (los de otra se ignoran). Llega en
     * el hilo del socket: quien lo recibe se encarga de saltar de hilo.
     */
    private val onRumble: ((PmpCodec.Rumble) -> Unit)? = null,
    source: InetAddress? = null,
    existingSocket: DatagramSocket? = null,
    private val onRtt: (Float) -> Unit
) {
    private val socket = (existingSocket ?: DatagramSocket(InetSocketAddress(source, 0))).apply {
        // DSCP EF (46): la Wi-Fi (WMM) mete estos datagramas en la cola de
        // voz, por delante del tráfico normal → menos jitter con la red
        // cargada. Si el sistema lo ignora o lo prohíbe, no pasa nada.
        try {
            trafficClass = 0xB8
        } catch (_: Exception) {
        }
        connect(InetSocketAddress(InetAddress.getByName(host), port))
    }

    @Volatile
    private var running = true

    /** Paquete de envío reutilizable para evitar ~250 asignaciones/s en la ruta caliente. */
    private val txLock = Any()
    private val txPacket = DatagramPacket(ByteArray(0), 0)

    private val listener = Thread({
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY)
        } catch (_: Throwable) {
        }
        val buf = ByteArray(256)
        val pkt = DatagramPacket(buf, buf.size)
        while (running) {
            try {
                socket.receive(pkt)
                when (PmpCodec.packetType(buf, pkt.length)) {
                    PmpCodec.TYPE_PING -> {
                        // Eco: mismo cuerpo, tipo PONG
                        send(PmpCodec.encodePong(PmpCodec.pingSession(buf), PmpCodec.pingT(buf)))
                    }

                    PmpCodec.TYPE_PONG -> {
                        if (PmpCodec.pingSession(buf) == sessionId) {
                            val rttUs = nowUs() - PmpCodec.pingT(buf)
                            if (rttUs in 0..5_000_000) onRtt(rttUs / 1000f)
                        }
                    }

                    PmpCodec.TYPE_RUMBLE -> {
                        // Vibración que pide el juego: solo la de esta sesión
                        val r = PmpCodec.decodeRumble(buf, pkt.length)
                        if (r != null && r.sessionId == sessionId) onRumble?.invoke(r)
                    }

                    else -> Unit
                }
            } catch (_: Exception) {
                // socket cerrado o error puntual
            }
        }
    }, "pepomote-udp-listener").apply { isDaemon = true; start() }

    private val pinger = Thread({
        while (running) {
            try {
                send(PmpCodec.encodePing(sessionId, nowUs()))
                Thread.sleep(1000)
            } catch (_: InterruptedException) {
                break
            } catch (_: Exception) {
            }
        }
    }, "pepomote-udp-ping").apply { isDaemon = true; start() }

    fun send(data: ByteArray, length: Int = data.size) {
        try {
            synchronized(txLock) {
                txPacket.setData(data, 0, length)
                socket.send(txPacket)
            }
            dev.pepotech.pepomote.control.Diag.packets.incrementAndGet()
        } catch (_: Exception) {
        }
    }

    fun close() {
        running = false
        pinger.interrupt()
        socket.close()
        listener.join(500)
    }

    private fun nowUs() = SystemClock.elapsedRealtimeNanos() / 1000
}
