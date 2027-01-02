package dev.pepotech.pepomote.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas puras de la lógica del Modo B (PIN de un solo uso y bloqueo por intentos). */
class ReverseHostTest {

    @Test
    fun pinGeneradoTieneCuatroDigitos() {
        repeat(20) {
            val pin = ReversePin.generate()
            assertTrue("PIN inválido: $pin", ReversePin.isValidFormat(pin))
        }
    }

    @Test
    fun puertaDePinAceptaUnaSolaVezYRechazaIncorrectos() {
        val gate = ReversePin.PinGate("4829", maxAttempts = 3)
        assertEquals(ReversePin.AuthResult.BadPin, gate.verify("0000"))
        assertEquals(ReversePin.AuthResult.BadPin, gate.verify("abcd"))
        assertEquals(ReversePin.AuthResult.Accepted, gate.verify(" 4829 "))
        // Tras consumirse no vuelve a aceptar ni siquiera el PIN bueno
        assertEquals(ReversePin.AuthResult.LockedOut, gate.verify("4829"))
    }

    @Test
    fun puertaDePinBloqueaTrasDemasiadosFallos() {
        val gate = ReversePin.PinGate("1234", maxAttempts = 3)
        assertEquals(ReversePin.AuthResult.BadPin, gate.verify("1111"))
        assertEquals(ReversePin.AuthResult.BadPin, gate.verify("2222"))
        assertEquals(ReversePin.AuthResult.LockedOut, gate.verify("3333"))
        assertEquals(ReversePin.AuthResult.LockedOut, gate.verify("1234"))
    }

    @Test
    fun formatoDePinSoloCuatroDigitosAscii() {
        assertTrue(ReversePin.isValidFormat("0000"))
        assertTrue(ReversePin.isValidFormat("9876"))
        assertFalse(ReversePin.isValidFormat("123"))
        assertFalse(ReversePin.isValidFormat("12345"))
        assertFalse(ReversePin.isValidFormat("12a4"))
    }
}
