package dev.pepotech.pepomote.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.pepotech.pepomote.control.AppPrefs
import dev.pepotech.pepomote.control.Haptics
import dev.pepotech.pepomote.control.StickFollow
import dev.pepotech.pepomote.control.StickMap
import dev.pepotech.pepomote.ui.theme.PepoColors
import kotlinx.coroutines.launch

private val AXIS_DOTS = arrayOf(
    BiasAlignment(0f, -0.84f),
    BiasAlignment(0f, 0.84f),
    BiasAlignment(-0.84f, 0f),
    BiasAlignment(0.84f, 0f)
)

/**
 * Stick analógico virtual. El pomo sigue al pulgar dentro del círculo
 * (posición respecto al centro: tocar el borde = tope). Al arrastrar más allá
 * del borde, la base acompaña ligeramente al dedo ([StickFollow]) para dar
 * margen de maniobrabilidad y respuesta inmediata al cambiar de dirección; al
 * soltar, base y pomo vuelven al centro con un muelle. Salida −127..127, +y
 * arriba, zona muerta pequeña ([StickMap]); tic háptico al salir del centro.
 *
 * Las posiciones de base y pomo se leen exclusivamente en `graphicsLayer`
 * (fase de dibujo GPU), evitando recomposiciones y relayouts a 60–120 Hz
 * mientras el pulgar se desplaza.
 */
