package dev.pepotech.pepomote.control

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BtHidSpecTest {
    @Test fun perfilKbmNoIncluyeGamepadYDeclaraSalidaDeLeds() {
        val kbm = BtHidSpec.descriptor(BtHidProfile.KBM)
        val pad = BtHidSpec.descriptor(BtHidProfile.GAMEPAD)

        assertTrue("El descriptor de mando debe ser más largo que el de teclado y ratón", pad.size > kbm.size)
        assertTrue(BtHidSpec.supportsReportId(BtHidProfile.KBM, BtHidSpec.ID_KEYBOARD))
        assertTrue(BtHidSpec.supportsReportId(BtHidProfile.KBM, BtHidSpec.ID_MOUSE))
        assertTrue(BtHidSpec.supportsReportId(BtHidProfile.KBM, BtHidSpec.ID_CONSUMER))
        assertFalse("KBM no debe declarar informe de gamepad", BtHidSpec.supportsReportId(BtHidProfile.KBM, BtHidSpec.ID_GAMEPAD))
        assertTrue(BtHidSpec.supportsReportId(BtHidProfile.GAMEPAD, BtHidSpec.ID_GAMEPAD))

        // Comprueba la secuencia Usage Page (LEDs): 0x05, 0x08 y Output (0x91, 0x02)
        assertTrue("El teclado debe incluir página LEDs (0x05, 0x08)", containsSequence(kbm, 0x05, 0x08))
        assertTrue("El teclado debe declarar informe Output de LEDs (0x91, 0x02)", containsSequence(kbm, 0x91, 0x02))
        // KBM no debe contener Report ID 4 (0x85, 0x04)
        assertFalse("KBM no debe contener Report ID 4", containsSequence(kbm, 0x85, 0x04))
        assertTrue("GAMEPAD debe contener Report ID 4", containsSequence(pad, 0x85, 0x04))
    }

    @Test fun wireReportAdaptaBootProtocolYReportProtocol() {
        val kb = byteArrayOf(0x02, 0x00, 0x04, 0, 0, 0, 0, 0)
        val mouse = byteArrayOf(0x01, 10, -5, 2)
        val consumer = byteArrayOf(0x01)
        val pad = BtPadReport.NEUTRAL

        // Report Protocol: mantiene ID y carga útil intactos
        val rKb = BtHidSpec.wireReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.ID_KEYBOARD, kb)
        assertEquals(BtHidSpec.ID_KEYBOARD, rKb?.first)
        assertArrayEquals(kb, rKb?.second)

        val rMouse = BtHidSpec.wireReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.ID_MOUSE, mouse)
        assertEquals(BtHidSpec.ID_MOUSE, rMouse?.first)
        assertArrayEquals(mouse, rMouse?.second)

        // KBM descarta informes de mando
        assertNull(BtHidSpec.wireReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.ID_GAMEPAD, pad))

        // Boot Protocol: teclado va en ID 0 con 8 bytes; ratón en ID 0 con 3 bytes (sin rueda); consumer/gamepad se omiten
        val bKb = BtHidSpec.wireReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_BOOT_MODE, BtHidSpec.ID_KEYBOARD, kb)
        assertEquals(0, bKb?.first)
        assertArrayEquals(kb, bKb?.second)

        val bMouse = BtHidSpec.wireReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_BOOT_MODE, BtHidSpec.ID_MOUSE, mouse)
        assertEquals(0, bMouse?.first)
        assertArrayEquals(byteArrayOf(0x01, 10, -5), bMouse?.second)

        assertNull(BtHidSpec.wireReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_BOOT_MODE, BtHidSpec.ID_CONSUMER, consumer))
        assertNull(BtHidSpec.wireReport(BtHidProfile.GAMEPAD, BtHidSpec.PROTOCOL_BOOT_MODE, BtHidSpec.ID_GAMEPAD, pad))
    }

    @Test fun getReportRespondeCorrectamenteAInputYOutput() {
        val kb = byteArrayOf(0, 0, 0x04, 0, 0, 0, 0, 0)
        val mouse = byteArrayOf(1, 0, 0, 0)
        val consumer = byteArrayOf(0x10)
        val pad = BtPadReport.build(ButtonState.A, 0, 0, 0, 0)

        assertArrayEquals(
            kb,
            BtHidSpec.replyForGetReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.REPORT_TYPE_INPUT, BtHidSpec.ID_KEYBOARD, kb, mouse, consumer, pad, 0x02)
        )
        assertArrayEquals(
            mouse,
            BtHidSpec.replyForGetReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.REPORT_TYPE_INPUT, BtHidSpec.ID_MOUSE, kb, mouse, consumer, pad, 0x02)
        )
        assertArrayEquals(
            byteArrayOf(0x02),
            BtHidSpec.replyForGetReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.REPORT_TYPE_OUTPUT, BtHidSpec.ID_KEYBOARD, kb, mouse, consumer, pad, 0x02)
        )
        // KBM no responde al informe 4 (mando); GAMEPAD sí
        assertNull(
            BtHidSpec.replyForGetReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.REPORT_TYPE_INPUT, BtHidSpec.ID_GAMEPAD, kb, mouse, consumer, pad, 0)
        )
        assertArrayEquals(
            pad,
            BtHidSpec.replyForGetReport(BtHidProfile.GAMEPAD, BtHidSpec.PROTOCOL_REPORT_MODE, BtHidSpec.REPORT_TYPE_INPUT, BtHidSpec.ID_GAMEPAD, kb, mouse, consumer, pad, 0)
        )
        // Boot protocol con ID 0 devuelve teclado de 8 bytes
        val bootReply = BtHidSpec.replyForGetReport(BtHidProfile.KBM, BtHidSpec.PROTOCOL_BOOT_MODE, BtHidSpec.REPORT_TYPE_INPUT, 0, kb, mouse, consumer, pad, 0)
        assertNotNull(bootReply)
        assertArrayEquals(kb, bootReply)
    }

    @Test fun setReportAceptaLedsDelTecladoYRechazaPeticionesNoSoportadas() {
        val ok = BtHidSpec.handleSetReport(BtHidSpec.REPORT_TYPE_OUTPUT, BtHidSpec.ID_KEYBOARD, byteArrayOf(0x03))
        assertEquals(BtHidSpec.HANDSHAKE_SUCCESS, ok.handshake)
        assertEquals(0x03.toByte(), ok.ledState)

        val bootOk = BtHidSpec.handleSetReport(BtHidSpec.REPORT_TYPE_OUTPUT, 0, byteArrayOf(0x01))
        assertEquals(BtHidSpec.HANDSHAKE_SUCCESS, bootOk.handshake)
        assertEquals(0x01.toByte(), bootOk.ledState)

        val empty = BtHidSpec.handleSetReport(BtHidSpec.REPORT_TYPE_OUTPUT, BtHidSpec.ID_KEYBOARD, byteArrayOf())
        assertEquals(BtHidSpec.HANDSHAKE_INVALID_PARAM, empty.handshake)

        val badId = BtHidSpec.handleSetReport(BtHidSpec.REPORT_TYPE_OUTPUT, BtHidSpec.ID_MOUSE, byteArrayOf(0))
        assertEquals(BtHidSpec.HANDSHAKE_INVALID_RPT_ID, badId.handshake)

        val feature = BtHidSpec.handleSetReport(BtHidSpec.REPORT_TYPE_FEATURE, BtHidSpec.ID_KEYBOARD, byteArrayOf(0))
        assertEquals(BtHidSpec.HANDSHAKE_UNSUPPORTED_REQ, feature.handshake)
    }

    private fun containsSequence(bytes: ByteArray, vararg pattern: Int): Boolean {
        if (pattern.isEmpty() || bytes.size < pattern.size) return false
        outer@ for (i in 0..(bytes.size - pattern.size)) {
            for (j in pattern.indices) {
                if ((bytes[i + j].toInt() and 0xFF) != pattern[j]) continue@outer
            }
            return true
        }
        return false
    }
}
