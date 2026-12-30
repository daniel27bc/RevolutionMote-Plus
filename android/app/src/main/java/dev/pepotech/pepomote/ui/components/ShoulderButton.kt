package dev.pepotech.pepomote.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
 * Botón rectangular momentáneo (rectángulo redondeado con texto): los
 * hombros L/LB/R/RB y gatillos ZL/LT/ZR/RT, además de pastillas auxiliares.
 * Con [isTrigger] adopta forma de gatillo (esquinas inferiores más curvadas y
 * finas líneas de relieve táctil) para distinguirlo al instante de un bumper.
 */
@Composable
fun ShoulderButton(
    label: String,
    bit: Int,
    width: Dp,
    height: Dp,
    textSize: Int = 16,
    modifier: Modifier = Modifier,
    isTrigger: Boolean = false
) {
    var down by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (down) 0.94f else 1f, label = "press")
    val sink by animateFloatAsState(if (down) 1f else 0f, label = "sink")
    val isDark = LocalPepoColors.current.isDark
    val surface = if (down) PepoColors.Glow else PepoColors.Card
    val borderColor = PepoColors.CardBorder

    // Bumper: curva superior suave y más fino; Gatillo: esquinas inferiores más redondeadas
    val shape = if (isTrigger) {
        RoundedCornerShape(
            topStart = height * 0.22f,
            topEnd = height * 0.22f,
            bottomStart = height * 0.56f,
            bottomEnd = height * 0.56f
        )
    } else {
        RoundedCornerShape(
            topStart = height * 0.55f,
            topEnd = height * 0.55f,
            bottomStart = height * 0.26f,
            bottomEnd = height * 0.26f
        )
    }

    val topShade = if (down) {
        lerp(surface, Color.Black, if (isDark) 0.16f else 0.08f)
    } else {
        lerp(surface, Color.White, if (isDark) (if (isTrigger) 0.07f else 0.12f) else 0.35f)
    }
    val bottomShade = if (down) {
        surface
    } else {
        lerp(surface, Color.Black, if (isDark) (if (isTrigger) 0.22f else 0.14f) else 0.07f)
    }
    val rimBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (down) 0.04f else if (isDark) 0.18f else 0.8f),
            borderColor.copy(alpha = 0.85f),
            Color.Black.copy(alpha = if (isDark) 0.42f else 0.12f)
        )
    )
    val ridgeColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.09f)

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .semantics {
                role = Role.Button
                contentDescription = label
                onClick { ButtonState.set(bit, true); ButtonState.set(bit, false); true }
            }
            // La zona pulsable se mide antes del encogido: la pastilla
            // pulsada sigue ocupando lo mismo para el dedo que pasa por encima
            .pressBit(bit) { down = it }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = sink * (if (isTrigger) 1.5.dp else 1.dp).toPx()
            }
            .shadow(if (down) 1.dp else if (isTrigger) 5.dp else 3.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topShade, surface, bottomShade)), shape)
            .drawBehind {
                if (isTrigger) {
                    // Finas líneas de agarre táctil en el borde inferior del gatillo
                    val stroke = 1.dp.toPx()
                    val span = size.width * 0.28f
                    val x0 = (size.width - span) / 2f
                    val x1 = x0 + span
                    val baseY = size.height - 4.5.dp.toPx()
                    for (i in 0 until 2) {
                        val y = baseY - i * 2.5.dp.toPx()
                        if (y > size.height * 0.62f) {
                            drawLine(ridgeColor, Offset(x0, y), Offset(x1, y), stroke, StrokeCap.Round)
                        }
                    }
                }
            }
            .border(1.2.dp, rimBrush, shape),
        contentAlignment = Alignment.Center
    ) {
        // Se encoge hasta caber: «TV/Pad» y «Soplar» en una pastilla estrecha
        FitText(
            label,
            style = TextStyle(
                fontFamily = MaterialTheme.typography.titleLarge.fontFamily,
                fontWeight = MaterialTheme.typography.headlineMedium.fontWeight,
                color = PepoColors.Text
            ),
            maxSize = textSize.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

