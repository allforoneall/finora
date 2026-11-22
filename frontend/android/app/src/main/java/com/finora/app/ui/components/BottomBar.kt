package com.finora.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.Finora
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

data class BottomItem(val route: String, val icon: ImageVector, val label: String)

/**
 * Bar along the bottom edge with a label under every icon; the selected tab is green.
 * Content scrolling underneath is blurred on Android 12 and later. [modifier] applies to the row of tabs.
 */
@Composable
fun FloatingBottomBar(
    items: List<BottomItem>,
    current: String?,
    onSelect: (BottomItem) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val background = Finora.Background
    val line = Finora.Border
    Column(
        Modifier
            .fillMaxWidth()
            .hazeChild(hazeState, HazeStyle(backgroundColor = background, tint = HazeTint(background.copy(alpha = 0.86f)), blurRadius = 16.dp))
            .drawBehind { drawLine(line, Offset.Zero, Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .navigationBarsPadding(),
    ) {
        Row(
            modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = item.route == current
                val tint by animateColorAsState(if (selected) Finora.Accent else Finora.Muted, label = "tabTint")
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(item) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(item.icon, null, tint = tint, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(item.label, style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    Box(
                        Modifier
                            .size(width = 16.dp, height = 3.dp)
                            .background(if (selected) Finora.Accent else androidx.compose.ui.graphics.Color.Transparent, Finora.PillShape),
                    )
                }
            }
        }
    }
}
