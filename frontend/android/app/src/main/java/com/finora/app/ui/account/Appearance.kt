package com.finora.app.ui.account

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.SegmentedControl
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.theme.ThemeMode

/** Light, dark or the phone's setting. */
@Composable
fun Appearance(mode: String, onMode: (String) -> Unit) {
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
    }
}
