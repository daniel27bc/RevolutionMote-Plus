package dev.pepotech.pepomote.ui.screens

import dev.pepotech.pepomote.ui.components.UiScale
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comprueba que el Joy-Con vertical cabe sin solapes ni cortes en móviles compactos y tablets. */
class JoyConMetricsTest {

    @Test
    fun `en movil compacto bajo cabe todo el cuerpo sin cortar el gatillo`() {
        val m = JoyConMetrics(360f, 560f, UiScale.remote(360f, 560f))
        assertTrue("bodyMinHeight=${m.bodyMinHeight} debe caber en availH=${m.availH}", m.bodyMinHeight <= m.availH)
        assertTrue(m.triggerH >= 46f)
        assertTrue(m.stickSize >= 104f)
    }

    @Test
    fun `en pantalla muy estrecha de 320dp los hombros SL L SR caben en una fila`() {
        val m = JoyConMetrics(320f, 580f, UiScale.remote(320f, 580f))
        val shouldersRow = m.sideShoulderW * 2f + m.centerShoulderW + 16f
        assertTrue("fila de hombros=$shouldersRow debe caber en innerW=${m.innerW}", shouldersRow <= m.innerW + 0.5f)
        assertTrue("diamante horizontal=${m.btnSize * 2.85f} debe caber en innerW=${m.innerW}", m.btnSize * 2.85f <= m.innerW + 0.5f)
    }

    @Test
    fun `en movil estandar y tablet escala limpiamente sin desbordar`() {
        for ((w, h) in listOf(390f to 780f, 412f to 890f, 800f to 1200f)) {
            val grow = UiScale.remote(w, h)
            val m = JoyConMetrics(w, h, grow)
            assertTrue("($w x $h) bodyMinHeight=${m.bodyMinHeight} > availH=${m.availH}", m.bodyMinHeight <= m.availH)
            assertTrue("($w x $h) scale=${m.scale} <= grow=$grow", m.scale <= grow + 0.001f)
        }
    }
}
