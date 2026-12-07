package dev.pepotech.pepomote.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.service.LinkState
import dev.pepotech.pepomote.ui.theme.PepoColors

val SwitchJoyConLeftColor = Color(0xFF0AB9E6)
val SwitchJoyConRightColor = Color(0xFFFF3C28)

/**
 * Selector de layout de Switch / Switch 2 (Eden, Lichii, Eglantine, Eden-NX2):
 * permite elegir al vuelo entre Pro Controller, 2 Joy-Con (Dual Joy-Con),
 * 1 Joy-Con izquierdo en vertical o 1 Joy-Con derecho en vertical.
 */
@Composable
fun SwitchLayoutBar(
    current: String,
    compact: Boolean = false,
    onSelect: (String) -> Unit
) {
    val pill = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(PepoColors.Card, pill)
            .border(1.5.dp, PepoColors.CardBorder, pill)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        LayoutOption(
            label = stringResource(R.string.switch_layout_pro),
            selected = current == LinkState.PAD_PRO,
            accent = PepoColors.Blue,
            compact = compact,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(LinkState.PAD_PRO) }
        )
        LayoutOption(
            label = stringResource(R.string.switch_layout_dual),
            selected = current == LinkState.PAD_JOYCONS,
            accent = Color(0xFF7B61FF),
            compact = compact,
            modifier = Modifier.weight(1.25f),
            onClick = { onSelect(LinkState.PAD_JOYCONS) }
        )
        LayoutOption(
            label = stringResource(R.string.switch_layout_left),
            selected = current == LinkState.PAD_JOYCON_L,
            accent = SwitchJoyConLeftColor,
            compact = compact,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(LinkState.PAD_JOYCON_L) }
        )
        LayoutOption(
            label = stringResource(R.string.switch_layout_right),
            selected = current == LinkState.PAD_JOYCON_R,
            accent = SwitchJoyConRightColor,
            compact = compact,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(LinkState.PAD_JOYCON_R) }
        )
    }
}

@Composable
private fun LayoutOption(
    label: String,
    selected: Boolean,
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = if (compact) 5.dp else 7.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else PepoColors.TextDim
            ),
            maxLines = 1
        )
    }
}
