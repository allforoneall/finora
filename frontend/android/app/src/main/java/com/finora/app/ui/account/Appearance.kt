package com.finora.app.ui.account

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.theme.AccentChoice
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.theme.ThemeMode

/** Light, dark or the phone's setting, plus the accent colour used for buttons, rings and highlights. */
@Composable
fun Appearance(mode: String, accent: String, onMode: (String) -> Unit, onAccent: (String) -> Unit) {
    val modes = ThemeMode.entries
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Appearance")
        Spacer(Modifier.height(12.dp))
        Text("Theme", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
        Spacer(Modifier.height(8.dp))
        SegmentedControl(
            modes.map { it.label },
            modes.indexOfFirst { it.name == mode }.coerceAtLeast(0),
            { i -> onMode(modes[i].name) },
        )
        Spacer(Modifier.height(18.dp))
        Text("Accent colour", style = MaterialTheme.typography.labelMedium, color = Finora.Muted)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            AccentChoice.entries.forEach { choice ->
                Swatch(choice, choice.name == accent, Modifier.weight(1f)) { onAccent(choice.name) }
            }
        }
    }
}

@Composable
private fun Swatch(choice: AccentChoice, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ring by animateDpAsState(if (selected) 2.dp else 0.dp, label = "swatchRing")
    val color = choice.accent(Finora.palette.dark)
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected; contentDescription = "${choice.label} accent" }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .border(ring, Finora.Text, CircleShape)
                .padding(4.dp)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Outlined.Check, null, tint = Finora.OnAccent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            choice.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Finora.Text else Finora.Muted,
            maxLines = 1,
        )
    }
}