@Composable
fun AnalogStick(
    sizeDp: Dp,
    deadzone: Float = StickMap.DEAD_ZONE,
    antiDeadzone: Float = 0f,
    sensitivity: Float = 1f,
    /**
     * Flotante (como en los juegos de móvil): toda la caja es zona del
     * stick y su centro aparece donde cae el pulgar, sin tener que buscarlo.
     * Apagado: el stick fijo de siempre.
     */
    floating: Boolean = AppPrefs.floatingSticksDefault,
    onStick: (x: Int, y: Int) -> Unit
) {
    val view = LocalView.current
    val dz by rememberUpdatedState(deadzone)
    val adz by rememberUpdatedState(antiDeadzone)
    val sens by rememberUpdatedState(sensitivity)
    val float by rememberUpdatedState(floating)
    val emit by rememberUpdatedState(onStick)
    // Flotante: la base es más pequeña que la zona, para poder moverse dentro
    val baseDp = if (floating) sizeDp * 0.68f else sizeDp
    val knobDp = baseDp * 0.46f
    var active by remember { mutableStateOf(false) }

    // Coordenadas leídas únicamente dentro de graphicsLayer (cero recomposiciones al mover)
    val dragBaseX = remember { mutableFloatStateOf(0f) }
    val dragBaseY = remember { mutableFloatStateOf(0f) }
    val dragKnobX = remember { mutableFloatStateOf(0f) }
    val dragKnobY = remember { mutableFloatStateOf(0f) }
    val releaseBaseX = remember { mutableFloatStateOf(0f) }
    val releaseBaseY = remember { mutableFloatStateOf(0f) }
    val releaseKnobX = remember { mutableFloatStateOf(0f) }
    val releaseKnobY = remember { mutableFloatStateOf(0f) }
    val springReady = remember { mutableStateOf(true) }
    val baseReturn = remember { Animatable(0f) }
    val knobReturn = remember { Animatable(0f) }

    // Al soltar, devuelve base y pomo a (0, 0) con muelle suave sin parpadeo inicial
    LaunchedEffect(active) {
        if (!active && !springReady.value) {
            baseReturn.snapTo(1f)
            knobReturn.snapTo(1f)
            springReady.value = true
            launch { baseReturn.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
            launch { knobReturn.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
        }
    }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .zIndex(if (active) 1f else 0f)
            .then(
                if (floating) Modifier.border(1.dp, PepoColors.CardBorder.copy(alpha = 0.5f), CircleShape)
                else Modifier
            )
            .pointerInput(sizeDp, floating) {
                val follow = StickFollow()
                var centered = true
                awaitEachGesture {
                    // Geometría por gesto: siempre la del layout actual
                    val boxCenter = Offset(size.width / 2f, size.height / 2f)
                    val sizePx = minOf(size.width, size.height).toFloat()
                    val basePx = baseDp.toPx()
                    val travel = (basePx - knobDp.toPx()) / 2f // recorrido del pomo
                    val maxDrift = StickFollow.maxDrift(sizePx, basePx, travel)
                    fun move(pos: Offset) {
                        val sample = follow.update(
                            fingerX = pos.x - boxCenter.x,
                            fingerY = pos.y - boxCenter.y,
                            travel = travel,
                            maxDrift = maxDrift
                        )
                        dragBaseX.floatValue = sample.baseX
                        dragBaseY.floatValue = sample.baseY
                        dragKnobX.floatValue = sample.knobX
                        dragKnobY.floatValue = sample.knobY
                        val (x, y) = StickMap.map(sample.dx, sample.dy, travel, dz, adz, sens)
                        val atCenter = x == 0 && y == 0
                        if (centered && !atCenter) {
                            Haptics.tap(view, HapticFeedbackConstants.CLOCK_TICK, Haptics.Source.STICK)
                        }
                        centered = atCenter
                        emit(x, y)
                    }
                    val down = awaitFirstDown()
                    down.consume()
                    follow.start(
                        fingerX = down.position.x - boxCenter.x,
                        fingerY = down.position.y - boxCenter.y,
                        floating = float
                    )
                    springReady.value = false
                    active = true
                    try {
                        move(down.position)
                        drag(down.id) { change ->
                            change.consume()
                            move(change.position)
                        }
                    } finally {
                        releaseBaseX.floatValue = dragBaseX.floatValue
                        releaseBaseY.floatValue = dragBaseY.floatValue
                        releaseKnobX.floatValue = dragKnobX.floatValue
                        releaseKnobY.floatValue = dragKnobY.floatValue
                        dragBaseX.floatValue = 0f
                        dragBaseY.floatValue = 0f
                        dragKnobX.floatValue = 0f
                        dragKnobY.floatValue = 0f
                        active = false
                        follow.reset()
                        centered = true
                        emit(0, 0)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val isDark = dev.pepotech.pepomote.ui.theme.LocalPepoColors.current.isDark
        val card = PepoColors.Card
        val border = PepoColors.CardBorder
        val accent = PepoColors.Blue
        val wellDeep = if (isDark) androidx.compose.ui.graphics.Color(0xFF070709) else androidx.compose.ui.graphics.lerp(card, androidx.compose.ui.graphics.Color.Black, 0.14f)
        val wellWall = if (isDark) androidx.compose.ui.graphics.Color(0xFF141519) else androidx.compose.ui.graphics.lerp(card, androidx.compose.ui.graphics.Color.Black, 0.04f)
        val knobOuter = if (isDark) androidx.compose.ui.graphics.Color(0xFF2B2D33) else androidx.compose.ui.graphics.Color(0xFF47535D)
        val knobMid = if (isDark) androidx.compose.ui.graphics.Color(0xFF1B1C20) else androidx.compose.ui.graphics.Color(0xFF333D45)
        val knobDeep = if (isDark) androidx.compose.ui.graphics.Color(0xFF111215) else androidx.compose.ui.graphics.Color(0xFF232A30)

        // Base/pozo oscuro con anillo exterior (gate) definido
        Box(
            Modifier
                .graphicsLayer {
                    if (active) {
                        translationX = dragBaseX.floatValue
                        translationY = dragBaseY.floatValue
                    } else {
                        val f = if (springReady.value) baseReturn.value else 1f
                        translationX = releaseBaseX.floatValue * f
                        translationY = releaseBaseY.floatValue * f
                    }
                }
                .size(baseDp)
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(wellDeep, wellDeep, wellWall)
                    ),
                    CircleShape
                )
                .border(
                    width = if (active) 2.dp else 1.8.dp,
                    color = if (active) accent.copy(alpha = 0.85f) else border,
                    shape = CircleShape
                )
                .padding(3.dp)
                .border(
                    width = 1.dp,
                    color = if (active) accent.copy(alpha = 0.28f) else androidx.compose.ui.graphics.Color.Black.copy(alpha = if (isDark) 0.55f else 0.12f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // Marcas de los cuatro ejes: orientan el pulgar sin mirar
            for (alignment in AXIS_DOTS) {
                Box(
                    Modifier
                        .align(alignment)
                        .size(5.dp)
                        .background(
                            if (active) accent.copy(alpha = 0.45f) else border.copy(alpha = 0.75f),
                            CircleShape
                        )
                )
            }
            // Pomo cóncavo con gradiente radial oscuro y anillo de brillo en el acento elegido
            Box(
                Modifier
                    .graphicsLayer {
                        if (active) {
                            translationX = dragKnobX.floatValue
                            translationY = dragKnobY.floatValue
                        } else {
                            val f = if (springReady.value) knobReturn.value else 1f
                            translationX = releaseKnobX.floatValue * f
                            translationY = releaseKnobY.floatValue * f
                        }
                    }
                    .size(knobDp)
                    .shadow(if (active) 3.dp else 7.dp, CircleShape)
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            listOf(knobOuter, knobMid, knobDeep)
                        ),
                        CircleShape
                    )
                    .border(
                        width = if (active) 2.2.dp else 1.2.dp,
                        color = if (active) accent else androidx.compose.ui.graphics.Color.White.copy(alpha = if (isDark) 0.14f else 0.25f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Depresión cóncava interior para el pulgar
                Box(
                    Modifier
                        .size(knobDp * 0.68f)
                        .background(
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                colors = listOf(
                                    knobDeep,
                                    knobMid,
                                    androidx.compose.ui.graphics.lerp(knobOuter, androidx.compose.ui.graphics.Color.White, 0.08f)
                                )
                            ),
                            CircleShape
                        )
                        .border(
                            width = 1.dp,
                            color = if (active) accent.copy(alpha = 0.40f) else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f),
                            shape = CircleShape
                        )
                )
            }
        }
    }
}
