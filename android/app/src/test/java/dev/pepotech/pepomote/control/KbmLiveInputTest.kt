package dev.pepotech.pepomote.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lógica pura del modo directo en tiempo real y del selector de entrada en Teclado y ratón. */
class KbmLiveInputTest {

    @Test
    fun modoDeEntradaNormalizaValoresDesconocidosAlClasico() {
        assertEquals(KbmInputMode.ON_SEND, KbmInputMode.normalize(null))
        assertEquals(KbmInputMode.ON_SEND, KbmInputMode.normalize(""))
        assertEquals(KbmInputMode.ON_SEND, KbmInputMode.normalize("raro"))
        assertEquals(KbmInputMode.ON_SEND, KbmInputMode.normalize(KbmInputMode.ON_SEND))
        assertEquals(KbmInputMode.DIRECT, KbmInputMode.normalize(KbmInputMode.DIRECT))
    }

    @Test
    fun escribirCaracterACaracterSinComposicionEnviaAlInstanteYCompacta() {
        val s1 = KbmLiveInput.onEdit("", KbmLiveInput.SENTINEL + "h", composing = false)
        assertEquals("h", s1.send)
        assertEquals(KbmLiveInput.SENTINEL, s1.fieldText)
        assertEquals(1, s1.cursor)
        assertEquals("", s1.sent)
        assertTrue(s1.resetField)

        val s2 = KbmLiveInput.onEdit(s1.sent, KbmLiveInput.SENTINEL + "o", composing = false)
        assertEquals("o", s2.send)
        assertEquals("", s2.sent)
        assertTrue(s2.resetField)
    }

    @Test
    fun retrocesoConCampoVacioBorraElCentinelaYEnviaUnBackspace() {
        val s1 = KbmLiveInput.onEdit("", "", composing = false)
        assertEquals("\b", s1.send)
        assertEquals(KbmLiveInput.SENTINEL, s1.fieldText)
        assertEquals(1, s1.cursor)
        assertEquals("", s1.sent)
        assertTrue(s1.resetField)

        // Pulsaciones repetidas de retroceso siguen funcionando una tras otra
        val s2 = KbmLiveInput.onEdit(s1.sent, "", composing = false)
        assertEquals("\b", s2.send)
        assertTrue(s2.resetField)
    }

    @Test
    fun composicionDeImeYAutocorreccionConAcentoEnvianDiffExacto() {
        var sent = ""
        val recibidos = StringBuilder()

        fun simular(raw: String, composing: Boolean): KbmLiveInput.Step {
            val step = KbmLiveInput.onEdit(sent, raw, composing)
            step.send?.let { recibidos.append(it) }
            sent = step.sent
            return step
        }

        // El usuario escribe «camion» con composición activa (p. ej. Gboard)
        val p1 = simular(KbmLiveInput.SENTINEL + "c", composing = true)
        assertFalse(p1.resetField)
        simular(KbmLiveInput.SENTINEL + "ca", composing = true)
        simular(KbmLiveInput.SENTINEL + "cam", composing = true)
        simular(KbmLiveInput.SENTINEL + "cami", composing = true)
        simular(KbmLiveInput.SENTINEL + "camio", composing = true)
        val p6 = simular(KbmLiveInput.SENTINEL + "camion", composing = true)
        assertEquals("camion", p6.sent)
        assertEquals("camion", recibidos.toString())

        // El IME corrige a «camión » y cierra la composición
        val fin = simular(KbmLiveInput.SENTINEL + "camión ", composing = false)
        assertEquals("\b\bón ", fin.send)
        assertTrue(fin.resetField)
        assertEquals(KbmLiveInput.SENTINEL, fin.fieldText)
        assertEquals("", fin.sent)
    }

