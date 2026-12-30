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
            .put(JSONArray().put("whx").put(-60))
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
                RemoteKbmEvent.WheelH(-60),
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
        assertEquals(
            listOf(RemoteCursorAction.PressState(500f, 1000f, pressed = true)),
            engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 100L)
        )
        val tap = engine.handle(RemoteKbmEvent.Button(0, false), nowMs = 180L)
        assertEquals(
            listOf(
                RemoteCursorAction.PressState(500f, 1000f, pressed = false),
                RemoteCursorAction.Tap(500f, 1000f)
            ),
            tap
        )

        // Pulsación larga (>= 450 ms sin arrastrar)
        engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 500L)
        val longPress = engine.handle(RemoteKbmEvent.Button(0, false), nowMs = 1100L)
        assertEquals(
            listOf(
                RemoteCursorAction.PressState(500f, 1000f, pressed = false),
                RemoteCursorAction.LongPress(500f, 1000f)
            ),
            longPress
        )

        // Arrastre continuo al superar el umbral
        engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 2000L)
        val moveActions = engine.handle(RemoteKbmEvent.Move(30, 0), nowMs = 2020L)
        assertTrue(moveActions.any { it is RemoteCursorAction.DragStart })
        assertTrue(moveActions.any { it is RemoteCursorAction.DragMove })
        val endActions = engine.handle(RemoteKbmEvent.Button(0, false), nowMs = 2080L)
        assertTrue(endActions.any { it == RemoteCursorAction.PressState(530f, 1000f, pressed = false) })
        assertTrue(endActions.any { it is RemoteCursorAction.DragEnd })
    }

    @Test fun botonIzquierdoYReleaseAllEmitenPressStateParaFeedbackVisual() {
        val engine = RemoteCursorEngine(width = 1000, height = 2000)

        // Al pulsar se emite PressState(true) inmediatamente; pulsar de nuevo no duplica
        assertEquals(
            listOf(RemoteCursorAction.PressState(500f, 1000f, pressed = true)),
            engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 10L)
        )
        assertTrue(engine.handle(RemoteKbmEvent.Button(0, true), nowMs = 20L).isEmpty())

        // ReleaseAll suelta el estado pulsado aunque no haya habido arrastre
        assertEquals(
            listOf(RemoteCursorAction.PressState(500f, 1000f, pressed = false)),
            engine.handle(RemoteKbmEvent.ReleaseAll, nowMs = 30L)
        )
        assertTrue(engine.handle(RemoteKbmEvent.ReleaseAll, nowMs = 40L).isEmpty())

        // Gesto corto de rueda (>= WHEEL_TRIGGER = 36) ya desplaza la pantalla
        val shortScroll = engine.handle(RemoteKbmEvent.Wheel(40))
        val s = shortScroll.single() as RemoteCursorAction.Scroll
        assertTrue(s.dyPx <= -90f)
    }

    @Test fun ruedaScrollNaturalHorizontalBordeSuperiorYPellizcoConControlMasRueda() {
        val engine = RemoteCursorEngine(width = 1000, height = 2000)

        // Scroll táctil natural: 2 dedos hacia arriba (+120) arrastra el contenido hacia arriba (dyPx < 0)
        val scroll = engine.handle(RemoteKbmEvent.Wheel(120))
        val s = scroll.single() as RemoteCursorAction.Scroll
        assertEquals(0f, s.dxPx, 0.01f)
        assertTrue(s.dyPx < 0f)

        // Deslizamiento horizontal con 2 dedos (whx > 0 -> arrastre hacia la derecha)
        val hScroll = engine.handle(RemoteKbmEvent.WheelH(120))
        val hs = hScroll.single() as RemoteCursorAction.Scroll
        assertTrue(hs.dxPx > 0f)
        assertEquals(0f, hs.dyPx, 0.01f)

        // Borde superior + 2 dedos hacia abajo (wh < 0) -> despliega notificaciones
        engine.handle(RemoteKbmEvent.Move(0, -1000))
        val notif = engine.handle(RemoteKbmEvent.Wheel(-120))
        assertEquals(listOf(RemoteCursorAction.GlobalNotifications), notif)
        engine.handle(RemoteKbmEvent.Center)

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

        // Win + D -> Notificaciones (3 dedos abajo); Win + N -> Ajustes rápidos
        assertNull(tracker.onKey("MetaLeft", true))
        assertEquals(RemoteKeyAction.Global(RemoteGlobalKey.NOTIFICATIONS), tracker.onKey("KeyD", true))
        assertEquals(RemoteKeyAction.Global(RemoteGlobalKey.QUICK_SETTINGS), tracker.onKey("KeyN", true))
        tracker.releaseAll()

        // Win + Ctrl + Flechas -> Cambiar de panel en Android
        assertNull(tracker.onKey("MetaLeft", true))
        assertNull(tracker.onKey("ControlLeft", true))
        assertEquals(RemoteKeyAction.Global(RemoteGlobalKey.PAGE_NEXT), tracker.onKey("ArrowRight", true))
        assertEquals(RemoteKeyAction.Global(RemoteGlobalKey.PAGE_PREV), tracker.onKey("ArrowLeft", true))
        tracker.releaseAll()

        // Alt + Tab -> Recientes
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

    @Test
    fun parseaYEjecutaToqueAbsolutoYCompactaMovimientos() {
        val raw = JSONArray(
            """[["tch",0,0.5,0.25],["tch",2,0.5,0.25],["tch",0,0.1,0.1],["tch",1,0.5,0.5],["tch",2,0.5,0.5],["tch",9,0.5,0.5]]"""
        )
        val parsed = RemoteKbmParser.parse(raw)
        assertEquals(5, parsed.size)
        val engine = RemoteCursorEngine(width = 1001, height = 2001)

        // Toque corto absoluto en (500, 500)
        assertTrue(engine.handle(parsed[0], nowMs = 100L).isEmpty())
        val tap = engine.handle(parsed[1], nowMs = 140L)
        assertEquals(1, tap.size)
        assertEquals(RemoteCursorAction.Tap(500f, 500f), tap[0])

        // Arrastre absoluto
        assertTrue(engine.handle(parsed[2], nowMs = 200L).isEmpty())
        val drag = engine.handle(parsed[3], nowMs = 220L)
        assertTrue(drag.any { it is RemoteCursorAction.DragStart })
        assertTrue(drag.any { it is RemoteCursorAction.DragMove })
        val end = engine.handle(parsed[4], nowMs = 260L)
        assertEquals(1, end.size)
        assertTrue(end[0] is RemoteCursorAction.DragEnd)

        // Compactación de movimientos consecutivos de cursor
        val actions = listOf(
            RemoteCursorAction.MoveCursor(10f, 10f),
            RemoteCursorAction.MoveCursor(20f, 20f),
            RemoteCursorAction.MoveCursor(30f, 30f),
            RemoteCursorAction.Tap(30f, 30f),
            RemoteCursorAction.MoveCursor(40f, 40f),
            RemoteCursorAction.MoveCursor(50f, 50f)
        )
        val coalesced = RemoteActionCoalescer.coalesce(actions)
        assertEquals(
            listOf(
                RemoteCursorAction.MoveCursor(30f, 30f),
                RemoteCursorAction.Tap(30f, 30f),
                RemoteCursorAction.MoveCursor(50f, 50f)
            ),
            coalesced
        )
    }
}
