package dev.pepotech.pepomote.service

/** Saved requests are separate for Wii U, Switch and RetroArch. */
object PadPreference {
    /** Mandos de Switch / Switch 2 (mensaje `pad`, PROTOCOL.md §3). */
    val SWITCH_PADS = listOf(LinkState.PAD_PRO, LinkState.PAD_JOYCONS, LinkState.PAD_JOYCON_R, LinkState.PAD_JOYCON_L)

    /** Mandos de RetroArch (mensaje `pad`, PROTOCOL.md §3). */
    val RETRO_PADS = listOf(LinkState.PAD_RETROPAD, LinkState.PAD_NES, LinkState.PAD_GUN)

    fun key(mode: String): String? = when (mode) {
        "cemu" -> "cemuPad"
        "switch" -> "switchPad"
        "retroarch" -> "retroPad"
        else -> null
    }

    fun normalize(mode: String, pad: String?): String = when (mode) {
        "switch" -> if (pad in SWITCH_PADS) pad!! else LinkState.PAD_PRO
        "retroarch" -> if (pad in RETRO_PADS) pad!! else LinkState.PAD_RETROPAD
        else -> if (pad == "wiimote") "wiimote" else "gamepad"
    }

    /**
     * Switch acepta Pro, 2 Joy-Con y Joy-Con único vertical (derecho o izquierdo);
     * RetroArch solo sus tres mandos (cualquier otro pasa a RetroPad).
     */
    fun effective(mode: String, pad: String): String = when (mode) {
        "switch" -> normalize(mode, pad)
        "retroarch" -> normalize(mode, pad)
        else -> pad
    }

    /**
     * Resuelve el pad efectivo de Switch combinando el eco del receptor con la
     * elección local del móvil: si un receptor antiguo (o el servidor Android sin
     * soporte de Joy-Con) devuelve `pro` al no reconocer `joycons`/`joycon_l`/`joycon_r`,
     * se conserva el layout que eligió el usuario en el móvil.
     */
    fun resolveSwitchPad(received: String, preferred: String): String {
        val rec = normalize(LinkState.MODE_SWITCH, received)
        if (rec != LinkState.PAD_PRO) return rec
        return normalize(LinkState.MODE_SWITCH, preferred)
    }
}
