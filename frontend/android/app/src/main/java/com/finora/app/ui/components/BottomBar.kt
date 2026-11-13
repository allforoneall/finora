package com.finora.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.finora.app.ui.theme.Finora

data class BottomItem(val route: String, val icon: ImageVector, val label: String)

/** Floating pill bar with round buttons; the selected one glows. */
@Composable
fun FloatingBottomBar(items: List<BottomItem>, current: String?, onSelect: (BottomItem) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.navigationBarsPadding().padding(bottom = 14.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .shadow(24.dp, Finora.PillShape, ambientColor = Finora.Mint, spotColor = Finora.Mint)
                .clip(Finora.PillShape)
                .background(Finora.Surface.copy(alpha = 0.96f))
                .border(1.dp, Finora.Border, Finora.PillShape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                val selected = item.route == current
                val size by animateDpAsState(if (selected) 54.dp else 48.dp, label = "tab")
                Box(
                    Modifier
                        .size(size)
                        .then(if (selected) Modifier.shadow(16.dp, CircleShape, ambientColor = Finora.Mint, spotColor = Finora.Mint) else Modifier)
                        .clip(CircleShape)
                        .background(
                            if (selected) Brush.radialGradient(listOf(Finora.Mint.copy(alpha = 0.55f), Finora.Deep.copy(alpha = 0.5f)))
                            else Brush.radialGradient(listOf(Finora.SurfaceRaised, Finora.SurfaceRaised)),
                        )
                        .border(1.dp, if (selected) Finora.Mint.copy(alpha = 0.8f) else Finora.Border, CircleShape)
                        .clickable { onSelect(item) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(item.icon, item.label, tint = if (selected) Finora.Text else Finora.Muted, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}
