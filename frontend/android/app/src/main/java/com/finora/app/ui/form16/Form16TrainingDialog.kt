package com.finora.app.ui.form16

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.finora.app.ui.components.IconBadge
import com.finora.app.ui.theme.Finora

/** Asked before switching on Form 16 storage; switching it off needs no confirmation. */
@Composable
fun Form16TrainingDialog(onAllow: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Finora.SurfaceRaised,
        icon = { IconBadge(Icons.Outlined.Lock, size = 52.dp) },
        title = {
            Text(
                "Help improve Form 16 accuracy",
                style = MaterialTheme.typography.titleLarge,
                color = Finora.Text,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Securely store a copy of your Form 16 for up to one year to help improve document-reading accuracy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Finora.Text.copy(alpha = 0.85f),
                )
                Text(
                    buildAnnotatedString {
                        append("You can turn this off anytime in ")
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Finora.Text)) { append("Account → Privacy") }
                        append(". Turning it off will delete your stored copies.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Finora.Text.copy(alpha = 0.85f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, null, tint = Finora.Muted, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Optional. Your documents remain encrypted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Finora.Muted,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onAllow) { Text("Allow", color = Finora.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now", color = Finora.Text) } },
    )
}
