package dev.pepotech.pepomote.control

import dev.pepotech.pepomote.net.Pairing
import dev.pepotech.pepomote.net.ReceiverCapabilities
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeOnLanRelayTest {
    @Test fun validaIpv4YRechazaNombresOHostsInvalidos() {
        assertEquals("192.168.1.40", WakeOnLanRelay.sanitizeIpv4(" 192.168.1.40 "))
        assertEquals("10.0.0.1", WakeOnLanRelay.sanitizeIpv4("10.0.0.1"))
        assertNull(WakeOnLanRelay.sanitizeIpv4(""))
        assertNull(WakeOnLanRelay.sanitizeIpv4("mi-pc.local"))
        assertNull(WakeOnLanRelay.sanitizeIpv4("999.1.1.1"))
        assertNull(WakeOnLanRelay.sanitizeIpv4("192.168.1"))
    }

    @Test fun parseaHostYPuertoOpcionalParaTailscale() {
        assertEquals("100.64.0.12" to 26761, WakeOnLanRelay.parseHostPort("100.64.0.12"))
        assertEquals("100.64.0.12" to 26770, WakeOnLanRelay.parseHostPort("100.64.0.12:26770"))
        assertEquals("tablet.tailnet.ts.net" to 26761, WakeOnLanRelay.parseHostPort("tablet.tailnet.ts.net"))
        assertNull(WakeOnLanRelay.parseHostPort(""))
        assertNull(WakeOnLanRelay.parseHostPort("100.64.0.12:99999"))
        assertNull(WakeOnLanRelay.parseHostPort("100.64.0.12 con espacios"))
    }

    @Test fun construyePeticionesYParseaRespuestasWol() {
        val mac = WakeOnLan.parseMac("aa-bb-cc-dd-ee-ff")!!
        val hello = WakeOnLanRelay.buildHelloRequest("req-1", "tok", mac, "192.168.1.20")
        assertEquals("hello", hello.getString("m"))
        assertEquals("req-1", hello.getString("wol_id"))
        assertEquals("AA:BB:CC:DD:EE:FF", hello.getString("wol_mac"))
        assertEquals("192.168.1.20", hello.getString("wol_host"))

        val cmd = WakeOnLanRelay.buildCommandRequest("req-2", mac, "no-es-ip")
        assertEquals("wol", cmd.getString("m"))
        assertFalse(cmd.has("host"))

        val reply = WakeOnLanRelay.parseReply(JSONObject().put("m", "wol").put("id", "req-1").put("ok", true))
        assertNotNull(reply)
        assertTrue(reply!!.ok)
        assertNull(WakeOnLanRelay.parseReply(JSONObject().put("m", "ok").put("id", "req-1")))
    }

    @Test fun resuelveDestinoPuenteYRespetaOverrideDeTailscale() {
        val t1 = Pairing("192.168.1.50", 26761, "tok-1", "Tablet salón", ReceiverCapabilities.ANDROID)
        val t2 = Pairing("192.168.1.51", 26762, "tok-2", "Móvil viejo", ReceiverCapabilities.ANDROID)

        val defaultTarget = WakeOnLanRelay.resolveTarget(listOf(t1, t2), "tok-2", "")!!
        assertEquals("192.168.1.51", defaultTarget.host)
        assertEquals(26762, defaultTarget.port)
        assertEquals("Móvil viejo", defaultTarget.name)

        val vpnTarget = WakeOnLanRelay.resolveTarget(listOf(t1, t2), "tok-1", "100.88.1.5:26765")!!
        assertEquals("100.88.1.5", vpnTarget.host)
        assertEquals(26765, vpnTarget.port)
        assertEquals("tok-1", vpnTarget.token)

        assertNull(WakeOnLanRelay.resolveTarget(emptyList(), "tok-1", ""))
    }

    @Test fun objetivosDeDifusionIncluyenBroadcastDeInterfacesSinDuplicados() {
        val list = WakeOnLan.targets("192.168.1.20", listOf("192.168.1.255", "192.168.50.255", "127.255.255.255"))
        assertEquals(listOf("255.255.255.255", "192.168.1.255", "192.168.50.255"), list)
    }
}
