package dev.pepotech.pepomote.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Pruebas unitarias de la base dinámica («margen de maniobrabilidad») de los sticks. */
class StickFollowTest {

    private val travel = 40f
    private val maxDrift = 22f
    private val eps = 0.01f

    @Test
    fun dentroDelRadioLaBaseNoSeMueve() {
        val follow = StickFollow()
        follow.start(0f, 0f, floating = false)

        val s = follow.update(25f, -10f, travel, maxDrift)
        assertEquals(0f, s.baseX, eps)
        assertEquals(0f, s.baseY, eps)
        assertEquals(25f, s.knobX, eps)
        assertEquals(-10f, s.knobY, eps)
        assertEquals(25f, s.dx, eps)
        assertEquals(-10f, s.dy, eps)
    }

    @Test
    fun alSuperarElBordeLaBaseSigueAlDedoManteniendoSalidaAlMaximo() {
        val follow = StickFollow()
        follow.start(0f, 0f, floating = false)

        // 15 px más allá del borde (40 + 15 = 55), dentro de maxDrift (22)
        val s = follow.update(55f, 0f, travel, maxDrift)
        assertEquals(15f, s.baseX, eps)
        assertEquals(0f, s.baseY, eps)
        assertEquals(travel, s.knobX, eps)
        assertEquals(0f, s.knobY, eps)
        assertEquals(127 to 0, StickMap.map(s.dx, s.dy, travel))
    }

    @Test
    fun alCambiarDeDireccionTrasArrastrarLaRespuestaEsInmediata() {
        val follow = StickFollow()
        follow.start(0f, 0f, floating = false)

        // Empuja 15 px más allá del borde derecho: la base se desplaza a +15
        follow.update(55f, 0f, travel, maxDrift)
        // Retrocede apenas 4 px hacia la izquierda (51 px): ya baja del 100 %
        val vuelta = follow.update(51f, 0f, travel, maxDrift)
        assertEquals(15f, vuelta.baseX, eps)
        assertEquals(36f, vuelta.dx, eps)
        val (x, y) = StickMap.map(vuelta.dx, vuelta.dy, travel)
        assertTrue("al volver debe bajar de inmediato del tope, fue $x", x in 105..120)
        assertEquals(0, y)
    }

    @Test
    fun elArrastreDeLaBaseSeAcotaAMaxDriftSinPerderSaturacion() {
        val follow = StickFollow()
        follow.start(0f, 0f, floating = false)

        // Dedo muy lejos en diagonal (3-4-5): 300, -400
        val s = follow.update(300f, -400f, travel, maxDrift)
        val baseDist = hypot(s.baseX, s.baseY)
        assertEquals(maxDrift, baseDist, eps)
        assertEquals(travel, hypot(s.knobX, s.knobY), eps)
        // Sigue saturado al 100 % en la dirección (0.6, 0.8)
        val (x, y) = StickMap.map(s.dx, s.dy, travel)
        assertTrue("salida saturada esperada cerca de (76, 102), fue ($x, $y)", x in 75..77 && y in 101..103)
    }

