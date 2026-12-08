package dev.pepotech.pepomote.net

/**
 * Codec del protocolo PMP v1. Fuente de verdad: protocol/PROTOCOL.md.
 * Paridad garantizada por los vectores dorados (PmpCodecTest ↔ tests de Rust).
 */
object PmpCodec {
    const val MAGIC = 0x31504D50 // "PMP1" LE
    const val TYPE_INPUT: Byte = 0x01
    const val TYPE_PING: Byte = 0x02
    const val TYPE_PONG: Byte = 0x03

    /** RUMBLE (receptor -> movil, PROTOCOL.md 4.5): la vibracion que pide el juego. */
    const val TYPE_RUMBLE: Byte = 0x04
    const val INPUT_LEN = 72

    /** INPUT con el bloque de extensión Wii U / Switch (FLAG_EXT): bytes 72-79. */
    const val INPUT_EXT_LEN = 80
    const val PING_LEN = 20
    const val RUMBLE_LEN = 20

    val DISCOVER = "PMPDISCOVER1".toByteArray(Charsets.US_ASCII)
    const val HERE_PREFIX = "PMPHERE1 "

    /** flags bit0: el quaternion es válido (hay GAME_ROTATION_VECTOR). */
    const val FLAG_QUAT_VALID = 1

    /** flags bit1: bytes 6-7 llevan el stick (Nunchuk o izquierdo del GamePad). */
    const val FLAG_STICK_VALID = 2

    /**
     * flags bit2: el paquete mide 80 bytes y los bytes 72-79 llevan el bloque
     * Wii U / Switch (stick derecho + táctil, solo Wii U). Solo se emite con
     * `cemu` o `switch` y su capacidad confirmados por el receptor.
     */
    const val FLAG_EXT = 4

    /** flags bit3: hay un dedo en la pantalla táctil del GamePad (touch_x/y válidos). */
    const val FLAG_TOUCH = 8

    /**
     * flags bit4: apuntado por INCLINACIÓN. El móvil no tiene giroscopio real
     * (o el usuario eligió el acelerómetro): el receptor saca el cursor del
     * acelerómetro (horizontal = roll, vertical = pitch) y no del quaternion
     * ni del gyro, que se siguen enviando tal cual. Solo se emite si el `ok`
     * del receptor trae `"tilt":true` (el servidor Android descarta flags
     * desconocidos).
     */
    const val FLAG_TILT = 16

    /**
     * Escribe un paquete INPUT de 72 u 80 bytes directamente en [dst] sin
     * reservar `ByteBuffer` ni `ByteArray` (ruta caliente de 250 Hz).
     * Devuelve la longitud escrita ([INPUT_LEN] o [INPUT_EXT_LEN]).
     */
    fun encodeInputInto(
        dst: ByteArray,
        sessionId: Int,
        seq: Int,
        tSensorUs: Long,
        quat: FloatArray, // w, x, y, z
        gyro: FloatArray, // rad/s
        accel: FloatArray, // m/s²
        buttons: Int,
        recenterCount: Int,
        batteryPct: Int,
        touchScrollDy: Int,
        flags: Int = 0,
        stickX: Int = 0, // Nunchuk / stick izq: −127..127, + derecha (0 en un Wiimote)
        stickY: Int = 0, // Nunchuk / stick izq: −127..127, + arriba (0 en un Wiimote)
        stick2X: Int = 0, // stick derecho del GamePad (solo con FLAG_EXT)
        stick2Y: Int = 0,
        touchX: Int = 0, // táctil 0..65535, 0 = borde izquierdo (solo con FLAG_EXT)
        touchY: Int = 0, // táctil 0..65535, 0 = arriba
        switchPad: Boolean = false
    ): Int {
        val ext = flags and FLAG_EXT != 0
        val len = if (ext) INPUT_EXT_LEN else INPUT_LEN
        require(dst.size >= len) { "Buffer demasiado pequeño: ${dst.size} < $len" }
        putIntLe(dst, 0, MAGIC)
        dst[4] = TYPE_INPUT
        dst[5] = ((if (switchPad) flags and FLAG_TOUCH.inv() else flags) and 0xFF).toByte()
        dst[6] = stickX.coerceIn(-127, 127).toByte()
        dst[7] = stickY.coerceIn(-127, 127).toByte()
        putIntLe(dst, 8, sessionId)
        putIntLe(dst, 12, seq)
        putLongLe(dst, 16, tSensorUs)
        putFloatLe(dst, 24, quat[0])
        putFloatLe(dst, 28, quat[1])
        putFloatLe(dst, 32, quat[2])
        putFloatLe(dst, 36, quat[3])
        putFloatLe(dst, 40, gyro[0])
        putFloatLe(dst, 44, gyro[1])
        putFloatLe(dst, 48, gyro[2])
        putFloatLe(dst, 52, accel[0])
        putFloatLe(dst, 56, accel[1])
        putFloatLe(dst, 60, accel[2])
        putIntLe(dst, 64, if (switchPad) buttons and (1 shl 27).inv() else buttons)
        dst[68] = (recenterCount and 0xFF).toByte()
        dst[69] = batteryPct.coerceIn(0, 100).toByte()
        putShortLe(dst, 70, touchScrollDy.coerceIn(-32768, 32767))
        if (ext) {
            dst[72] = stick2X.coerceIn(-127, 127).toByte()
            dst[73] = stick2Y.coerceIn(-127, 127).toByte()
            putShortLe(dst, 74, if (switchPad) 0 else touchX.coerceIn(0, 0xFFFF))
            putShortLe(dst, 76, if (switchPad) 0 else touchY.coerceIn(0, 0xFFFF))
            dst[78] = 0
            dst[79] = 0
        }
        return len
    }

