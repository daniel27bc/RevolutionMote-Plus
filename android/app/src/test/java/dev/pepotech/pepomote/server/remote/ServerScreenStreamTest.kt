package dev.pepotech.pepomote.server.remote

import dev.pepotech.pepomote.control.RemoteScreenTouchMap
import dev.pepotech.pepomote.net.ScreenFrames
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerScreenStreamTest {
    @Test
    fun codificadorPmpsSeDecodificaExactoEnScreenFrames() {
        val frames = ScreenFrames()
        val img = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4)
        val status = "Detenida".toByteArray(Charsets.UTF_8)

        frames.push(ScreenFrameEncoder.encode(ScreenFrames.TYPE_IMAGE, img))
        frames.push(ScreenFrameEncoder.encode(ScreenFrames.TYPE_KEEPALIVE, ByteArray(0)))
        frames.push(ScreenFrameEncoder.encode(ScreenFrames.TYPE_STATUS, status))

        val f1 = frames.next()
        assertNotNull(f1)
        assertEquals(ScreenFrames.TYPE_IMAGE, f1!!.type)
        assertArrayEquals(img, f1.payload())

        val f2 = frames.next()
        assertNotNull(f2)
        assertEquals(ScreenFrames.TYPE_KEEPALIVE, f2!!.type)
        assertEquals(0, f2.length)

        val f3 = frames.next()
        assertNotNull(f3)
        assertEquals(ScreenFrames.TYPE_STATUS, f3!!.type)
        assertEquals("Detenida", String(f3.payload(), Charsets.UTF_8))
    }

    @Test
    fun planificadorDeTamanoMantieneProporcionYDimensionesPares() {
        val (w, h) = ScreenSizePlanner.fit(2560, 1600, 960, 960)
        assertEquals(960, w)
        assertEquals(600, h)
        assertTrue(w % 2 == 0 && h % 2 == 0)

        val (pw, ph) = ScreenSizePlanner.fit(1080, 2400, 640, 800)
        assertEquals(360, pw)
        assertEquals(800, ph)
    }

    @Test
    fun mapeoTactilDePantallaRespetaBandasNegrasYNormaliza() {
        // Caja cuadrada 1000×1000 con imagen 16:9 (1600×900):
        // drawW = 1000, drawH = 562.5, offY = 218.75..781.25
        val center = RemoteScreenTouchMap.normalize(500f, 500f, 1000f, 1000f, 1600, 900, requireInside = true)
        assertNotNull(center)
        assertEquals(0.5f, center!!.first, 0.001f)
        assertEquals(0.5f, center.second, 0.001f)

        // Toque en la banda negra superior se ignora si requireInside = true
        assertNull(RemoteScreenTouchMap.normalize(500f, 50f, 1000f, 1000f, 1600, 900, requireInside = true))
        // Pero durante un arrastre (requireInside = false) se acota al borde superior (ny = 0)
        val clamped = RemoteScreenTouchMap.normalize(500f, 50f, 1000f, 1000f, 1600, 900, requireInside = false)
        assertNotNull(clamped)
        assertEquals(0.5f, clamped!!.first, 0.001f)
        assertEquals(0f, clamped.second, 0.001f)
    }
}
