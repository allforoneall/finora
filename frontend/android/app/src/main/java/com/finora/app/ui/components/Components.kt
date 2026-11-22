package com.finora.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finora.app.data.session.TaxYears
import androidx.compose.foundation.shape.RoundedCornerShape
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.theme.softShadow

@Composable
fun FinoraBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().background(Finora.Background)) { content() }
}

/** Raised card. [hero] marks the one card a screen is about: it gets a green outline and halo. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    padding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .softShadow(24.dp, if (hero) 7.dp else 6.dp, glow = hero)
            .clip(Finora.CardShape)
            .background(Finora.Surface)
            .then(if (hero) Modifier.border(1.5.dp, Finora.Accent, Finora.CardShape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** The screen's headline number inside a glowing green ring. */
@Composable
fun GlowRing(
    modifier: Modifier = Modifier,
    size: Dp = 210.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier
            .size(size)
            .softShadow(size, 9.dp, glow = true)
            .clip(CircleShape)
            .background(Finora.Surface)
            .border(5.dp, Finora.Accent, CircleShape)
            .padding(22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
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
            .softShadow(size, 4.dp, glow = highlighted)
            .clip(CircleShape)
            .background(if (highlighted) Finora.Accent else Finora.Surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (highlighted) Finora.OnAccent else Finora.Text, modifier = Modifier.size(size * 0.46f))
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
            .then(if (active) Modifier.softShadow(54.dp, 5.dp, glow = true) else Modifier)
            .clip(Finora.PillShape)
            .background(if (active) Finora.Accent else Finora.Input)
            .clickable(enabled = active, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(22.dp), color = Finora.Accent, strokeWidth = 2.5.dp)
        } else {
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (active) Finora.OnAccent else Finora.Muted)
        }
    }
}

/** Swipe the white thumb to the end to continue. Tapping the thumb also works, for accessibility and one-handed use. */
@Composable
fun SlideToStart(text: String, modifier: Modifier = Modifier, onComplete: () -> Unit) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thumb = 52.dp
    val inset = 5.dp
    var x by remember { mutableFloatStateOf(0f) }
    var maxX by remember { mutableFloatStateOf(0f) }
    suspend fun settle(target: Float) = animate(x, target, animationSpec = tween(260)) { v, _ -> x = v }
    suspend fun finish() {
        settle(maxX)
        onComplete()
        x = 0f
    }
    val chevrons = rememberInfiniteTransition(label = "chevrons")
    val phase by chevrons.animateFloat(0f, 3f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "phase")

    Box(
        modifier
            .height(62.dp)
            .clip(Finora.PillShape)
            .background(Finora.Input)
            .onSizeChanged { maxX = it.width - with(density) { (thumb + inset * 2).toPx() } },
        contentAlignment = Alignment.CenterStart,
    ) {
        val progress = if (maxX > 0f) (x / maxX).coerceIn(0f, 1f) else 0f
        Box(
            Modifier
                .padding(inset)
                .width(thumb + with(density) { x.toDp() })
                .fillMaxHeight()
                .clip(Finora.PillShape)
                .background(Finora.Accent.copy(alpha = 0.25f + 0.75f * progress)),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = thumb + 24.dp, end = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = Finora.Text.copy(alpha = 1f - progress), modifier = Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                repeat(3) { i ->
                    val glow = 1f - ((phase - i + 3f) % 3f) / 3f
                    Icon(
                        Icons.Outlined.ChevronRight, null,
                        tint = Finora.Text.copy(alpha = (0.25f + 0.75f * glow) * (1f - progress)),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt() + with(density) { inset.roundToPx() }, 0) }
                .size(thumb)
                .clip(CircleShape)
                .background(Finora.Accent)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta -> x = (x + delta).coerceIn(0f, maxX) },
                    onDragStopped = { if (x > maxX * 0.75f) finish() else settle(0f) },
                )
                .clickable(onClickLabel = text) { scope.launch { finish() } },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Person, null, tint = Finora.OnAccent, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, color: Color = Finora.Text, onClick: () -> Unit) {
    Box(
        modifier
            .height(54.dp)
            .softShadow(54.dp, 5.dp)
            .clip(Finora.PillShape)
            .background(Finora.Surface)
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
            .softShadow(40.dp, 3.dp)
            .clip(Finora.PillShape)
            .background(Finora.Surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = Finora.AccentSoft)
        if (icon != null) {
            Spacer(Modifier.width(4.dp))
            Icon(icon, null, tint = Finora.AccentSoft, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun Tag(text: String, color: Color = Finora.Accent) {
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
                    text = { Text(TaxYears.label(it), color = if (it == year) Finora.Accent else Finora.Text) },
                    onClick = { open = false; onChange(it) },
                )
            }
        }
    }
}