    @Test
    fun borrarDuranteComposicionYBorrarTodoConCentinela() {
        val trasBorrarUna = KbmLiveInput.onEdit("hola", KbmLiveInput.SENTINEL + "hol", composing = true)
        assertEquals("\b", trasBorrarUna.send)
        assertEquals("hol", trasBorrarUna.sent)
        assertFalse(trasBorrarUna.resetField)

        // Seleccionar todo + Retroceso (borra también el centinela)
        val trasBorrarTodo = KbmLiveInput.onEdit(trasBorrarUna.sent, "", composing = false)
        assertEquals("\b\b\b", trasBorrarTodo.send)
        assertEquals("", trasBorrarTodo.sent)
        assertTrue(trasBorrarTodo.resetField)
        assertEquals(KbmLiveInput.SENTINEL, trasBorrarTodo.fieldText)
    }

    @Test
    fun pegadoDeVariosCaracteresYAcentosSinPerderNada() {
        // Pegado conservando centinela
        val conCentinela = KbmLiveInput.onEdit("", KbmLiveInput.SENTINEL + "¡Hola, niño! €@", composing = false)
        assertEquals("¡Hola, niño! €@", conCentinela.send)
        assertTrue(conCentinela.resetField)

        // Pegado reemplazando todo el campo (sin centinela)
        val sinCentinela = KbmLiveInput.onEdit("", "texto pegado", composing = false)
        assertEquals("texto pegado", sinCentinela.send)
        assertEquals(KbmLiveInput.SENTINEL, sinCentinela.fieldText)
        assertTrue(sinCentinela.resetField)
    }

    @Test
    fun saltosDeLineaNormalizadosYAccionIntro() {
        val multilinea = KbmLiveInput.onEdit("", KbmLiveInput.SENTINEL + "uno\r\ndos\rtres\n", composing = false)
        assertEquals("uno\ndos\ntres\n", multilinea.send)
        assertTrue(multilinea.resetField)

        val intro = KbmLiveInput.onEnter()
        assertEquals("\n", intro.send)
        assertEquals(KbmLiveInput.SENTINEL, intro.fieldText)
        assertEquals(1, intro.cursor)
        assertEquals("", intro.sent)
        assertTrue(intro.resetField)
    }

    @Test
    fun emojisNoPartenParesSustitutosYCuentaUnBorradoPorEmoji() {
        // Cambiar un emoji por otro con mismo sustituto alto (U+D83D)
        assertEquals("\b😁", KbmLiveInput.diff("😀", "😁"))

        // Borrar un emoji tras texto: exactamente 1 borrado, no 2
        assertEquals("\b", KbmLiveInput.diff("a😀", "a"))

        // Borrar todo («a😀») incluyendo centinela: 2 borrados (1 por 'a', 1 por '😀')
        val todo = KbmLiveInput.onEdit("a😀", "", composing = false)
        assertEquals("\b\b", todo.send)
    }

    @Test
    fun escribirAntesDelCentinelaEnviaLaLetraYRecolocaElCursor() {
        val step = KbmLiveInput.onEdit("", "z" + KbmLiveInput.SENTINEL, composing = false)
        assertEquals("z", step.send)
        assertEquals(KbmLiveInput.SENTINEL, step.fieldText)
        assertEquals(1, step.cursor)
        assertTrue(step.resetField)
    }

    @Test
    fun sinCambiosDeTextoNoEnviaNadaPeroCompactaAlTerminarComposicion() {
        // Solo cambia el cursor o el rango de composición sin cambiar el texto
        val sinCambio = KbmLiveInput.onEdit("hola", KbmLiveInput.SENTINEL + "hola", composing = true)
        assertNull(sinCambio.send)
        assertFalse(sinCambio.resetField)
        assertEquals("hola", sinCambio.sent)

        // El IME confirma la palabra tal cual
        val confirmado = KbmLiveInput.onEdit("hola", KbmLiveInput.SENTINEL + "hola", composing = false)
        assertNull(confirmado.send)
        assertTrue(confirmado.resetField)
        assertEquals("", confirmado.sent)
        assertEquals(KbmLiveInput.SENTINEL, confirmado.fieldText)
    }
}
