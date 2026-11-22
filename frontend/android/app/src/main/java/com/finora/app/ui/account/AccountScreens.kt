package com.finora.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.PhoneAndroid
import com.finora.app.ui.auth.prettyPhone
import com.finora.app.ui.components.IconBadge
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.BuildConfig
import com.finora.app.data.Remote
import com.finora.app.ui.auth.FinoraMark
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.LoadingState
import com.finora.app.ui.components.MessageState
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.RoundIconButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.components.Tag
import com.finora.app.ui.components.ToggleRow
import com.finora.app.ui.form16.Form16TrainingDialog
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.prettyDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun AccountScreen(
    onClose: () -> Unit,
    onKyc: () -> Unit,
    onIncome: () -> Unit,
    onForm16: () -> Unit,
    onChangePassword: () -> Unit = {},
    onTour: () -> Unit = {},
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var askTraining by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Account") {
            RoundIconButton(Icons.Outlined.Close, "Close", onClick = onClose)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (val user = state.user) {
                Remote.Loading -> LoadingState()
                is Remote.Failed -> MessageState("Couldn't load your account", user.message, action = "Try again", onAction = viewModel::retry)
                is Remote.Ready -> {
                    val u = user.value
                    GlassCard(Modifier.fillMaxWidth(), hero = true) {
                        Text(u.name ?: u.username, style = MaterialTheme.typography.headlineSmall, color = Finora.Text)
                        Text("@${u.username}" + (u.email?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = Finora.Text.copy(alpha = 0.7f))
                        Spacer(Modifier.height(12.dp))
                        val status = u.kyc?.status ?: "PENDING"
                        val hasKyc = u.kyc?.maskedPan != null
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Tag(
                                when {
                                    !hasKyc -> "KYC not started"
                                    status == "VERIFIED" -> "KYC verified"
                                    status == "REJECTED" -> "KYC rejected"
                                    else -> "KYC under review"
                                },
                                when (status) {
                                    "VERIFIED" -> Finora.Mint
                                    "REJECTED" -> Finora.Negative
                                    else -> Finora.Warning
                                },
                            )
                            u.kyc?.maskedPan?.let {
                                Spacer(Modifier.width(8.dp))
                                Text("PAN $it", style = MaterialTheme.typography.bodySmall, color = Finora.Text.copy(alpha = 0.7f))
                                if (u.kyc?.panCheck == "VERIFIED") {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Filled.Verified, "PAN verified", tint = Finora.Mint, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                NavRow(Icons.Outlined.Badge, "KYC details", "Name, PAN, address", onKyc)
                NavRow(Icons.Outlined.Tune, "Income & deductions", "Edit the figures for the selected year", onIncome)
                NavRow(Icons.Outlined.UploadFile, "Upload Form 16", "Replace this year's figures from the PDF", onForm16)
                NavRow(Icons.Outlined.Explore, "Take the app tour", "A one-minute walk through the main screen", onTour)
            }

            (state.user as? Remote.Ready)?.value?.let { u ->
                GlassCard(Modifier.fillMaxWidth()) {
                    SectionTitle("Sign-in & security")
                    Spacer(Modifier.height(4.dp))
                    ContactRow(Icons.Outlined.Email, "Email", u.email ?: "Not set", verified = u.emailVerified) {
                        if (u.email != null && !u.emailVerified && !state.emailVerify.codeSent) {
                            TextButton(onClick = viewModel::sendEmailCode, enabled = !state.emailVerify.busy) {
                                Text("Verify", color = Finora.Accent)
                            }
                        }
                    }
                    if (state.emailVerify.codeSent) {
                        state.emailVerify.message?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = Finora.Muted, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        FinoraTextField(
                            state.emailVerify.code, viewModel::setEmailCode, "6-digit code",
                            keyboardType = KeyboardType.NumberPassword,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = viewModel::cancelEmailVerify) { Text("Cancel", color = Finora.Muted) }
                            TextButton(onClick = viewModel::sendEmailCode, enabled = !state.emailVerify.busy) { Text("Resend", color = Finora.Accent) }
                            TextButton(onClick = viewModel::confirmEmail, enabled = !state.emailVerify.busy) { Text("Confirm", color = Finora.Accent) }
                        }
                    }
                    ErrorText(state.emailVerify.error)
                    u.phone?.let { ContactRow(Icons.Outlined.PhoneAndroid, "Mobile", prettyPhone(it), verified = u.phoneVerified) }
                    NavRow(Icons.Outlined.Password, "Change password", "Signs out your other devices", onChangePassword)
                }
            }

            Appearance(state.themeMode, state.accent, viewModel::setThemeMode, viewModel::setAccent)

            GlassCard(Modifier.fillMaxWidth()) {
                SectionTitle("Privacy")
                Spacer(Modifier.height(4.dp))
                ToggleRow("Hide amounts", "Mask figures on every screen", state.hideAmounts, onChange = viewModel::setHideAmounts)
                state.consents.forEach { consent ->
                    ToggleRow(
                        title = when (consent.purpose) {
                            "FORM16_TRAINING" -> "Help improve Form 16 reading"
                            "PRODUCT_ANALYTICS" -> "Share anonymous usage"
                            else -> consent.purpose
                        },
                        subtitle = consent.description,
                        checked = consent.granted,
                    ) { on ->
                        if (on && consent.purpose == "FORM16_TRAINING") askTraining = true
                        else viewModel.setConsent(consent.purpose, on)
                    }
                }
            }

            ErrorText(state.error)
            SecondaryButton("Sign out", Modifier.fillMaxWidth(), onClick = viewModel::signOut)
            SecondaryButton("Delete account", Modifier.fillMaxWidth(), color = Finora.Negative) { confirmDelete = true }

            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                FinoraMark(28.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Finora ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = Finora.Text)
                    Text("Finance made effortless.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
                }
            }
            Text(
                "Tax figures are estimates. Confirm with a Chartered Accountant or the e-filing portal before filing.",
                style = MaterialTheme.typography.bodySmall,
                color = Finora.Muted,
            )
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Finora.SurfaceRaised,
            title = { Text("Delete your account?") },
            text = { Text("Your profiles, bills, consents and any stored Form 16 copies are deleted. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.deleteAccount() }) { Text("Delete", color = Finora.Negative) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Finora.Text) } },
        )
    }
    if (askTraining) {
        Form16TrainingDialog(
            onAllow = { askTraining = false; viewModel.setConsent("FORM16_TRAINING", true) },
            onDismiss = { askTraining = false },
        )
    }
}

@Composable
private fun ContactRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    verified: Boolean,
    action: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            Text(value, style = MaterialTheme.typography.titleSmall, color = Finora.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Tag(if (verified) "Verified" else "Not verified", if (verified) Finora.Mint else Finora.Warning)
        }
        action()
    }
}

@Composable
private fun NavRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListRow(
        icon = icon, title = title, subtitle = subtitle, amount = "", onClick = onClick,
        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Finora.Muted) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KycScreen(onBack: () -> Unit, viewModel: KycViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val f = state.form
    var showDate by remember { mutableStateOf(false) }
    LaunchedEffect(state.saved) { if (state.saved) onBack() }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader("KYC details", subtitle = "Reviewed by the Finora team", onBack = onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.note?.let { Text("Reviewer note: $it", style = MaterialTheme.typography.bodySmall, color = Finora.Warning) }
            FinoraTextField(f.name, { v -> viewModel.edit { copy(name = v) } }, "Name as on PAN")
            ListRow(
                icon = Icons.Outlined.CalendarMonth,
                title = if (f.dateOfBirth.isBlank()) "Pick your date of birth" else prettyDate(f.dateOfBirth),
                subtitle = "Date of birth",
                amount = "",
                onClick = { showDate = true },
            )
            FinoraTextField(f.phone, { v -> viewModel.edit { copy(phone = v.filter(Char::isDigit).take(10)) } }, "Mobile number", keyboardType = KeyboardType.Phone)
            val pan = panHint(f.pan, f.name, state.maskedPan, state.panCheck)
            FinoraTextField(
                f.pan, { v -> viewModel.edit { copy(pan = v.filter(Char::isLetterOrDigit).uppercase().take(10)) } }, "PAN",
                supporting = pan.text,
                supportingColor = when (pan) {
                    is PanHint.Good -> Finora.Mint
                    is PanHint.Warning -> Finora.Warning
                    else -> null
                },
                isError = pan is PanHint.Problem,
                trailing = when {
                    pan is PanHint.Good -> { { Icon(Icons.Outlined.CheckCircle, null, tint = Finora.Mint) } }
                    f.pan.isBlank() && state.panCheck == "VERIFIED" -> { { Icon(Icons.Filled.Verified, "Verified", tint = Finora.Mint) } }
                    else -> null
                },
            )
            FinoraTextField(f.aadhaarLast4, { v -> viewModel.edit { copy(aadhaarLast4 = v.filter(Char::isDigit).take(4)) } }, "Aadhaar – last 4 digits (optional)", keyboardType = KeyboardType.Number)
            FinoraTextField(f.addressLine1, { v -> viewModel.edit { copy(addressLine1 = v) } }, "Address line 1")
            FinoraTextField(f.addressLine2, { v -> viewModel.edit { copy(addressLine2 = v) } }, "Address line 2 (optional)")
            FinoraTextField(
                f.pincode, viewModel::setPincode, "PIN code", keyboardType = KeyboardType.Number,
                supporting = when (val lookup = state.pinLookup) {
                    PinLookup.Idle -> "City and state fill in automatically"
                    PinLookup.Searching -> "Looking up…"
                    is PinLookup.Found -> "${lookup.district}, ${lookup.state}"
                    is PinLookup.Failed -> lookup.message
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FinoraTextField(f.city, { v -> viewModel.edit { copy(city = v) } }, "City", Modifier.weight(1f))
                FinoraTextField(f.state, { v -> viewModel.edit { copy(state = v) } }, "State", Modifier.weight(1f))
            }
            Text("Saving sends your KYC for review again.", style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            ErrorText(state.error)
        }
        Row(Modifier.navigationBarsPadding().padding(20.dp)) {
            PrimaryButton("Save KYC", Modifier.fillMaxWidth(), loading = state.saving, onClick = viewModel::save)
        }
    }

    if (showDate) {
        val initial = runCatching { LocalDate.parse(f.dateOfBirth) }.getOrNull() ?: LocalDate.of(1990, 1, 1)
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.edit { copy(dateOfBirth = date.toString()) }
                    }
                    showDate = false
                }) { Text("OK", color = Finora.Accent) }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel", color = Finora.Text) } },
        ) { DatePicker(pickerState) }
    }
}
