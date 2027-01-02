package dev.pepotech.pepomote.net

import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom

/**
 * Lógica pura del Modo B (conexión inversa PC → móvil, sin permisos de
 * administrador en Windows): generación y validación del PIN de un solo uso
 * con límite de intentos fallidos.
 */
object ReversePin {
    const val DEFAULT_PORT = 26761
    const val MAX_BAD_ATTEMPTS = 5

    fun generate(random: SecureRandom = SecureRandom()): String =
        "%04d".format(random.nextInt(10_000))

    fun isValidFormat(pin: String): Boolean =
        pin.length == 4 && pin.all { it in '0'..'9' }

    data class HelloRequest(
        val pin: String,
        val pcName: String,
        val token: String
    )

    enum class AuthResult {
        Accepted,
        BadPin,
        LockedOut,
        Invalid
    }

    /**
     * Puerta de autenticación por PIN para una sesión de espera del Modo B.
     * Tras [maxAttempts] fallos consecutivos bloquea la sesión y obliga a
     * generar un PIN nuevo.
     */
    class PinGate(
        val expectedPin: String,
        private val maxAttempts: Int = MAX_BAD_ATTEMPTS
    ) {
        private var failedAttempts = 0
        private var consumed = false

        fun verify(candidate: String?): AuthResult {
            if (consumed || failedAttempts >= maxAttempts) return AuthResult.LockedOut
            val clean = candidate?.trim().orEmpty()
            if (!isValidFormat(clean)) {
                failedAttempts++
                return if (failedAttempts >= maxAttempts) AuthResult.LockedOut else AuthResult.BadPin
            }
            return if (constantTimeEquals(expectedPin, clean)) {
                consumed = true
                AuthResult.Accepted
            } else {
                failedAttempts++
                if (failedAttempts >= maxAttempts) AuthResult.LockedOut else AuthResult.BadPin
            }
        }

        private fun constantTimeEquals(a: String, b: String): Boolean {
            if (a.length != b.length) return false
            var diff = 0
            for (i in a.indices) {
                diff = diff or (a[i].code xor b[i].code)
            }
            return diff == 0
        }
    }

    /** Parsea la primera línea JSON enviada por el PC en Modo B (`reverse_hello`). */
    fun parseReverseHello(line: String): HelloRequest? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val obj = JSONObject(trimmed)
            if (obj.optString("m") != "reverse_hello") return null
            if (obj.optInt("pv", -1) != 1) return null
            val pin = obj.optString("pin", "").trim()
            val name = obj.optString("name", "PC").trim().ifEmpty { "PC" }
            val token = obj.optString("token", "").trim()
            if (token.isEmpty() || token.length > 512) return null
            HelloRequest(pin = pin, pcName = name, token = token)
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Servidor temporal en el móvil para el Modo B (experimental): escucha en la
 * LAN a que el PC abra la conexión TCP saliente, autentica el PIN de un solo
 * uso y entrega el [Socket] TCP + [DatagramSocket] UDP pre-vinculado para
 * continuar con el protocolo estándar de [ControlClient] y [UdpSender].
 */
class ReverseHost(
    val pin: String = ReversePin.generate(),
    private val onAccepted: (Accepted) -> Unit,
    private val onFailed: (String) -> Unit
) {
    data class Accepted(
        val socket: Socket,
        val udpSocket: DatagramSocket,
        val pcHost: String,
        val pcName: String,
        val pcToken: String
    )

    @Volatile
    private var running = true
    private var handedOff = false
    private val gate = ReversePin.PinGate(pin)
    private val serverSocket: ServerSocket = openServerSocket()
    private val udpSocket: DatagramSocket = DatagramSocket(0)

    /** Puerto TCP en el que escucha el móvil (normalmente 26761). */
    val listenPort: Int
        get() = serverSocket.localPort

    private val thread = Thread({
        try {
            while (running) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                handleClient(client)
            }
        } finally {
            if (!handedOff) {
                try { udpSocket.close() } catch (_: Exception) {}
            }
            try { serverSocket.close() } catch (_: Exception) {}
        }
    }, "pepomote-reverse-host").apply {
        isDaemon = true
        start()
    }

    private fun handleClient(client: Socket) {
        try {
            client.tcpNoDelay = true
            client.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val line = reader.readLine()
            val req = line?.let(ReversePin::parseReverseHello)
            if (req == null) {
                writeErr(client, "bad_protocol", "Mensaje no válido")
                client.close()
                return
            }
            when (gate.verify(req.pin)) {
                ReversePin.AuthResult.Accepted -> {
                    val host = client.inetAddress?.hostAddress
                    if (host.isNullOrBlank()) {
                        client.close()
                        return
                    }
                    handedOff = true
                    running = false
                    try { serverSocket.close() } catch (_: Exception) {}
                    client.soTimeout = 0
                    onAccepted(
                        Accepted(
                            socket = client,
                            udpSocket = udpSocket,
                            pcHost = host,
                            pcName = req.pcName,
                            pcToken = req.token
                        )
                    )
                }

                ReversePin.AuthResult.BadPin -> {
                    writeErr(client, "bad_pin", "PIN incorrecto")
                    client.close()
                }

                ReversePin.AuthResult.LockedOut -> {
                    writeErr(client, "bad_pin", "Demasiados intentos")
                    client.close()
                    running = false
                    try { serverSocket.close() } catch (_: Exception) {}
                    onFailed("locked_out")
                }

                ReversePin.AuthResult.Invalid -> {
                    client.close()
                }
            }
        } catch (_: Exception) {
            if (!handedOff) {
                try { client.close() } catch (_: Exception) {}
            }
        }
    }

    private fun writeErr(client: Socket, code: String, msg: String) {
        try {
            val writer = BufferedWriter(OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8))
            writer.write(JSONObject().put("m", "err").put("code", code).put("msg", msg).toString())
            writer.newLine()
            writer.flush()
        } catch (_: Exception) {
        }
    }

    fun close() {
        running = false
        try { serverSocket.close() } catch (_: Exception) {}
        if (!handedOff) {
            try { udpSocket.close() } catch (_: Exception) {}
        }
    }

    companion object {
        private fun openServerSocket(): ServerSocket {
            return try {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(ReversePin.DEFAULT_PORT))
                }
            } catch (_: Exception) {
                ServerSocket(0)
            }
        }
    }
}
