package com.example.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.LimestonePaperLight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PubWallTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val tooltipState = rememberTooltipState()
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            PlainTooltip(
                containerColor = EspressoInk.copy(alpha = 0.94f),
                contentColor = LimestonePaperLight,
                shape = RoundedCornerShape(10.dp),
                shadowElevation = 6.dp
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LimestonePaperLight
                )
            }
        },
        state = tooltipState,
        modifier = modifier,
        content = content
    )
}
