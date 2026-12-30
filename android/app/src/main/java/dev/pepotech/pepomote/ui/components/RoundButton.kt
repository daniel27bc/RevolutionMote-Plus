package dev.pepotech.pepomote.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pepotech.pepomote.control.ButtonState
import dev.pepotech.pepomote.ui.theme.LocalPepoColors
import dev.pepotech.pepomote.ui.theme.PepoColors

/**
 * Botón circular momentáneo: mantiene el bit activo mientras está pulsado.
 * Háptica en cada pulsación. Cómo se pulsa y se suelta (mantener al salirse,
 * pulsar deslizando) lo decide `pressBit` con los ajustes.
 *
 * Estética de botón físico: ligero relieve radial tipo domo, borde superior
 * sutil y hundimiento al pulsar. Con [glyphColor] se colorea la letra o símbolo
 * sobre fondo neutro (Xbox/PlayStation); con [icon] muestra un icono limpio.
 */
@Composable
fun RoundButton(
    label: String,
    sizeDp: Dp,
    bit: Int,
    background: Color = PepoColors.Card,
    pressedColor: Color = PepoColors.Glow,
    textColor: Color = PepoColors.Text,
    textSize: Int = 20,
    pop: Boolean = false,
    glyphColor: Color? = null,
    @DrawableRes icon: Int? = null
) {
    var down by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (down) 0.92f else 1f, label = "press")
    val sink by animateFloatAsState(if (down) 1f else 0f, label = "sink")
    val isDark = LocalPepoColors.current.isDark
    val borderColor = PepoColors.CardBorder
    val effectiveText = glyphColor ?: textColor
    val surface = if (down) pressedColor else background

    val rimBrush = if (down) {
        Brush.verticalGradient(
            listOf(
                Color.Black.copy(alpha = if (isDark) 0.45f else 0.16f),
                borderColor.copy(alpha = 0.6f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.18f else 0.85f),
                borderColor.copy(alpha = if (isDark) 0.8f else 0.9f),
                Color.Black.copy(alpha = if (isDark) 0.45f else 0.12f)
            )
        )
    }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { ButtonState.set(bit, true); ButtonState.set(bit, false); true }
            }
            // La zona pulsable se mide antes del encogido: el botón pulsado
            // sigue ocupando lo mismo para el dedo que pasa por encima
            .pressBit(bit, circular = true, pop = pop) { down = it }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = sink * 1.5.dp.toPx()
            }
            .shadow(if (down) 1.dp else 6.dp, CircleShape)
            .background(surface, CircleShape)
            .drawBehind {
                // Relieve radial sutil: brillo suave en la parte superior del domo
                val r = size.minDimension * 0.68f
                val hi = if (down) {
                    lerp(surface, Color.Black, if (isDark) 0.14f else 0.08f)
                } else {
                    lerp(surface, Color.White, if (isDark) 0.11f else 0.35f)
                }
                val lo = if (down) {
                    surface
                } else {
                    lerp(surface, Color.Black, if (isDark) 0.20f else 0.07f)
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(hi, surface, lo),
                        center = Offset(size.width * 0.42f, size.height * 0.28f),
                        radius = r
                    )
                )
            }
            .border(1.2.dp, rimBrush, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Ico(
                res = icon,
                tint = effectiveText,
                size = (sizeDp * 0.52f).coerceIn(14.dp, 30.dp)
            )
        } else {
            // Se encoge hasta caber: «Home» en un círculo pequeño no se corta
            FitText(
                label,
                style = TextStyle(
                    fontFamily = MaterialTheme.typography.titleLarge.fontFamily,
                    fontWeight = MaterialTheme.typography.headlineMedium.fontWeight,
                    color = effectiveText
                ),
                maxSize = textSize.sp,
                modifier = Modifier.padding(horizontal = 3.dp)
            )
        }
    }
}

