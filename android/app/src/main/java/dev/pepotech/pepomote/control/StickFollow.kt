package dev.pepotech.pepomote.control

import kotlin.math.hypot

/**
 * Resultado de actualizar un stick analógico con base dinámica. Todas las
 * coordenadas están en píxeles respecto al centro de reposo (+x derecha,
 * +y abajo).
 *
 * - [baseX], [baseY]: desplazamiento actual del centro de la base respecto al
 *   centro de reposo de la caja.
 * - [knobX], [knobY]: desplazamiento visual del pomo respecto al centro de la
 *   base, acotado al radio de recorrido (`travel`).
 * - [dx], [dy]: vector real del pulgar respecto al centro de la base, listo
 *   para pasarlo a [StickMap.map].
 */
data class StickSample(
    val baseX: Float,
    val baseY: Float,
    val knobX: Float,
    val knobY: Float,
    val dx: Float,
    val dy: Float
)

/**
 * Lógica pura del «margen de maniobrabilidad» (base dinámica) para sticks
 * analógicos táctiles.
 *
 * Cuando el pulgar supera el borde de recorrido ([travel]) manteniendo el stick
 * al máximo, el centro de la base acompaña ligeramente al dedo hasta un límite
 * seguro ([maxDrift]). Así la salida sigue saturada al 100 % en esa dirección,
 * pero al cambiar hacia el lado opuesto la respuesta es inmediata sin tener que
 * recorrer de vuelta toda la distancia sobrante. Al soltar ([reset]), la base
 * vuelve al centro de reposo.
 */
class StickFollow {
    var baseX: Float = 0f
        private set
    var baseY: Float = 0f
        private set

    /**
     * Inicia un gesto nuevo. En modo flotante la base aparece donde cae el
     * pulgar; en modo fijo parte del centro de reposo (0, 0).
     */
    fun start(fingerX: Float, fingerY: Float, floating: Boolean) {
        if (floating) {
            baseX = fingerX
            baseY = fingerY
        } else {
            baseX = 0f
            baseY = 0f
        }
    }

    /**
     * Actualiza la posición del pulgar (px respecto al centro de reposo) y
     * calcula la nueva posición de la base y del pomo.
     */
    fun update(fingerX: Float, fingerY: Float, travel: Float, maxDrift: Float): StickSample {
        if (travel <= 0f) {
            return StickSample(baseX, baseY, 0f, 0f, 0f, 0f)
        }
        val safeMaxDrift = maxDrift.coerceAtLeast(0f)
        var dx = fingerX - baseX
        var dy = fingerY - baseY
        var dist = hypot(dx, dy)

        if (dist > travel) {
            // La base ideal queda justo a distancia `travel` detrás del pulgar
            val idealX = fingerX - (dx / dist) * travel
            val idealY = fingerY - (dy / dist) * travel
            val idealDist = hypot(idealX, idealY)
            // En modo flotante, si el gesto empezó fuera de `maxDrift`, no
            // empujamos la base más lejos ni damos un salto brusco hacia dentro
            val limit = maxOf(safeMaxDrift, hypot(baseX, baseY))
            if (idealDist > limit && idealDist > 0f) {
                val scale = limit / idealDist
                baseX = idealX * scale
                baseY = idealY * scale
            } else {
                baseX = idealX
                baseY = idealY
            }
            dx = fingerX - baseX
            dy = fingerY - baseY
            dist = hypot(dx, dy)
        }

        val knobX: Float
        val knobY: Float
        if (dist > travel && dist > 0f) {
            val scale = travel / dist
            knobX = dx * scale
            knobY = dy * scale
        } else {
            knobX = dx
            knobY = dy
        }

        return StickSample(
            baseX = baseX,
            baseY = baseY,
            knobX = knobX,
            knobY = knobY,
            dx = dx,
            dy = dy
        )
    }

    /** Devuelve la base al centro de reposo al terminar el gesto. */
    fun reset() {
        baseX = 0f
        baseY = 0f
    }

    companion object {
        /**
         * Fracción del recorrido del pomo que la base puede desplazarse más
         * allá de su zona de reposo sin invadir controles vecinos.
         */
        const val DRIFT_RATIO = 0.55f

        /**
         * Límite máximo (px) de arrastre del centro de la base respecto al
         * centro de reposo de la caja. En modo flotante suma la holgura libre
         * dentro del anillo exterior (`sizePx - basePx`).
         */
        fun maxDrift(sizePx: Float, basePx: Float, travel: Float): Float {
            if (sizePx <= 0f || travel <= 0f) return 0f
            val ringMargin = ((sizePx - basePx) / 2f).coerceAtLeast(0f)
            return ringMargin + travel * DRIFT_RATIO
        }
    }
}