    @Test
    fun girarAlrededorDelTopeNuncaPierdeElCienPorCien() {
        val follow = StickFollow()
        follow.start(0f, 0f, floating = false)

        // Arrastre circular continuo muy fuera del borde (radio 90 > travel + maxDrift)
        for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians(deg.toDouble())
            val fx = (90.0 * kotlin.math.cos(rad)).toFloat()
            val fy = (90.0 * kotlin.math.sin(rad)).toFloat()
            val s = follow.update(fx, fy, travel, maxDrift)
            assertTrue("la base no debe pasar de maxDrift", hypot(s.baseX, s.baseY) <= maxDrift + eps)
            assertTrue("el dedo debe seguir al menos a distancia travel", hypot(s.dx, s.dy) >= travel - eps)
            assertEquals(travel, hypot(s.knobX, s.knobY), eps)
        }
    }

    @Test
    fun alSoltarLaBaseVuelveAlCentroDeReposo() {
        val follow = StickFollow()
        follow.start(0f, 0f, floating = false)
        follow.update(80f, -60f, travel, maxDrift)
        assertTrue(hypot(follow.baseX, follow.baseY) > 0f)

        follow.reset()
        assertEquals(0f, follow.baseX, eps)
        assertEquals(0f, follow.baseY, eps)
    }

    @Test
    fun modoFlotanteArrancaEnElPulgarYTambienSigueAlSuperarElBorde() {
        val follow = StickFollow()
        val floatMaxDrift = StickFollow.maxDrift(sizePx = 120f, basePx = 81.6f, travel = 22f)
        follow.start(10f, -5f, floating = true)

        // En el punto de apoyo la salida es 0
        val inicio = follow.update(10f, -5f, travel = 22f, maxDrift = floatMaxDrift)
        assertEquals(10f, inicio.baseX, eps)
        assertEquals(-5f, inicio.baseY, eps)
        assertEquals(0 to 0, StickMap.map(inicio.dx, inicio.dy, 22f))

        // Empuja 10 px más allá del borde hacia la derecha (10 + 22 + 10 = 42)
        val empuje = follow.update(42f, -5f, travel = 22f, maxDrift = floatMaxDrift)
        assertEquals(20f, empuje.baseX, eps)
        assertEquals(-5f, empuje.baseY, eps)
        assertEquals(127 to 0, StickMap.map(empuje.dx, empuje.dy, 22f))

        // Retrocede 3 px: respuesta inmediata
        val vuelta = follow.update(39f, -5f, travel = 22f, maxDrift = floatMaxDrift)
        assertEquals(19f, vuelta.dx, eps)
        assertTrue(StickMap.map(vuelta.dx, vuelta.dy, 22f).first < 127)
    }

    @Test
    fun modoFlotanteEnElBordeNoDaSaltoBruscoYSeRecogeAlVolver() {
        val follow = StickFollow()
        val floatMaxDrift = 30f
        // Apoya fuera de maxDrift (a 45 px)
        follow.start(45f, 0f, floating = true)

        // Si empuja aún más hacia fuera, la base no se aleja más de 45 ni salta hacia dentro
        val fuera = follow.update(90f, 0f, travel = 22f, maxDrift = floatMaxDrift)
        assertEquals(45f, fuera.baseX, eps)
        assertEquals(127 to 0, StickMap.map(fuera.dx, fuera.dy, 22f))

        // Si arrastra hacia el centro, la base vuelve hacia dentro sin problemas
        val dentro = follow.update(5f, 0f, travel = 22f, maxDrift = floatMaxDrift)
        assertEquals(27f, dentro.baseX, eps)
        assertEquals(-127 to 0, StickMap.map(dentro.dx, dentro.dy, 22f))
    }

    @Test
    fun maxDriftRespetaModoFijoYFlotanteYEntradasNoValidas() {
        assertEquals(0f, StickFollow.maxDrift(0f, 0f, 10f), eps)
        assertEquals(0f, StickFollow.maxDrift(120f, 120f, 0f), eps)

        val fixed = StickFollow.maxDrift(sizePx = 120f, basePx = 120f, travel = 32.4f)
        assertEquals(32.4f * StickFollow.DRIFT_RATIO, fixed, eps)

        val floating = StickFollow.maxDrift(sizePx = 120f, basePx = 81.6f, travel = 22f)
        assertEquals((120f - 81.6f) / 2f + 22f * StickFollow.DRIFT_RATIO, floating, eps)
        assertTrue(floating > fixed)
    }

    @Test
    fun conMaxDriftCeroLaBasePermaneceFija() {
        val follow = StickFollow()
        follow.start(0f, 0f, floating = false)

        val s = follow.update(100f, 0f, travel, maxDrift = 0f)
        assertEquals(0f, s.baseX, eps)
        assertEquals(0f, s.baseY, eps)
        assertEquals(travel, s.knobX, eps)
        assertEquals(127 to 0, StickMap.map(s.dx, s.dy, travel))
    }
}
