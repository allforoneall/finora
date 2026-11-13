package com.finora.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finora.app.data.session.TaxYears
import com.finora.app.ui.theme.Finora

/** Full-screen gradient background used by every screen. */
@Composable
fun FinoraBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(Finora.screenBrush)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Finora.Deep.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.15f, 0f),
                        radius = size.width * 0.9f,
                    ),
                    center = Offset(size.width * 0.15f, 0f),
                    radius = size.width * 0.9f,
                )
            },
    ) { content() }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    brush: Brush? = null,
    padding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(Finora.CardShape)
            .then(if (brush != null) Modifier.background(brush) else Modifier.background(Finora.Surface.copy(alpha = 0.88f)))
            .border(1.dp, Finora.Border, Finora.CardShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RoundIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onClick = onBack)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
        }
        trailing()
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (highlighted) Finora.Deep.copy(alpha = 0.55f) else Finora.SurfaceRaised)
            .border(1.dp, if (highlighted) Finora.Mint.copy(alpha = 0.7f) else Finora.Border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (highlighted) Finora.Mint else Finora.Text, modifier = Modifier.size(size * 0.46f))
    }
}

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val active = enabled && !loading
    Box(
        modifier
            .height(54.dp)
            .clip(Finora.PillShape)
            .background(
                if (active) Brush.horizontalGradient(listOf(Finora.Mint, Color(0xFF2CC79D)))
                else Brush.horizontalGradient(listOf(Finora.SurfaceRaised, Finora.SurfaceRaised)),
            )
            .clickable(enabled = active, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(22.dp), color = Finora.Mint, strokeWidth = 2.5.dp)
        } else {
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (active) Finora.Background else Finora.Muted)
        }
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, color: Color = Finora.Text, onClick: () -> Unit) {
    Box(
        modifier
            .height(54.dp)
            .clip(Finora.PillShape)
            .background(Finora.SurfaceRaised)
            .border(1.dp, Finora.Border, Finora.PillShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
fun Chip(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .clip(Finora.PillShape)
            .background(Finora.SurfaceRaised)
            .border(1.dp, Finora.Border, Finora.PillShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = Finora.Text)
        if (icon != null) {
            Spacer(Modifier.width(4.dp))
            Icon(icon, null, tint = Finora.Text, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun Tag(text: String, color: Color = Finora.Mint) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .clip(Finora.PillShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun YearPicker(year: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(TaxYears.label(year), icon = Icons.Outlined.ExpandMore) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Finora.SurfaceRaised) {
            TaxYears.ALL.forEach {
                DropdownMenuItem(
                    text = { Text(TaxYears.label(it), color = if (it == year) Finora.Mint else Finora.Text) },
                    onClick = { open = false; onChange(it) },
                )
            }
        }
    }
}

/** Large tap targets for choosing a tax year, newest first, two per row. [selected] may be null to force a choice. */
@Composable
fun TaxYearChooser(selected: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TaxYears.ALL.reversed().chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { year ->
                    val active = year == selected
                    val bg by animateColorAsState(if (active) Finora.Deep.copy(alpha = 0.55f) else Finora.Surface, label = "year")
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(Finora.RowShape)
                            .background(bg)
                            .border(1.dp, if (active) Finora.Mint else Finora.Border, Finora.RowShape)
                            .clickable { onSelect(year) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(TaxYears.label(year), style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                        Text(TaxYears.period(year), style = MaterialTheme.typography.bodySmall, color = if (active) Finora.Mint else Finora.Muted)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun SegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(Finora.PillShape)
            .background(Finora.Surface)
            .border(1.dp, Finora.Border, Finora.PillShape)
            .padding(5.dp),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            val bg by animateColorAsState(if (active) Finora.Deep.copy(alpha = 0.6f) else Color.Transparent, label = "seg")
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(Finora.PillShape)
                    .background(bg)
                    .then(if (active) Modifier.border(1.dp, Finora.Mint.copy(alpha = 0.6f), Finora.PillShape) else Modifier)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = if (active) Finora.Text else Finora.Muted)
            }
        }
    }
}

@Composable
fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Box(
            Modifier
                .size(width = 68.dp, height = 48.dp)
                .clip(Finora.PillShape)
                .background(Finora.SurfaceRaised)
                .border(1.dp, Finora.Border, Finora.PillShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = Finora.Text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Finora.Muted, maxLines = 1)
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color = Finora.Mint, size: Dp = 44.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Finora.SurfaceRaised)
            .border(1.dp, Finora.Border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
fun ListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    amount: String,
    caption: String? = null,
    amountColor: Color = Finora.Text,
    iconTint: Color = Finora.Mint,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Finora.RowShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Finora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Finora.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(amount, style = MaterialTheme.typography.titleSmall, color = amountColor)
            if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Finora.Text, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "progress")
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(Finora.PillShape)
            .background(Finora.SurfaceRaised),
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .fillMaxHeight()
                .clip(Finora.PillShape)
                .background(Brush.horizontalGradient(listOf(Finora.Deep, Finora.Mint))),
        )
    }
}

@Composable
fun FinoraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    singleLine: Boolean = true,
    supporting: String? = null,
    supportingColor: Color? = null,
    isError: Boolean = false,
    prefix: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        modifier = modifier.fillMaxWidth(),
        shape = Finora.RowShape,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        supportingText = supporting?.let { { if (supportingColor != null) Text(it, color = supportingColor) else Text(it) } },
        prefix = prefix?.let { { Text(it, color = Finora.Muted) } },
        trailingIcon = trailing,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Finora.Mint,
            unfocusedBorderColor = Finora.Border,
            focusedContainerColor = Finora.Surface,
            unfocusedContainerColor = Finora.Surface,
            focusedLabelColor = Finora.Mint,
            unfocusedLabelColor = Finora.Muted,
            cursorColor = Finora.Mint,
            focusedTextColor = Finora.Text,
            unfocusedTextColor = Finora.Text,
            errorBorderColor = Finora.Negative,
            errorContainerColor = Finora.Surface,
            errorLabelColor = Finora.Negative,
            errorSupportingTextColor = Finora.Negative,
            errorTextColor = Finora.Text,
            errorCursorColor = Finora.Negative,
        ),
    )
}

@Composable
fun AmountField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, supporting: String? = null) {
    FinoraTextField(
        value = value,
        onValueChange = { input -> onValueChange(input.filter { it.isDigit() || it == '.' }) },
        label = label,
        modifier = modifier,
        keyboardType = KeyboardType.Decimal,
        prefix = "₹ ",
        supporting = supporting,
    )
}

@Composable
fun ToggleRow(title: String, subtitle: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Finora.Background,
                checkedTrackColor = Finora.Mint,
                uncheckedThumbColor = Finora.Muted,
                uncheckedTrackColor = Finora.SurfaceRaised,
                uncheckedBorderColor = Finora.Border,
            ),
        )
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Finora.Mint, strokeWidth = 3.dp)
    }
}

@Composable
fun MessageState(
    title: String,
    message: String,
    icon: ImageVector = Icons.Outlined.ErrorOutline,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBadge(icon, size = 52.dp)
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = Finora.Text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = Finora.Muted, textAlign = TextAlign.Center)
            if (action != null && onAction != null) {
                Spacer(Modifier.height(18.dp))
                PrimaryButton(action, Modifier.fillMaxWidth(), onClick = onAction)
            }
        }
    }
}

@Composable
fun ErrorText(message: String?) {
    if (message != null) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Finora.Negative, modifier = Modifier.padding(vertical = 6.dp))
    }
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color = Finora.Text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Finora.Muted)
        Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor)
    }
}