/** The selected tax year in a green pill, with the other years in a dropdown beside it. */
@Composable
fun YearToggle(year: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().height(44.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(Finora.PillShape)
                .background(Finora.Accent)
                .clickable { open = true }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(TaxYears.label(year), style = MaterialTheme.typography.titleSmall, color = Finora.OnAccent, modifier = Modifier.weight(1f))
            Text(TaxYears.period(year), style = MaterialTheme.typography.labelMedium, color = Finora.OnAccent.copy(alpha = 0.85f))
        }
        Box {
            Box(
                Modifier
                    .size(44.dp)
                    .softShadow(22.dp, 4.dp)
                    .clip(CircleShape)
                    .background(Finora.Surface)
                    .clickable { open = true }
                    .semantics { contentDescription = "Change tax year" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.ExpandMore, null, tint = Finora.Text)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = Finora.SurfaceRaised) {
                TaxYears.ALL.reversed().filter { it != year }.forEach {
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(TaxYears.label(it), style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                                Text(TaxYears.period(it), style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                            }
                        },
                        onClick = { open = false; onChange(it) },
                    )
                }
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
                    val bg by animateColorAsState(if (active) Finora.Accent.copy(alpha = 0.35f) else Finora.Surface, label = "year")
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(Finora.RowShape)
                            .background(bg)
                            .border(1.dp, if (active) Finora.Accent else Finora.Border, Finora.RowShape)
                            .clickable { onSelect(year) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(TaxYears.label(year), style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                        Text(TaxYears.period(year), style = MaterialTheme.typography.bodySmall, color = if (active) Finora.Accent else Finora.Muted)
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
            .height(50.dp)
            .clip(Finora.PillShape)
            .background(Finora.Input)
            .padding(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            val bg by animateColorAsState(if (active) Finora.Accent else Color.Transparent, label = "seg")
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(Finora.PillShape)
                    .background(bg)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = if (active) Finora.OnAccent else Finora.Muted)
            }
        }
    }
}

@Composable
fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Box(
            Modifier
                .size(56.dp)
                .softShadow(18.dp, 5.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Finora.Surface)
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
fun IconBadge(icon: ImageVector, tint: Color = Finora.Accent, size: Dp = 44.dp) {
    Box(
        Modifier
            .size(size)
            .softShadow(size * 0.32f, 3.dp)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(Finora.SurfaceRaised),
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
    iconTint: Color = Finora.Accent,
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
            .background(Finora.Input),
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .fillMaxHeight()
                .clip(Finora.PillShape)
                .background(Finora.Accent),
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
    visualTransformation: VisualTransformation = VisualTransformation.None,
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
        visualTransformation = if (password) PasswordVisualTransformation() else visualTransformation,
        supportingText = supporting?.let { { if (supportingColor != null) Text(it, color = supportingColor) else Text(it) } },
        prefix = prefix?.let { { Text(it, color = Finora.Muted) } },
        trailingIcon = trailing,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Finora.Accent,
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = Finora.Input,
            unfocusedContainerColor = Finora.Input,
            focusedLabelColor = Finora.Accent,
            unfocusedLabelColor = Finora.Muted,
            cursorColor = Finora.Accent,
            focusedTextColor = Finora.Text,
            unfocusedTextColor = Finora.Text,
            errorBorderColor = Finora.Negative,
            errorContainerColor = Finora.Input,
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
        visualTransformation = IndianGrouping,
    )
}

/** Shows 3000000 as 30,00,000 while typing; the value itself keeps plain digits. */
internal object IndianGrouping : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val whole = raw.indexOf('.').let { if (it < 0) raw.length else it }
        val out = StringBuilder()
        val toOut = IntArray(raw.length + 1)
        for (i in raw.indices) {
            val left = whole - i
            if (i in 1 until whole && (left == 3 || (left > 3 && left % 2 == 1))) out.append(',')
            toOut[i] = out.length
            out.append(raw[i])
        }
        toOut[raw.length] = out.length
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = toOut[offset.coerceIn(0, raw.length)]
            override fun transformedToOriginal(offset: Int) = raw.indices.count { toOut[it] < offset }
        }
        return TransformedText(AnnotatedString(out.toString()), mapping)
    }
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
                checkedThumbColor = Finora.OnAccent,
                checkedTrackColor = Finora.Accent,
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
        CircularProgressIndicator(color = Finora.Accent, strokeWidth = 3.dp)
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
