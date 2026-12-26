package dev.pepotech.pepomote.control

/**
 * Perfiles Bluetooth HID separados para evitar que hosts estrictos (tablets
 * Android con ZUI/MIUI/HyperOS, iPadOS o Windows) confundan un teclado y ratón
 * con un mando de juegos o descarten el dispositivo durante la enumeración.
 */
enum class BtHidProfile(
    val visibleName: String,
    val sdpName: String,
    val sdpDescription: String,
    val subclass: Byte
) {
    /** Teclado + ratón + multimedia puros (sin gamepad en el descriptor). */
    KBM(
        visibleName = "RevolutionMote+ Teclado",
        sdpName = "RevolutionMote+ Keyboard & Mouse",
        sdpDescription = "Bluetooth Keyboard & Mouse",
        subclass = 0xC0.toByte() // BluetoothHidDevice.SUBCLASS1_COMBO
    ),

    /** Mando de juego con teclado, ratón y multimedia para perfiles mixtos. */
    GAMEPAD(
        visibleName = "RevolutionMote+ Mando",
        sdpName = "RevolutionMote+ Gamepad",
        sdpDescription = "Bluetooth Gamepad",
        subclass = 0x08.toByte() // BluetoothHidDevice.SUBCLASS2_GAMEPAD
    )
}

/**
 * Especificación pura de descriptores, protocolos (Report/Boot) y respuestas a
 * peticiones `GET_REPORT` / `SET_REPORT` del host Bluetooth HID.
 *
 * Separada de `android.bluetooth.BluetoothHidDevice` para poder probar cada
 * caso en JVM sin hardware.
 */
object BtHidSpec {
    const val ID_KEYBOARD = 1
    const val ID_MOUSE = 2
    const val ID_CONSUMER = 3
    const val ID_GAMEPAD = 4

    // Constantes equivalentes a BluetoothHidDevice.PROTOCOL_* y REPORT_TYPE_*
    const val PROTOCOL_BOOT_MODE: Byte = 0x00
    const val PROTOCOL_REPORT_MODE: Byte = 0x01

    const val REPORT_TYPE_INPUT: Byte = 0x01
    const val REPORT_TYPE_OUTPUT: Byte = 0x02
    const val REPORT_TYPE_FEATURE: Byte = 0x03

    // Códigos de handshake equivalentes a BluetoothHidDevice.ERROR_RSP_*
    const val HANDSHAKE_SUCCESS: Byte = 0x00
    const val HANDSHAKE_INVALID_RPT_ID: Byte = 0x02
    const val HANDSHAKE_UNSUPPORTED_REQ: Byte = 0x03
    const val HANDSHAKE_INVALID_PARAM: Byte = 0x04

    val EMPTY_KEYBOARD = ByteArray(8)
    val EMPTY_MOUSE = ByteArray(4)
    val EMPTY_CONSUMER = ByteArray(1)

    /** Descriptor estándar USB HID 1.11 para teclado (ID 1) con informe de salida de LEDs. */
    private val KEYBOARD_COLLECTION = byteArrayOf(
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x06,             // Usage (Keyboard)
        0xA1.toByte(), 0x01,    // Collection (Application)
        0x85.toByte(), ID_KEYBOARD.toByte(), // Report ID (1)
        // Modificadores (8 bits)
        0x05, 0x07,             // Usage Page (Key Codes)
        0x19, 0xE0.toByte(),    // Usage Minimum (224)
        0x29, 0xE7.toByte(),    // Usage Maximum (231)
        0x15, 0x00,             // Logical Minimum (0)
        0x25, 0x01,             // Logical Maximum (1)
        0x75, 0x01,             // Report Size (1)
        0x95.toByte(), 0x08,    // Report Count (8)
        0x81.toByte(), 0x02,    // Input (Data, Variable, Absolute)
        // Byte reservado
        0x95.toByte(), 0x01,    // Report Count (1)
        0x75, 0x08,             // Report Size (8)
        0x81.toByte(), 0x01,    // Input (Constant)
        // LEDs de estado (Num/Caps/Scroll/Compose/Kana): muchos hosts envían
        // SET_REPORT Output al conectar el teclado y desconectan si no existe
        0x95.toByte(), 0x05,    // Report Count (5)
        0x75, 0x01,             // Report Size (1)
        0x05, 0x08,             // Usage Page (LEDs)
        0x19, 0x01,             // Usage Minimum (1)
        0x29, 0x05,             // Usage Maximum (5)
        0x91.toByte(), 0x02,    // Output (Data, Variable, Absolute)
        0x95.toByte(), 0x01,    // Report Count (1)
        0x75, 0x03,             // Report Size (3)
        0x91.toByte(), 0x01,    // Output (Constant)
        // 6 teclas simultáneas
        0x95.toByte(), 0x06,    // Report Count (6)
        0x75, 0x08,             // Report Size (8)
        0x15, 0x00,             // Logical Minimum (0)
        0x25, 0x65,             // Logical Maximum (101)
        0x05, 0x07,             // Usage Page (Key Codes)
        0x19, 0x00,             // Usage Minimum (0)
        0x29, 0x65,             // Usage Maximum (101)
        0x81.toByte(), 0x00,    // Input (Data, Array)
        0xC0.toByte()           // End Collection
    )

