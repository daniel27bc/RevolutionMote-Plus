package dev.pepotech.pepomote.control

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ClipboardTransferTest {
    @Test fun conserva_unicode_y_saltos_de_linea() {
        val text = "línea 1\n🎮"
        val outgoing = ClipboardTransfer.request("envío", text)!!
        assertEquals("set", outgoing.getString("op"))
        assertEquals(text, JSONObject(outgoing.toString()).getString("text"))
        val incoming = ClipboardTransfer.request("lectura", null)!!
        assertEquals("get", incoming.getString("op"))
        assertFalse(incoming.has("text"))
        val reply = ClipboardTransfer.reply(JSONObject()
            .put("id", "lectura").put("ok", true).put("text", text))
        assertEquals(text, reply?.text)
    }

    @Test fun rechaza_texto_que_no_cabe_o_contiene_un_nulo() {
        assertNotNull(ClipboardTransfer.request("id", "á".repeat(32_768)))
        assertNull(ClipboardTransfer.request("id", "á".repeat(32_769)))
        assertNull(ClipboardTransfer.request("id", "antes\u0000después"))
    }

    @Test fun extrae_url_http_y_construye_peticion_open_url() {
        assertEquals("https://example.com/ruta?x=1", ClipboardTransfer.extractHttpUrl("  https://example.com/ruta?x=1 \n"))
        assertEquals("http://192.168.1.10:8080/app", ClipboardTransfer.extractHttpUrl("http://192.168.1.10:8080/app"))
        assertNull(ClipboardTransfer.extractHttpUrl("hola mundo"))
        assertNull(ClipboardTransfer.extractHttpUrl("javascript:alert(1)"))
        assertNull(ClipboardTransfer.extractHttpUrl("https://ejemplo.com con espacios"))

        val open = ClipboardTransfer.requestOpenUrl("id-1", "https://github.com/daniel27bc")!!
        assertEquals("clipboard", open.getString("m"))
        assertEquals("open_url", open.getString("op"))
        assertEquals("https://github.com/daniel27bc", open.getString("text"))
        assertNull(ClipboardTransfer.requestOpenUrl("id-2", "texto normal"))
    }
}