    /**
     * INPUT de 72 bytes, u 80 si `flags` lleva [FLAG_EXT] (entonces van
     * detrás el stick derecho, el táctil y dos bytes reservados a 0).
     */
    fun encodeInput(
        sessionId: Int,
        seq: Int,
        tSensorUs: Long,
        quat: FloatArray, // w, x, y, z
        gyro: FloatArray, // rad/s
        accel: FloatArray, // m/s²
        buttons: Int,
        recenterCount: Int,
        batteryPct: Int,
        touchScrollDy: Int,
        flags: Int = 0,
        stickX: Int = 0, // Nunchuk / stick izq: −127..127, + derecha (0 en un Wiimote)
        stickY: Int = 0, // Nunchuk / stick izq: −127..127, + arriba (0 en un Wiimote)
        stick2X: Int = 0, // stick derecho del GamePad (solo con FLAG_EXT)
        stick2Y: Int = 0,
        touchX: Int = 0, // táctil 0..65535, 0 = borde izquierdo (solo con FLAG_EXT)
        touchY: Int = 0, // táctil 0..65535, 0 = arriba
        switchPad: Boolean = false
    ): ByteArray {
        val out = ByteArray(if (flags and FLAG_EXT != 0) INPUT_EXT_LEN else INPUT_LEN)
        encodeInputInto(
            dst = out,
            sessionId = sessionId,
            seq = seq,
            tSensorUs = tSensorUs,
            quat = quat,
            gyro = gyro,
            accel = accel,
            buttons = buttons,
            recenterCount = recenterCount,
            batteryPct = batteryPct,
            touchScrollDy = touchScrollDy,
            flags = flags,
            stickX = stickX,
            stickY = stickY,
            stick2X = stick2X,
            stick2Y = stick2Y,
            touchX = touchX,
            touchY = touchY,
            switchPad = switchPad
        )
        return out
    }

    fun encodePing(sessionId: Int, tUs: Long): ByteArray = encodePingLike(TYPE_PING, sessionId, tUs)
    fun encodePong(sessionId: Int, tUs: Long): ByteArray = encodePingLike(TYPE_PONG, sessionId, tUs)

    private fun encodePingLike(type: Byte, sessionId: Int, tUs: Long): ByteArray {
        val out = ByteArray(PING_LEN)
        putIntLe(out, 0, MAGIC)
        out[4] = type
        putIntLe(out, 8, sessionId)
        putLongLe(out, 12, tUs)
        return out
    }

    /** Devuelve el tipo del paquete o null si no es PMP. */
    fun packetType(data: ByteArray, len: Int): Byte? {
        if (len < 12) return null
        if (getIntLe(data, 0) != MAGIC) return null
        return data[4]
    }

    /** Extrae el t_us de un PING/PONG. */
    fun pingT(data: ByteArray): Long = getLongLe(data, 12)

    /** Extrae el session_id de un PING/PONG. */
    fun pingSession(data: ByteArray): Int = getIntLe(data, 8)

    /**
     * Un RUMBLE decodificado: es ESTADO (el receptor lo repite cada 100 ms
     * mientras vibra), no un evento; `ttlMs` = 0 en el de parada.
     */
    data class Rumble(
        val sessionId: Int,
        val seq: Int,
        /** Motor grande, 0..255. */
        val strong: Int,
        /** Motor pequeno, 0..255. */
        val weak: Int,
        /** Sin otro RUMBLE en este tiempo el movil para solo. */
        val ttlMs: Int
    )

    /**
     * RUMBLE de 20 bytes; null con otra longitud, otro magic u otro tipo (un
     * PING mide lo mismo). Quien filtra la sesion es el que lo recibe.
     */
    fun decodeRumble(data: ByteArray, len: Int): Rumble? {
        if (len != RUMBLE_LEN || packetType(data, len) != TYPE_RUMBLE) return null
        return Rumble(
            sessionId = getIntLe(data, 8),
            seq = getIntLe(data, 12),
            strong = data[16].toInt() and 0xFF,
            weak = data[17].toInt() and 0xFF,
            ttlMs = ((data[19].toInt() and 0xFF) shl 8) or (data[18].toInt() and 0xFF)
        )
    }

    private fun putShortLe(dst: ByteArray, off: Int, v: Int) {
        dst[off] = (v and 0xFF).toByte()
        dst[off + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    private fun putIntLe(dst: ByteArray, off: Int, v: Int) {
        dst[off] = (v and 0xFF).toByte()
        dst[off + 1] = ((v ushr 8) and 0xFF).toByte()
        dst[off + 2] = ((v ushr 16) and 0xFF).toByte()
        dst[off + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun putLongLe(dst: ByteArray, off: Int, v: Long) {
        putIntLe(dst, off, v.toInt())
        putIntLe(dst, off + 4, (v ushr 32).toInt())
    }

    private fun putFloatLe(dst: ByteArray, off: Int, v: Float) {
        putIntLe(dst, off, java.lang.Float.floatToRawIntBits(v))
    }

    private fun getIntLe(src: ByteArray, off: Int): Int =
        (src[off].toInt() and 0xFF) or
            ((src[off + 1].toInt() and 0xFF) shl 8) or
            ((src[off + 2].toInt() and 0xFF) shl 16) or
            ((src[off + 3].toInt() and 0xFF) shl 24)

    private fun getLongLe(src: ByteArray, off: Int): Long =
        (getIntLe(src, off).toLong() and 0xFFFF_FFFFL) or
            (getIntLe(src, off + 4).toLong() shl 32)
}
