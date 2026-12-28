package dev.pepotech.pepomote.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.ui.theme.PepoColors

/**
 * Diagrama interactivo e ilustrativo del puente Wake-on-LAN remoto.
 *
 * - Sin puente (`relayEnabled = false`): el paquete sale del móvil y se queda
 *   bloqueado al borde del Wi-Fi de casa, sin alcanzar al PC apagado.
 * - Con puente (`relayEnabled = true`): aparece suavemente el móvil/tablet
 *   puente dentro del mismo Wi-Fi de casa, recibe la señal (Tailscale/VPN) y
 *   retransmite el paquete mágico local que enciende el PC.
 *
 * La animación NO va en bucle: se reproduce una sola vez de forma sutil cuando
 * cambia el interruptor o al mantener pulsado / tocar el diagrama para ver la
 * explicación.
 */
@Composable
internal fun WolBridgeDiagram(
    relayEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    var playSeq by remember { mutableIntStateOf(0) }
    var holding by remember { mutableStateOf(false) }
    var infoPinned by remember { mutableStateOf(false) }

    // Aparición suave del dispositivo puente y expansión de la zona «Wi-Fi de casa»
    val bridgePresence by animateFloatAsState(
        targetValue = if (relayEnabled) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "wolBridgePresence"
    )

    // Progreso de un solo ciclo (0 -> 1); no se repite en bucle
    val progress = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(relayEnabled, playSeq) {
        if (!initialized) {
            initialized = true
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = if (relayEnabled) 1350 else 1050, easing = FastOutSlowInEasing)
            )
        } else {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = if (relayEnabled) 1350 else 1050, easing = FastOutSlowInEasing)
            )
        }
    }

    val showDetails = holding || infoPinned
    val shape = RoundedCornerShape(14.dp)
    val bg = PepoColors.Background
    val borderColor = if (showDetails) PepoColors.Blue.copy(alpha = 0.7f) else PepoColors.CardBorder
    val accent = PepoColors.Blue
    val okColor = PepoColors.Ok
    val warnColor = PepoColors.Error
    val dimColor = PepoColors.TextDim
    val textColor = PepoColors.Text
    val cardColor = PepoColors.Card

    val accessibilityLabel = stringResource(
        if (relayEnabled) R.string.wol_diagram_caption_on else R.string.wol_diagram_caption_off
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .semantics { contentDescription = accessibilityLabel }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        holding = true
                        playSeq++
                        tryAwaitRelease()
                        holding = false
                    },
                    onTap = {
                        infoPinned = !infoPinned
                    },
                    onLongPress = {
                        infoPinned = true
                    }
                )
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Etiqueta superior discreta indicando el estado ilustrado
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ico(
                    if (relayEnabled) R.drawable.ms_wifi else R.drawable.ms_info,
                    if (relayEnabled) okColor else dimColor,
                    16.dp
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(if (relayEnabled) R.string.wol_diagram_badge_on else R.string.wol_diagram_badge_off),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (relayEnabled) okColor else dimColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                stringResource(R.string.wol_diagram_home_wifi),
                style = MaterialTheme.typography.labelSmall,
                color = if (relayEnabled) okColor else dimColor
            )
        }

        // Lienzo principal con los iconitos, la zona Wi-Fi de casa y las flechas animadas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            val p = progress.value
            val bp = bridgePresence
            val w = size.width
            val h = size.height
            val cy = h * 0.52f

            val leftX = w * 0.167f
            val midX = w * 0.50f
            val rightX = w * 0.833f
            val nodeR = (minOf(w * 0.085f, h * 0.28f)).coerceIn(16f, 26f)

            // 1. Zona discontinua «Wi-Fi de casa»: abraza solo al PC si está apagado,
            //    o se expande suavemente para incluir también al Android puente al activarse
            val homeLeft = lerp(w * 0.67f, w * 0.34f, bp)
            val homeTop = h * 0.10f
            val homeRight = w * 0.98f
            val homeBottom = h * 0.94f
            val homeCorner = 14.dp.toPx()
            val homeColor = if (relayEnabled) okColor.copy(alpha = 0.08f) else dimColor.copy(alpha = 0.05f)
            val homeStroke = if (relayEnabled) okColor.copy(alpha = 0.45f) else dimColor.copy(alpha = 0.35f)
            drawRoundRect(
                color = homeColor,
                topLeft = Offset(homeLeft, homeTop),
                size = Size(homeRight - homeLeft, homeBottom - homeTop),
                cornerRadius = CornerRadius(homeCorner, homeCorner)
            )
            drawRoundRect(
                color = homeStroke,
                topLeft = Offset(homeLeft, homeTop),
                size = Size(homeRight - homeLeft, homeBottom - homeTop),
                cornerRadius = CornerRadius(homeCorner, homeCorner),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
                )
            )

            // 2. Flechas y pulso animado según el modo
            if (!relayEnabled) {
                // Modo sin puente: la flecha sale del móvil y se corta antes del Wi-Fi de casa
                val startX = leftX + nodeR + 6.dp.toPx()
                val barrierX = homeLeft - 8.dp.toPx()
                val endX = rightX - nodeR - 6.dp.toPx()

                // Tramo tenue hasta el PC para mostrar la ruta bloqueada
                drawLine(
                    color = dimColor.copy(alpha = 0.22f),
                    start = Offset(startX, cy),
                    end = Offset(endX, cy),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()), 0f)
                )

                // Avance de la señal hasta el muro (0..0.68) y rebote/bloqueo (0.68..1.0)
                val travel = (p / 0.68f).coerceIn(0f, 1f)
                val curX = lerp(startX, barrierX, travel)
                drawLine(
                    color = warnColor.copy(alpha = 0.75f),
                    start = Offset(startX, cy),
                    end = Offset(curX, cy),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Punta de flecha y punto viajero que se frena en la barrera
                if (travel > 0.08f) {
                    val headAlpha = if (p < 0.72f) 0.9f else (1f - ((p - 0.72f) / 0.28f)).coerceIn(0.25f, 0.9f)
                    drawArrowHead(Offset(curX, cy), 6.dp.toPx(), warnColor.copy(alpha = headAlpha))
                    if (p < 0.78f) {
                        drawCircle(
                            color = warnColor.copy(alpha = 0.9f),
                            radius = 3.5.dp.toPx(),
                            center = Offset(curX, cy)
                        )
                    }
                }

                // Cruz roja «×» de bloqueo al chocar contra el límite de la red local
                val xAlpha = ((p - 0.55f) / 0.25f).coerceIn(0.35f, 1f)
                val xSize = 5.5.dp.toPx()
                val xCenter = Offset(homeLeft, cy)
                drawCircle(color = bg, radius = 9.dp.toPx(), center = xCenter)
                drawCircle(
                    color = warnColor.copy(alpha = xAlpha * 0.22f),
                    radius = 9.dp.toPx(),
                    center = xCenter
                )
                drawLine(
                    color = warnColor.copy(alpha = xAlpha),
                    start = Offset(xCenter.x - xSize, xCenter.y - xSize),
                    end = Offset(xCenter.x + xSize, xCenter.y + xSize),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = warnColor.copy(alpha = xAlpha),
                    start = Offset(xCenter.x + xSize, xCenter.y - xSize),
                    end = Offset(xCenter.x - xSize, xCenter.y + xSize),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            } else {
                // Modo con puente: Móvil -> (Tailscale/VPN) -> Android puente -> (WoL local) -> PC
                val seg1Start = leftX + nodeR + 6.dp.toPx()
                val seg1End = midX - nodeR - 6.dp.toPx()
                val seg2Start = midX + nodeR + 6.dp.toPx()
                val seg2End = rightX - nodeR - 6.dp.toPx()

                // Guías base sutiles
                drawLine(
                    color = accent.copy(alpha = 0.22f * bp),
                    start = Offset(seg1Start, cy),
                    end = Offset(seg1End, cy),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = okColor.copy(alpha = 0.22f * bp),
                    start = Offset(seg2Start, cy),
                    end = Offset(seg2End, cy),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Fase 1: Móvil -> Android puente (0.00..0.44)
                val f1 = (p / 0.44f).coerceIn(0f, 1f)
                if (f1 > 0f) {
                    val x1 = lerp(seg1Start, seg1End, f1)
                    drawLine(
                        color = accent.copy(alpha = 0.9f * bp),
                        start = Offset(seg1Start, cy),
                        end = Offset(x1, cy),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    if (f1 > 0.15f) {
                        drawArrowHead(Offset(x1, cy), 5.5.dp.toPx(), accent.copy(alpha = 0.9f * bp))
                    }
                    if (p < 0.46f) {
                        drawCircle(accent, radius = 3.5.dp.toPx(), center = Offset(x1, cy))
                    }
                }

                // Fase 2: pulso suave en el Android puente (0.42..0.62)
                if (p in 0.42f..0.66f) {
                    val rp = ((p - 0.42f) / 0.24f).coerceIn(0f, 1f)
                    drawCircle(
                        color = okColor.copy(alpha = (1f - rp) * 0.55f),
                        radius = nodeR + rp * 11.dp.toPx(),
                        center = Offset(midX, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Fase 3: Android puente -> PC (0.52..0.88)
                val f2 = ((p - 0.52f) / 0.36f).coerceIn(0f, 1f)
                if (f2 > 0f) {
                    val x2 = lerp(seg2Start, seg2End, f2)
                    drawLine(
                        color = okColor.copy(alpha = 0.92f * bp),
                        start = Offset(seg2Start, cy),
                        end = Offset(x2, cy),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    if (f2 > 0.15f) {
                        drawArrowHead(Offset(x2, cy), 5.5.dp.toPx(), okColor.copy(alpha = 0.92f * bp))
                    }
                    if (p < 0.90f) {
                        drawCircle(okColor, radius = 3.5.dp.toPx(), center = Offset(x2, cy))
                    }
                }
            }

            // 3. Nodo izquierdo: Tu móvil
            drawNodeBg(Offset(leftX, cy), nodeR, cardColor, accent)
            drawPhoneIcon(Offset(leftX, cy), nodeR * 0.52f, accent)

            // 4. Nodo central: Android puente (aparece suavemente al encender la opción)
            if (bp > 0.02f) {
                val midR = nodeR * (0.55f + 0.45f * bp)
                val relayGlow = if (relayEnabled && p >= 0.44f) okColor else accent
                drawNodeBg(
                    Offset(midX, cy),
                    midR,
                    cardColor.copy(alpha = bp),
                    relayGlow.copy(alpha = bp)
                )
                drawPhoneIcon(Offset(midX, cy), midR * 0.52f, relayGlow.copy(alpha = bp))
                // Pequeñas ondas Wi-Fi sobre el móvil puente
                drawWifiMiniArcs(
                    Offset(midX, cy - midR - 2.dp.toPx()),
                    6.dp.toPx() * bp,
                    okColor.copy(alpha = bp * 0.9f)
                )
            }

            // 5. Nodo derecho: PC (apagado si no llega, se ilumina en verde al recibir el encendido)
            val pcLit = if (relayEnabled) ((p - 0.84f) / 0.16f).coerceIn(0f, 1f) else 0f
            if (pcLit > 0.02f) {
                drawCircle(
                    color = okColor.copy(alpha = pcLit * 0.18f),
                    radius = nodeR + 6.dp.toPx() * pcLit,
                    center = Offset(rightX, cy)
                )
            }
            val pcBorder = lerpColor(dimColor.copy(alpha = 0.65f), okColor, pcLit)
            val pcInk = lerpColor(dimColor.copy(alpha = 0.75f), okColor, pcLit)
            drawNodeBg(Offset(rightX, cy), nodeR, cardColor, pcBorder)
            drawPcIcon(Offset(rightX, cy), nodeR * 0.56f, pcInk, lit = pcLit)
        }

        // Nombres cortos debajo de cada nodo
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                stringResource(R.string.wol_diagram_node_phone),
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (relayEnabled) stringResource(R.string.wol_diagram_node_bridge) else "",
                style = MaterialTheme.typography.labelSmall,
                color = okColor,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Text(
                stringResource(if (relayEnabled) R.string.wol_diagram_node_pc_on else R.string.wol_diagram_node_pc_off),
                style = MaterialTheme.typography.labelSmall,
                color = if (relayEnabled) okColor else dimColor,
                fontWeight = if (relayEnabled) FontWeight.Medium else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }

        // Resumen breve siempre visible
        Text(
            stringResource(if (relayEnabled) R.string.wol_diagram_caption_on else R.string.wol_diagram_caption_off),
            style = MaterialTheme.typography.bodySmall,
            color = dimColor
        )

        // Explicación detallada al mantener pulsado (o tocar)
        AnimatedVisibility(
            visible = showDetails,
            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(200))
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(cardColor, RoundedCornerShape(10.dp))
                    .border(1.dp, PepoColors.CardBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    stringResource(R.string.wol_diagram_info_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.wol_diagram_info_body),
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                    color = textColor
                )
            }
        }

        Text(
            stringResource(if (showDetails) R.string.wol_diagram_hint_open else R.string.wol_diagram_hint),
            style = MaterialTheme.typography.labelSmall,
            color = dimColor.copy(alpha = 0.8f)
        )
    }
}

private fun DrawScope.drawNodeBg(center: Offset, radius: Float, fill: Color, border: Color) {
    drawCircle(color = fill, radius = radius, center = center)
    drawCircle(color = border, radius = radius, center = center, style = Stroke(width = 1.8.dp.toPx()))
}

private fun DrawScope.drawPhoneIcon(center: Offset, s: Float, color: Color) {
    val w = s * 1.15f
    val h = s * 1.85f
    val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
    val cr = 3.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(cr, cr),
        style = Stroke(width = 1.8.dp.toPx())
    )
    // Indicador inferior del móvil
    drawLine(
        color = color,
        start = Offset(center.x - w * 0.22f, topLeft.y + h - 3.dp.toPx()),
        end = Offset(center.x + w * 0.22f, topLeft.y + h - 3.dp.toPx()),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawPcIcon(center: Offset, s: Float, color: Color, lit: Float) {
    val w = s * 1.95f
    val h = s * 1.32f
    val topLeft = Offset(center.x - w / 2f, center.y - h * 0.62f)
    val cr = 2.5.dp.toPx()
    if (lit > 0.05f) {
        drawRoundRect(
            color = color.copy(alpha = lit * 0.16f),
            topLeft = topLeft,
            size = Size(w, h),
            cornerRadius = CornerRadius(cr, cr)
        )
    }
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(cr, cr),
        style = Stroke(width = 1.8.dp.toPx())
    )
    // Peana del monitor
    val neckTop = topLeft.y + h
    val baseY = neckTop + s * 0.34f
    drawLine(color, Offset(center.x, neckTop), Offset(center.x, baseY), strokeWidth = 1.8.dp.toPx())
    drawLine(
        color,
        Offset(center.x - w * 0.28f, baseY),
        Offset(center.x + w * 0.28f, baseY),
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Rayo de encendido dentro de la pantalla cuando llega la señal
    if (lit > 0.15f) {
        val bx = center.x
        val by = topLeft.y + h * 0.5f
        val bh = h * 0.32f
        val bolt = Path().apply {
            moveTo(bx + bh * 0.18f, by - bh)
            lineTo(bx - bh * 0.42f, by + bh * 0.08f)
            lineTo(bx + bh * 0.05f, by + bh * 0.08f)
            lineTo(bx - bh * 0.18f, by + bh)
            lineTo(bx + bh * 0.42f, by - bh * 0.08f)
            lineTo(bx - bh * 0.05f, by - bh * 0.08f)
            close()
        }
        drawPath(bolt, color = color.copy(alpha = lit))
    }
}

private fun DrawScope.drawWifiMiniArcs(origin: Offset, r: Float, color: Color) {
    val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
    drawArc(
        color = color,
        startAngle = 225f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(origin.x - r, origin.y - r),
        size = Size(r * 2f, r * 2f),
        style = stroke
    )
    val r2 = r * 1.65f
    drawArc(
        color = color.copy(alpha = color.alpha * 0.7f),
        startAngle = 225f,
        sweepAngle = 90f,
        useCenter = false,
        topLeft = Offset(origin.x - r2, origin.y - r2),
        size = Size(r2 * 2f, r2 * 2f),
        style = stroke
    )
}

private fun DrawScope.drawArrowHead(tip: Offset, sizePx: Float, color: Color) {
    val p = Path().apply {
        moveTo(tip.x - sizePx, tip.y - sizePx * 0.65f)
        lineTo(tip.x, tip.y)
        lineTo(tip.x - sizePx, tip.y + sizePx * 0.65f)
    }
    drawPath(
        path = p,
        color = color,
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    red = lerp(a.red, b.red, t),
    green = lerp(a.green, b.green, t),
    blue = lerp(a.blue, b.blue, t),
    alpha = lerp(a.alpha, b.alpha, t)
)
