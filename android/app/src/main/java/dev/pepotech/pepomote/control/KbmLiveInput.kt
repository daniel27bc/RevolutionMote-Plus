package dev.pepotech.pepomote.control

/**
 * Modo de entrada de texto en la pantalla de Teclado y ratón:
 * - [ON_SEND]: se escribe en la caja y se manda al pulsar Enviar (comportamiento clásico).
 * - [DIRECT]: cada tecla, carácter, borrado o salto de línea se envía al instante.
 */
object KbmInputMode {
    const val DIRECT = "direct"
    const val ON_SEND = "on_send"

    /** Un valor guardado desconocido usa el modo directo en tiempo real por defecto. */
    fun normalize(saved: String?): String = when (saved) {
        ON_SEND -> ON_SEND
        else -> DIRECT
    }
}

/**
 * Lógica pura del teclado en modo directo (tiempo real), separada de Compose y
 * de Android para poder probar todos los casos raros de los teclados virtuales
 * (IME): composición de palabras, autocorrección, acentos, emojis (pares
 * sustitutos UTF-16), pegado de varios caracteres, saltos de línea y borrado
 * con el campo vacío.
 *
 * Cómo funciona el centinela ([SENTINEL]):
 * En Android, si un campo de texto está vacío (`""`) y el usuario pulsa
 * Retroceso en el teclado virtual, `onValueChange` ni siquiera se llama. Por
 * eso el campo mantiene siempre un espacio de ancho cero (`\u200B`) al inicio:
 * si el IME lo borra, sabemos que se pulsó Retroceso y reponemos el centinela.
 *
 * Mientras el IME está componiendo una palabra (`composing == true`), no se
 * reinicia el campo para no romper la composición; en cuanto termina, el campo
 * se compacta otra vez al centinela.
 */
object KbmLiveInput {
    /** Espacio de ancho cero que permite detectar Retroceso con el campo vacío. */
    const val SENTINEL = "\u200B"

    /** Carácter de borrado que entienden tanto el receptor de PC como Bluetooth HID. */
    const val BACKSPACE = "\b"

    /** Carácter de Intro que entienden tanto el receptor de PC como Bluetooth HID. */
    const val ENTER = "\n"

    /** Resultado de procesar un cambio del campo de texto en modo directo. */
    data class Step(
        /** Cadena a pasar a `Kbm.text(...)` (puede incluir `\b` y `\n`), o `null` si no hay nada que enviar. */
        val send: String?,
        /** Texto que debe quedar en el campo. */
        val fieldText: String,
        /** Posición del cursor si [resetField] es verdadero. */
        val cursor: Int,
        /** Texto lógico que sigue en el campo y ya se ha enviado al equipo remoto. */
        val sent: String,
        /**
         * Si es `true`, la UI debe reemplazar el `TextFieldValue` por [fieldText] y [cursor].
         * Si es `false`, la UI debe conservar el `TextFieldValue` que devolvió el IME para
         * no interrumpir su rango de composición.
         */
        val resetField: Boolean
    )

    /**
     * Procesa un evento `onValueChange` del campo en modo directo.
     *
     * @param prevSent texto lógico ya enviado que correspondía al contenido anterior del campo.
     * @param rawNewText texto crudo entregado por el IME (puede llevar [SENTINEL]).
     * @param composing si el IME tiene una composición activa (`TextFieldValue.composition != null`).
     */
    fun onEdit(prevSent: String, rawNewText: String, composing: Boolean): Step {
        val hasSentinel = rawNewText.contains(SENTINEL)
        val logical = normalizeLineBreaks(rawNewText.replace(SENTINEL, ""))

        // El usuario borró todo, incluido el centinela: Retroceso con campo vacío
        // (1 borrado) o borrado completo del texto en composición.
        if (!hasSentinel && logical.isEmpty()) {
            val deletes = if (prevSent.isEmpty()) 1 else prevSent.codePointCount(0, prevSent.length)
            return Step(
                send = BACKSPACE.repeat(deletes),
                fieldText = SENTINEL,
                cursor = SENTINEL.length,
                sent = "",
                resetField = true
            )
        }

        val send = diff(prevSent, logical)
        return if (!composing) {
            // Sin composición activa: compactamos el campo al centinela para que el
            // búfer no crezca sin límite y el cursor quede listo para el siguiente Retroceso.
            Step(
                send = send,
                fieldText = SENTINEL,
                cursor = SENTINEL.length,
                sent = "",
                resetField = true
            )
        } else {
            // Composición activa: dejamos intacto el texto del IME y recordamos lo ya enviado.
            Step(
                send = send,
                fieldText = rawNewText,
                cursor = rawNewText.length,
                sent = logical,
                resetField = false
            )
        }
    }

    /** Procesa una acción explícita de Intro del teclado (`onSend` / `onDone`). */
    fun onEnter(): Step = Step(
        send = ENTER,
        fieldText = SENTINEL,
        cursor = SENTINEL.length,
        sent = "",
        resetField = true
    )

    /**
     * Calcula los borrados (`\b`) y el texto nuevo necesarios para transformar
     * [previous] en [current].
     *
     * Trabaja por puntos de código Unicode (no por `Char` UTF-16) para no partir
     * pares sustitutos (emojis) y contar exactamente 1 borrado por carácter visible
     * en el equipo remoto.
     */
    fun diff(previous: String, current: String): String? {
        if (previous == current) return null

        var i = 0
        var commonCodePoints = 0
        val minLen = minOf(previous.length, current.length)
        while (i < minLen) {
            val cpPrev = previous.codePointAt(i)
            val cpCurr = current.codePointAt(i)
            if (cpPrev != cpCurr) break
            i += Character.charCount(cpPrev)
            commonCodePoints++
        }

        val prevCodePoints = previous.codePointCount(0, previous.length)
        val deletes = prevCodePoints - commonCodePoints
        val inserted = current.substring(i)
        if (deletes == 0 && inserted.isEmpty()) return null

        val sb = StringBuilder(deletes + inserted.length)
        repeat(deletes) { sb.append(BACKSPACE) }
        sb.append(inserted)
        return sb.toString()
    }

    /** Unifica `\r\n` y `\r` en `\n` para que un pegado no mande retornos duplicados. */
    fun normalizeLineBreaks(text: String): String =
        if ('\r' !in text) text else text.replace("\r\n", "\n").replace('\r', '\n')
}
