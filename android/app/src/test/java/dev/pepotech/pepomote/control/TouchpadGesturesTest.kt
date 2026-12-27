package dev.pepotech.pepomote.control

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadGesturesTest {
    @Test
    fun pellizcoLentoBloqueaEnZoomSinDispararRueda() {
        val tracker = TwoFingerTracker()
        // Primer contacto: fija la distancia inicial
        val s0 = tracker.update(spanDp = 60f, dyPx = 0f, density = 2f, allowZoom = true)
        assertEquals(TwoFingerTracker.Mode.UNDECIDED, s0.mode)
        assertEquals(0, s0.wheelUnits)
        assertEquals(0, s0.zoomUnits)

        // Pellizco lento en pasos pequeños de 3 dp (antes se perdía en la rama de rueda)
        var totalWheel = 0
        var totalZoom = 0
        var totalTravel = 0f
        var span = 60f
        repeat(6) {
            span += 3f
            val step = tracker.update(spanDp = span, dyPx = 0.5f, density = 2f, allowZoom = true)
            totalWheel += step.wheelUnits
            totalZoom += step.zoomUnits
            totalTravel += step.travelDp
        }
        assertEquals(TwoFingerTracker.Mode.ZOOM, tracker.mode)
        assertEquals("Un pellizco no debe disparar la rueda", 0, totalWheel)
        assertTrue("Debe emitir al menos un paso de zoom positivo", totalZoom >= 120)
        assertTrue("El recorrido debe contar el pellizco para no disparar clic derecho", totalTravel >= 15f)
    }

    @Test
    fun desplazamientoConDosDedosBloqueaEnRuedaSinDispararZoom() {
        val tracker = TwoFingerTracker()
        tracker.update(spanDp = 70f, dyPx = 0f, density = 2f, allowZoom = true)
        var totalWheel = 0
        var totalZoom = 0
        repeat(5) {
            val step = tracker.update(spanDp = 70.5f, dyPx = 8f, density = 2f, allowZoom = true)
            totalWheel += step.wheelUnits
            totalZoom += step.zoomUnits
        }
        assertEquals(TwoFingerTracker.Mode.SCROLL, tracker.mode)
        assertEquals("El scroll no debe disparar zoom por leve variación de distancia", 0, totalZoom)
        assertTrue("Deslizar abajo genera rueda negativa", totalWheel < 0)
    }

    @Test
    fun desplazamientoHorizontalConDosDedosBloqueaEnScrollYEmiteWheelH() {
        val tracker = TwoFingerTracker()
        tracker.update(spanDp = 70f, dyPx = 0f, density = 2f, allowZoom = true, dxPx = 0f)
        var totalWheelH = 0
        var totalZoom = 0
        repeat(5) {
            val step = tracker.update(spanDp = 70.5f, dyPx = 0.5f, density = 2f, allowZoom = true, dxPx = 10f)
            totalWheelH += step.wheelHUnits
            totalZoom += step.zoomUnits
        }
        assertEquals(TwoFingerTracker.Mode.SCROLL, tracker.mode)
        assertEquals("El deslizamiento horizontal no debe disparar zoom", 0, totalZoom)
        assertTrue("Deslizar a la derecha genera wheelH positivo", totalWheelH > 0)
    }

    @Test
    fun conGestosDesactivadosSoloEmiteRueda() {
        val tracker = TwoFingerTracker()
        tracker.update(spanDp = 50f, dyPx = 0f, density = 2f, allowZoom = false)
        val step = tracker.update(spanDp = 90f, dyPx = 10f, density = 2f, allowZoom = false)
        assertEquals(TwoFingerTracker.Mode.SCROLL, step.mode)
        assertEquals(0, step.zoomUnits)
        assertEquals(-40, step.wheelUnits)
    }

    @Test
    fun resetVuelveAIndeciso() {
        val tracker = TwoFingerTracker()
        tracker.update(spanDp = 50f, dyPx = 0f, density = 2f, allowZoom = true)
        tracker.update(spanDp = 75f, dyPx = 0f, density = 2f, allowZoom = true)
        assertEquals(TwoFingerTracker.Mode.ZOOM, tracker.mode)
        tracker.reset()
        assertEquals(TwoFingerTracker.Mode.UNDECIDED, tracker.mode)
    }

    @Test
    fun tresDedosCambiaVentanasOEscritoriosSegunPreferencia() {
        assertNull(MultiFingerSwipeClassifier.classify(3, 20f, 5f, 45f))
        assertEquals(
            TouchpadAction.NEXT_WINDOW,
            MultiFingerSwipeClassifier.classify(3, 50f, 5f, 45f, ThreeFingerSwipeMode.WINDOWS)
        )
        assertEquals(
            TouchpadAction.PREV_WINDOW,
            MultiFingerSwipeClassifier.classify(3, -50f, 5f, 45f, ThreeFingerSwipeMode.WINDOWS)
        )
        assertEquals(
            TouchpadAction.NEXT_DESKTOP,
            MultiFingerSwipeClassifier.classify(3, 50f, 5f, 45f, ThreeFingerSwipeMode.DESKTOPS)
        )
        assertEquals(
            TouchpadAction.PREV_DESKTOP,
            MultiFingerSwipeClassifier.classify(3, -50f, 5f, 45f, ThreeFingerSwipeMode.DESKTOPS)
        )
        assertEquals(
            TouchpadAction.TASK_VIEW,
            MultiFingerSwipeClassifier.classify(3, 5f, -60f, 45f, ThreeFingerSwipeMode.DESKTOPS)
        )
        assertEquals(
            TouchpadAction.SHOW_DESKTOP,
            MultiFingerSwipeClassifier.classify(3, 5f, 60f, 45f, ThreeFingerSwipeMode.WINDOWS)
        )
    }

    @Test
    fun cuatroDedosSiempreCambiaEscritoriosVirtuales() {
        assertEquals(
            TouchpadAction.NEXT_DESKTOP,
            MultiFingerSwipeClassifier.classify(4, 55f, 4f, 45f, ThreeFingerSwipeMode.WINDOWS)
        )
        assertEquals(
            TouchpadAction.PREV_DESKTOP,
            MultiFingerSwipeClassifier.classify(4, -55f, 4f, 45f, ThreeFingerSwipeMode.WINDOWS)
        )
    }

    @Test
    fun combinacionesDeTeclasCorrectasParaCadaAccion() {
        assertArrayEquals(arrayOf("MetaLeft", "Tab"), TouchpadAction.TASK_VIEW.keys())
        assertArrayEquals(arrayOf("MetaLeft", "KeyD"), TouchpadAction.SHOW_DESKTOP.keys())
        assertArrayEquals(arrayOf("AltLeft", "Tab"), TouchpadAction.NEXT_WINDOW.keys())
        assertArrayEquals(arrayOf("AltLeft", "ShiftLeft", "Tab"), TouchpadAction.PREV_WINDOW.keys())
        assertArrayEquals(arrayOf("MetaLeft", "ControlLeft", "ArrowRight"), TouchpadAction.NEXT_DESKTOP.keys())
        assertArrayEquals(arrayOf("MetaLeft", "ControlLeft", "ArrowLeft"), TouchpadAction.PREV_DESKTOP.keys())
    }

    @Test
    fun normalizacionDeModoTresDedos() {
        assertEquals(ThreeFingerSwipeMode.WINDOWS, ThreeFingerSwipeMode.normalize(null))
        assertEquals(ThreeFingerSwipeMode.WINDOWS, ThreeFingerSwipeMode.normalize("desconocido"))
        assertEquals(ThreeFingerSwipeMode.DESKTOPS, ThreeFingerSwipeMode.normalize("desktops"))
    }

    @Test
    fun modoTactilDirectoEInversionDeScroll() {
        val direct = DirectTouchScroll()
        val s1 = direct.update(dxPx = 5.5f, dyPx = 10.5f, invert = false)
        assertEquals(-40, s1.wheelUnits)
        assertEquals(20, s1.wheelHUnits)

        val s2 = direct.update(dxPx = 0.5f, dyPx = 0.5f, invert = false)
        assertEquals(-4, s2.wheelUnits)
        assertEquals(4, s2.wheelHUnits)

        direct.reset()
        val inverted = direct.update(dxPx = 5f, dyPx = 10f, invert = true)
        assertEquals(40, inverted.wheelUnits)
        assertEquals(-20, inverted.wheelHUnits)
        assertEquals(-120, DirectTouchScroll.applyInvert(120, invert = true))
        assertEquals(120, DirectTouchScroll.applyInvert(120, invert = false))
    }
}
