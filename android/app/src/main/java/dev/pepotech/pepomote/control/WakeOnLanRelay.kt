package dev.pepotech.pepomote.control

import android.content.Context
import dev.pepotech.pepomote.net.PairStore
import dev.pepotech.pepomote.net.Pairing
import dev.pepotech.pepomote.net.ReceiverCapabilities
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/**
 * Puente remoto de Wake-on-LAN a través de un dispositivo con el Servidor
 * Android de RevolutionMote+ encendido en el mismo Wi-Fi que el PC.
 *
 * Permite encender el PC desde fuera de casa (por ejemplo mediante Tailscale
 * o una VPN): este móvil envía una orden `wol` autenticada al Android de casa
 * por TCP, y ese servidor difunde el paquete mágico en la red local del PC.
 */
object WakeOnLanRelay {
    private const val CONNECT_TIMEOUT_MS = 4000
    private const val READ_TIMEOUT_MS = 4000
    const val DEFAULT_PORT = 26761

    enum class Outcome {
        OK_LOCAL,
        OK_RELAY,
        NO_RELAY_DEVICE,
        UNREACHABLE,
        AUTH_FAILED,
        UNSUPPORTED,
        FAILED
    }

    data class Reply(val id: String, val ok: Boolean, val error: String)

    data class Target(val host: String, val port: Int, val token: String, val name: String)

    /** Valida una dirección IPv4 pura (`a.b.c.d`) para evitar resoluciones DNS arbitrarias en el servidor. */
    fun sanitizeIpv4(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= 15 } ?: return null
        val parts = text.split('.')
        if (parts.size != 4) return null
        for (p in parts) {
            if (p.isEmpty() || p.length > 3 || !p.all { it.isDigit() }) return null
            val n = p.toIntOrNull() ?: return null
            if (n !in 0..255) return null
        }
        return text
    }

    /** Analiza `host` o `host:puerto` opcional para la IP de Tailscale/VPN del puente. */
    fun parseHostPort(raw: String, defaultPort: Int = DEFAULT_PORT): Pair<String, Int>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) return null
        val lastColon = trimmed.lastIndexOf(':')
        if (lastColon > 0 && trimmed.indexOf(':') == lastColon) {
            val host = trimmed.substring(0, lastColon).trim()
            val port = trimmed.substring(lastColon + 1).trim().toIntOrNull() ?: return null
            if (host.isEmpty() || port !in 1..65535) return null
            return host to port
        }
        return trimmed to defaultPort
    }

    /** Construye el `hello` de una sola ida con petición `wol` autenticada (no ocupa ranura de mando). */
    fun buildHelloRequest(id: String, token: String, mac: ByteArray, pcHost: String?): JSONObject =
        JSONObject()
            .put("m", "hello")
            .put("pv", 1)
            .put("token", token)
            .put("name", "Wake-on-LAN")
            .put("wol_id", id)
            .put("wol_mac", WakeOnLan.format(mac))
            .apply { sanitizeIpv4(pcHost)?.let { put("wol_host", it) } }

    /** Construye un mensaje `wol` para sesiones ya abiertas. */
    fun buildCommandRequest(id: String, mac: ByteArray, pcHost: String?): JSONObject =
        JSONObject()
            .put("m", "wol")
            .put("id", id)
            .put("mac", WakeOnLan.format(mac))
            .apply { sanitizeIpv4(pcHost)?.let { put("host", it) } }

    fun parseReply(json: JSONObject): Reply? {
        if (json.optString("m") != "wol") return null
        val id = json.optString("id").takeIf { it.isNotEmpty() && it.length <= 36 } ?: return null
        return Reply(id, json.optBoolean("ok", false), json.optString("error"))
    }

    /** Resuelve a qué servidor Android enviar la orden según los equipos emparejados y el override VPN opcional. */
    fun resolveTarget(
        androidServers: List<Pairing>,
        savedToken: String,
        hostOverride: String
    ): Target? {
        val chosen = androidServers.firstOrNull { it.token == savedToken } ?: androidServers.firstOrNull() ?: return null
        val override = parseHostPort(hostOverride, chosen.port)
        val host = override?.first ?: chosen.host
        val port = override?.second ?: chosen.port
        return Target(host = host, port = port, token = chosen.token, name = chosen.pcName)
    }

    /** Envía la orden `wol` por TCP al Servidor Android puente (bloqueante; llamar fuera del hilo UI). */
    fun sendViaRelayBlocking(target: Target, mac: ByteArray, pcHost: String?): Outcome {
        val id = UUID.randomUUID().toString()
        val request = buildHelloRequest(id, target.token, mac, pcHost)
        return try {
            Socket().use { socket ->
                socket.tcpNoDelay = true
                socket.soTimeout = READ_TIMEOUT_MS
                socket.connect(InetSocketAddress(target.host, target.port), CONNECT_TIMEOUT_MS)
                val out = socket.getOutputStream()
                out.write((request.toString() + "\n").toByteArray(Charsets.UTF_8))
                out.flush()
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val line = reader.readLine() ?: return Outcome.UNREACHABLE
                val json = JSONObject(line)
                when (json.optString("m")) {
                    "wol" -> {
                        val reply = parseReply(json)
                        if (reply != null && reply.id == id && reply.ok) Outcome.OK_RELAY else Outcome.FAILED
                    }
                    "err" -> when (json.optString("code")) {
                        "bad_token", "bad_code", "rate_limited" -> Outcome.AUTH_FAILED
                        else -> Outcome.FAILED
                    }
                    "ok" -> {
                        // Un servidor Android antiguo (sin soporte wol_mac en hello) responde ok: no soporta el puente
                        if (!json.optBoolean("wol_relay", false)) Outcome.UNSUPPORTED else Outcome.FAILED
                    }
                    else -> Outcome.FAILED
                }
            }
        } catch (_: Exception) {
            Outcome.UNREACHABLE
        }
    }

    /**
     * Enciende el PC usando el modo configurado: directo en red local o a través
     * del Servidor Android puente (en un hilo de fondo).
     */
    fun wake(context: Context, mac: ByteArray, onDone: (Outcome, String?) -> Unit) {
        val app = context.applicationContext
        val pairings = PairStore.all(app)
        val pcHost = pairings.firstOrNull { it.platform != ReceiverCapabilities.ANDROID }?.host
            ?: PairStore.load(app)?.host
        if (!AppPrefs.wolRelayEnabled(app)) {
            WakeOnLan.send(mac, pcHost) { ok ->
                onDone(if (ok) Outcome.OK_LOCAL else Outcome.FAILED, null)
            }
            return
        }
        val androidServers = pairings.filter { it.platform == ReceiverCapabilities.ANDROID }
        val target = resolveTarget(
            androidServers = androidServers,
            savedToken = AppPrefs.wolRelayToken(app),
            hostOverride = AppPrefs.wolRelayHost(app)
        )
        if (target == null) {
            onDone(Outcome.NO_RELAY_DEVICE, null)
            return
        }
        Thread({
            val outcome = sendViaRelayBlocking(target, mac, pcHost)
            onDone(outcome, target.name)
        }, "wake-on-lan-relay").start()
    }
}
