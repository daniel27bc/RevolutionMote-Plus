package dev.pepotech.pepomote.server.remote

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteInputLogicTest {
    @Test fun parserKbmDecodificaEventosValidosEIgnoraMalFormados() {
        val raw = JSONArray()
            .put(JSONArray().put("mv").put(12).put(-8))
            .put(JSONArray().put("mv").put(0).put(0))
            .put(JSONArray().put("btn").put(0).put(true))
            .put(JSONArray().put("btn").put(9).put(true))
            .put(JSONArray().put("wh").put(120))
            .put(JSONArray().put("key").put("KeyA").put(true))
            .put(JSONArray().put("ctr"))
            .put(JSONArray().put("rel"))
            .put("basura")

        val events = RemoteKbmParser.parse(raw)
        assertEquals(
            listOf(
                RemoteKbmEvent.Move(12, -8),
                RemoteKbmEvent.Button(0, true),
                RemoteKbmEvent.Wheel(120),
                RemoteKbmEvent.Key("KeyA", true),
                RemoteKbmEvent.Center,
                RemoteKbmEvent.ReleaseAll
            ),
            events
        )
    }

    @Test fun parserTextoSoportaUnicodeRetrocesosEIntroDelModoDirecto() {
        val ops = RemoteTextParser.parse("Hola ñá€\b\b\nMundo\t!")
        assertEquals(
            listOf(
                RemoteTextOp.Commit("Hola ñá€"),
                RemoteTextOp.Backspace(2),
                RemoteTextOp.Enter,
                RemoteTextOp.Commit("Mundo"),
                RemoteTextOp.Tab,
                RemoteTextOp.Commit("!")
            ),
            ops
        )
    }

    @Test fun cursorDistingueToquePulsacionLargaYArrastreContinuo() {
        val engine = RemoteCursorEngine(width = 1000, height = 2000)
        assertEquals(500f, engine.x, 0.01f)
        assertEquals(1000f, engine.y, 0.01f)

        // Toque corto
        assertTrue(engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 100L).isEmpty())
        val tap = engine.handle(RemoteKbmEvent.Button(0, false), nowMs = 180L)
        assertEquals(listOf(RemoteCursorAction.Tap(500f, 1000f)), tap)

        // Pulsación larga (>= 450 ms sin arrastrar)
        engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 500L)
        val longPress = engine.handle(RemoteKbmEvent.Button(0, false), nowMs = 1100L)
        assertEquals(listOf(RemoteCursorAction.LongPress(500f, 1000f)), longPress)

        // Arrastre continuo al superar el umbral
        engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 2000L)
        val moveActions = engine.handle(RemoteKbmEvent.Move(30, 0), nowMs = 2020L)
        assertTrue(moveActions.any { it is RemoteCursorAction.DragStart })
        assertTrue(moveActions.any { it is RemoteCursorAction.DragMove })
        val endActions = engine.handle(RemoteKbmEvent.Button(0, false), nowMs = 2080L)
        assertTrue(endActions.single() is RemoteCursorAction.DragEnd)
    }

    @Test fun ruedaScrollYPellizcoConControlMasRueda() {
        val engine = RemoteCursorEngine(width = 1000, height = 2000)

        // Rueda normal hacia arriba (+120) -> scroll táctil hacia abajo (+dyPx)
        val scroll = engine.handle(RemoteKbmEvent.Wheel(120))
        val s = scroll.single() as RemoteCursorAction.Scroll
        assertEquals(0f, s.dxPx, 0.01f)
        assertTrue(s.dyPx > 0f)

        // Ctrl + rueda (enviado por Kbm.zoom al pellizcar en el touchpad) -> PinchZoom
        engine.setCtrlHeld(true)
        val zoomIn = engine.handle(RemoteKbmEvent.Wheel(120))
        assertEquals(listOf(RemoteCursorAction.PinchZoom(500f, 1000f, zoomIn = true)), zoomIn)
        val zoomOut = engine.handle(RemoteKbmEvent.Wheel(-120))
        assertEquals(listOf(RemoteCursorAction.PinchZoom(500f, 1000f, zoomIn = false)), zoomOut)
    }

    @Test fun clicDerechoYCentralEjecutanAtrasEInicio() {
        val engine = RemoteCursorEngine(width = 800, height = 1200)
        assertEquals(listOf(RemoteCursorAction.GlobalBack), engine.handle(RemoteKbmEvent.Button(1, false)))
        assertEquals(listOf(RemoteCursorAction.GlobalHome), engine.handle(RemoteKbmEvent.Button(2, false)))
    }

    @Test fun traductorTeclasGestionaMultimediaAtajosGlobalesEdicionYModificadores() {
        val tracker = RemoteKeyTracker()

        assertEquals(RemoteKeyAction.Media(RemoteMediaKey.VOLUME_UP), tracker.onKey("AudioVolumeUp", true))
        assertNull(tracker.onKey("AudioVolumeUp", false))

        // Ctrl + C -> comando de edición COPY
        assertNull(tracker.onKey("ControlLeft", true))
        assertTrue(tracker.isCtrlHeld)
        assertEquals(RemoteKeyAction.Editor(RemoteEditorCmd.COPY), tracker.onKey("KeyC", true))
        assertNull(tracker.onKey("KeyC", false))
        assertNull(tracker.onKey("ControlLeft", false))
        assertFalse(tracker.isCtrlHeld)

        // Win + D -> Inicio; Alt + Tab -> Recientes
        assertNull(tracker.onKey("MetaLeft", true))
        assertEquals(RemoteKeyAction.Global(RemoteGlobalKey.HOME), tracker.onKey("KeyD", true))
        tracker.releaseAll()

        assertNull(tracker.onKey("AltLeft", true))
        assertEquals(RemoteKeyAction.Global(RemoteGlobalKey.RECENTS), tracker.onKey("Tab", true))
        tracker.releaseAll()

        // Tecla normal con Shift
        tracker.onKey("ShiftLeft", true)
        val arrow = tracker.onKey("ArrowRight", true) as RemoteKeyAction.KeyEventCode
        assertEquals(RemoteKeyTracker.KEYCODE_DPAD_RIGHT, arrow.keyCode)
        assertEquals(RemoteKeyTracker.META_SHIFT_ON, arrow.metaState)
        assertTrue(arrow.down)
    }
}