    /** Descriptor de ratón relativo de 3 botones + rueda (ID 2). */
    private val MOUSE_COLLECTION = byteArrayOf(
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x02,             // Usage (Mouse)
        0xA1.toByte(), 0x01,    // Collection (Application)
        0x85.toByte(), ID_MOUSE.toByte(), // Report ID (2)
        0x09, 0x01,             // Usage (Pointer)
        0xA1.toByte(), 0x00,    // Collection (Physical)
        0x05, 0x09,             // Usage Page (Buttons)
        0x19, 0x01,             // Usage Minimum (1)
        0x29, 0x03,             // Usage Maximum (3)
        0x15, 0x00,             // Logical Minimum (0)
        0x25, 0x01,             // Logical Maximum (1)
        0x95.toByte(), 0x03,    // Report Count (3)
        0x75, 0x01,             // Report Size (1)
        0x81.toByte(), 0x02,    // Input (Data, Variable, Absolute)
        0x95.toByte(), 0x01,    // Report Count (1)
        0x75, 0x05,             // Report Size (5)
        0x81.toByte(), 0x01,    // Input (Constant)
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x30,             // Usage (X)
        0x09, 0x31,             // Usage (Y)
        0x09, 0x38,             // Usage (Wheel)
        0x15, 0x81.toByte(),    // Logical Minimum (-127)
        0x25, 0x7F,             // Logical Maximum (127)
        0x75, 0x08,             // Report Size (8)
        0x95.toByte(), 0x03,    // Report Count (3)
        0x81.toByte(), 0x06,    // Input (Data, Variable, Relative)
        0xC0.toByte(),          // End Collection (Physical)
        0xC0.toByte()           // End Collection (Application)
    )

    /** Descriptor multimedia de página Consumer (ID 3). */
    private val CONSUMER_COLLECTION = byteArrayOf(
        0x05, 0x0C,             // Usage Page (Consumer)
        0x09, 0x01,             // Usage (Consumer Control)
        0xA1.toByte(), 0x01,    // Collection (Application)
        0x85.toByte(), ID_CONSUMER.toByte(), // Report ID (3)
        0x15, 0x00,             // Logical Minimum (0)
        0x25, 0x01,             // Logical Maximum (1)
        0x75, 0x01,             // Report Size (1)
        0x95.toByte(), 0x06,    // Report Count (6)
        0x09, 0xCD.toByte(),    // Play / Pause
        0x09, 0xB5.toByte(),    // Scan Next Track
        0x09, 0xB6.toByte(),    // Scan Previous Track
        0x09, 0xE2.toByte(),    // Mute
        0x09, 0xE9.toByte(),    // Volume Increment
        0x09, 0xEA.toByte(),    // Volume Decrement
        0x81.toByte(), 0x02,    // Input (Data, Variable, Absolute)
        0x95.toByte(), 0x02,    // Report Count (2)
        0x81.toByte(), 0x01,    // Input (Constant)
        0xC0.toByte()           // End Collection
    )

    /** Descriptor de mando de juego: 16 botones, cruceta (hat) y 4 ejes (ID 4). */
    private val GAMEPAD_COLLECTION = byteArrayOf(
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x05,             // Usage (Game Pad)
        0xA1.toByte(), 0x01,    // Collection (Application)
        0x85.toByte(), ID_GAMEPAD.toByte(), // Report ID (4)
        0x05, 0x09,             // Usage Page (Buttons)
        0x19, 0x01,             // Usage Minimum (1)
        0x29, 0x10,             // Usage Maximum (16)
        0x15, 0x00,             // Logical Minimum (0)
        0x25, 0x01,             // Logical Maximum (1)
        0x75, 0x01,             // Report Size (1)
        0x95.toByte(), 0x10,    // Report Count (16)
        0x81.toByte(), 0x02,    // Input (Data, Variable, Absolute)
        0x05, 0x01,             // Usage Page (Generic Desktop)
        0x09, 0x39,             // Usage (Hat Switch)
        0x15, 0x00,             // Logical Minimum (0)
        0x25, 0x07,             // Logical Maximum (7)
        0x35, 0x00,             // Physical Minimum (0)
        0x46, 0x3B, 0x01,       // Physical Maximum (315)
        0x65, 0x14,             // Unit (Degrees)
        0x75, 0x04,             // Report Size (4)
        0x95.toByte(), 0x01,    // Report Count (1)
        0x81.toByte(), 0x42,    // Input (Data, Variable, Absolute, Null State)
        0x65, 0x00,             // Unit (None)
        0x75, 0x04,             // Report Size (4)
        0x95.toByte(), 0x01,    // Report Count (1)
        0x81.toByte(), 0x01,    // Input (Constant)
        0x09, 0x30, 0x09, 0x31, 0x09, 0x32, 0x09, 0x35, // X, Y, Z, Rz
        0x15, 0x00, 0x26, 0xFF.toByte(), 0x00,
        0x35, 0x00, 0x46, 0xFF.toByte(), 0x00,
        0x75, 0x08, 0x95.toByte(), 0x04, 0x81.toByte(), 0x02,
        0xC0.toByte()           // End Collection
    )

