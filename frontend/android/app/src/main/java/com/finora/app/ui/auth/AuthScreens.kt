package com.finora.app.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.IconBadge
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.theme.Finora

@Composable
fun FinoraMark(size: Dp = 72.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1B6B55), Finora.Background)), radius = s / 2)
        val stroke = Stroke(width = s * 0.085f, cap = StrokeCap.Round)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(s * 0.39f, s * 0.70f)
            lineTo(s * 0.39f, s * 0.30f)
            lineTo(s * 0.62f, s * 0.30f)
            moveTo(s * 0.39f, s * 0.50f)
            lineTo(s * 0.54f, s * 0.50f)
        }
        drawPath(path, Finora.Mint, style = stroke)
        val trend = androidx.compose.ui.graphics.Path().apply {
            moveTo(s * 0.56f, s * 0.69f)
            lineTo(s * 0.63f, s * 0.58f)
            lineTo(s * 0.67f, s * 0.62f)
            lineTo(s * 0.73f, s * 0.50f)
        }
        drawPath(trend, Finora.MintSoft, style = Stroke(width = s * 0.04f, cap = StrokeCap.Round))
        drawCircle(Finora.Mint.copy(alpha = 0.35f), radius = s / 2, style = Stroke(1.5f), center = Offset(s / 2, s / 2))
    }
}

@Composable
fun WelcomeScreen(onCreate: () -> Unit, onSignIn: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        Spacer(Modifier.weight(0.6f))
        FinoraMark(84.dp)
        Spacer(Modifier.height(28.dp))
        Text("Finora", style = MaterialTheme.typography.displaySmall, color = Finora.Text)
        Spacer(Modifier.height(6.dp))
        Text("Finance made effortless.", style = MaterialTheme.typography.titleLarge, color = Finora.Mint)
        Spacer(Modifier.height(14.dp))
        Text(
            "Load your Form 16, add your bills, and see exactly how much income tax you owe and can still save.",
            style = MaterialTheme.typography.bodyLarge,
            color = Finora.Muted,
        )
        Spacer(Modifier.height(32.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            Feature(Icons.Outlined.Bolt, "Old vs new regime", "Both worked out for you, with the cheaper one picked.")
            Spacer(Modifier.height(14.dp))
            Feature(Icons.Outlined.Savings, "Find unused deductions", "80C, NPS, health insurance, HRA and more.")
            Spacer(Modifier.height(14.dp))
            Feature(Icons.Outlined.Lock, "Private by default", "PAN encrypted. Nothing kept for training unless you allow it.")
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton("Get started", Modifier.fillMaxWidth(), onClick = onCreate)
        Spacer(Modifier.height(12.dp))
        SecondaryButton("I already have an account", Modifier.fillMaxWidth(), onClick = onSignIn)
    }
}

@Composable
private fun Feature(icon: ImageVector, title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
        }
    }
}

@Composable
fun AuthScreen(signUp: Boolean, onBack: () -> Unit, onSwitch: () -> Unit, viewModel: AuthViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader(
            title = if (signUp) "Create account" else "Welcome back",
            subtitle = if (signUp) "It takes less than a minute" else "Sign in to Finora",
            onBack = onBack,
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            if (signUp) {
                FinoraTextField(state.name, { v -> viewModel.update { copy(name = v) } }, "Full name")
            }
            FinoraTextField(
                state.username, { v -> viewModel.update { copy(username = v) } }, "Username",
                supporting = if (signUp) "Letters, digits, dots, dashes or underscores" else null,
            )
            if (signUp) {
                FinoraTextField(
                    state.email, { v -> viewModel.update { copy(email = v) } }, "Email (optional)",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                )
            }
            FinoraTextField(
                state.password, { v -> viewModel.update { copy(password = v) } }, "Password", password = true,
                supporting = if (signUp) "At least 8 characters" else null,
            )
            ErrorText(state.error)
        }
        Column(Modifier.navigationBarsPadding().padding(20.dp)) {
            PrimaryButton(
                if (signUp) "Create account" else "Sign in",
                Modifier.fillMaxWidth(),
                loading = state.busy,
            ) { viewModel.submit(signUp) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = onSwitch) {
                    Text(
                        if (signUp) "Already have an account? Sign in" else "New to Finora? Create an account",
                        color = Finora.Mint,
                    )
                }
            }
        }
    }
}