    private val KBM_DESCRIPTOR = KEYBOARD_COLLECTION + MOUSE_COLLECTION + CONSUMER_COLLECTION
    private val GAMEPAD_DESCRIPTOR = KBM_DESCRIPTOR + GAMEPAD_COLLECTION

    fun descriptor(profile: BtHidProfile): ByteArray = when (profile) {
        BtHidProfile.KBM -> KBM_DESCRIPTOR.copyOf()
        BtHidProfile.GAMEPAD -> GAMEPAD_DESCRIPTOR.copyOf()
    }

    fun supportsReportId(profile: BtHidProfile, reportId: Int): Boolean = when (reportId) {
        ID_KEYBOARD, ID_MOUSE, ID_CONSUMER -> true
        ID_GAMEPAD -> profile == BtHidProfile.GAMEPAD
        else -> false
    }

    /**
     * Adapta un informe interno al formato exigido por el protocolo negociado
     * con el host ([PROTOCOL_REPORT_MODE] o [PROTOCOL_BOOT_MODE]).
     *
     * En modo Boot, los informes de teclado y ratón salen sin Report ID (id = 0)
     * y el ratón usa 3 bytes (botones, dx, dy); Consumer y Gamepad no existen
     * en Boot Protocol y se omiten.
     */
    fun wireReport(
        profile: BtHidProfile,
        protocolMode: Byte,
        reportId: Int,
        payload: ByteArray
    ): Pair<Int, ByteArray>? {
        if (!supportsReportId(profile, reportId)) return null
        if (protocolMode != PROTOCOL_BOOT_MODE) return reportId to payload
        return when (reportId) {
            ID_KEYBOARD -> 0 to if (payload.size == 8) payload else payload.copyOf(8)
            ID_MOUSE -> 0 to payload.copyOf(3)
            else -> null
        }
    }

    /**
     * Construye la respuesta a `onGetReport` del host. Devuelve `null` si el
     * tipo o el ID no existen (el llamador debe contestar con `reportError`).
     */
    fun replyForGetReport(
        profile: BtHidProfile,
        protocolMode: Byte,
        type: Byte,
        id: Int,
        lastKeyboard: ByteArray,
        lastMouse: ByteArray,
        lastConsumer: ByteArray,
        lastGamepad: ByteArray,
        ledState: Byte
    ): ByteArray? = when (type) {
        REPORT_TYPE_OUTPUT -> if (id == ID_KEYBOARD || id == 0) byteArrayOf(ledState) else null
        REPORT_TYPE_INPUT -> when {
            protocolMode == PROTOCOL_BOOT_MODE && id == 0 -> lastKeyboard.copyOf(8)
            id == ID_KEYBOARD || id == 0 -> lastKeyboard.copyOf(8)
            id == ID_MOUSE -> if (protocolMode == PROTOCOL_BOOT_MODE) lastMouse.copyOf(3) else lastMouse.copyOf(4)
            id == ID_CONSUMER -> lastConsumer.copyOf(1)
            id == ID_GAMEPAD && profile == BtHidProfile.GAMEPAD -> lastGamepad.copyOf(BtPadReport.NEUTRAL.size)
            else -> null
        }
        else -> null
    }

    data class SetReportResult(val handshake: Byte, val ledState: Byte? = null)

    /**
     * Procesa `onSetReport` del host y devuelve el handshake que hay que
     * contestar inmediatamente (especialmente para el informe Output de LEDs
     * del teclado).
     */
    fun handleSetReport(type: Byte, id: Int, data: ByteArray?): SetReportResult = when {
        type == REPORT_TYPE_OUTPUT && (id == ID_KEYBOARD || id == 0) -> {
            if (data == null || data.isEmpty()) SetReportResult(HANDSHAKE_INVALID_PARAM)
            else SetReportResult(HANDSHAKE_SUCCESS, data[0])
        }
        type == REPORT_TYPE_OUTPUT -> SetReportResult(HANDSHAKE_INVALID_RPT_ID)
        else -> SetReportResult(HANDSHAKE_UNSUPPORTED_REQ)
    }
}
