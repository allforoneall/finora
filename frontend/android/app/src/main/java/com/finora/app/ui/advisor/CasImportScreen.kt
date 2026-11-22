package com.finora.app.ui.advisor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.ui.platform.LocalUriHandler
import com.finora.app.ui.components.Chip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.finora.app.data.api.CasImport
import com.finora.app.ui.components.ErrorText
import com.finora.app.ui.components.FinoraTextField
import com.finora.app.ui.components.GlassCard
import com.finora.app.ui.components.ListRow
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.ScreenHeader
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.components.SectionTitle
import com.finora.app.ui.theme.Finora
import com.finora.app.ui.util.prettyDate
import com.finora.app.ui.util.rupees

@Composable
fun CasImportScreen(cas: CasState, viewModel: PortfolioViewModel, saving: Boolean, saveError: String?, onClose: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.pickCas(uri)
    }
    val choose = { picker.launch(arrayOf("application/pdf")) }
    val preview = cas.preview

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Import from CAS", subtitle = "Your mutual funds, with every purchase date", onBack = onClose)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (preview == null) {
                HowToGetCas()
                if (cas.locked) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        SectionTitle("This PDF is locked")
                        Spacer(Modifier.height(8.dp))
                        FinoraTextField(
                            cas.password, viewModel::setCasPassword, "PDF password",
                            keyboardType = KeyboardType.Password, password = true,
                            supporting = "The password you chose on the CAMS form.",
                        )
                    }
                }
                ErrorText(cas.error)
                Text(
                    "The PDF is read once and not kept. Your PAN, name and contact details are not saved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Finora.Muted,
                )
            } else {
                Preview(preview, viewModel)
                ErrorText(saveError)
            }
            Spacer(Modifier.height(16.dp))
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                preview != null -> {
                    SecondaryButton("Choose another", Modifier.weight(1f)) { viewModel.cancelCas(); choose() }
                    val count = preview.holdings.size
                    PrimaryButton(
                        if (count == 0) "Nothing to add" else "Add $count fund${if (count == 1) "" else "s"}",
                        Modifier.weight(1f), enabled = count > 0, loading = saving,
                    ) { viewModel.confirmCas(onClose) }
                }
                cas.locked -> {
                    SecondaryButton("Choose another", Modifier.weight(1f)) { viewModel.cancelCas(); choose() }
                    PrimaryButton("Open", Modifier.weight(1f), enabled = cas.password.isNotBlank(), loading = cas.reading, onClick = viewModel::readCas)
                }
                else -> PrimaryButton("Choose CAS PDF", Modifier.fillMaxWidth(), loading = cas.reading, onClick = choose)
            }
        }
    }
}

private const val CAMS_CAS_URL = "https://www.camsonline.com/Investors/Statements/Consolidated-Account-Statement"

@Composable
private fun HowToGetCas() {
    val uriHandler = LocalUriHandler.current
    GlassCard(Modifier.fillMaxWidth()) {
        SectionTitle("Get your statement")
        Spacer(Modifier.height(10.dp))
        Step(1, "Open the CAMS statement page:")
        Chip("Open camsonline.com", icon = Icons.AutoMirrored.Outlined.OpenInNew, modifier = Modifier.padding(start = 22.dp, bottom = 12.dp),
            onClick = { uriHandler.openUri(CAMS_CAS_URL) })
        Step(2, "Statement type: Detailed. Period: Specific Period, from a date before your first investment (e.g. 01-Jan-2000) to today.")
        Step(3, "Enter the email registered with your funds and your PAN, then choose a password and submit.")
        Step(4, "The PDF comes to that email. Its password is the one you chose on the form. Save it to this phone and choose it below.")
        Spacer(Modifier.height(6.dp))
        Text(
            "One statement covers funds with both CAMS and KFintech. Shares in your demat account aren't included; add those by hand.",
            style = MaterialTheme.typography.bodySmall,
            color = Finora.Muted,
        )
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(Modifier.padding(bottom = 10.dp)) {
        Text("$number.", style = MaterialTheme.typography.titleSmall, color = Finora.AccentSoft)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Finora.Text)
    }
}

@Composable
private fun Preview(preview: CasImport, viewModel: PortfolioViewModel) {
    GlassCard(Modifier.fillMaxWidth(), hero = true) {
        val count = preview.holdings.size
        Text(
            "Found $count fund${if (count == 1) "" else "s"}",
            style = MaterialTheme.typography.bodySmall,
            color = Finora.Muted,
        )
        Text(rupees(preview.holdings.sumOf { it.value }), style = MaterialTheme.typography.displaySmall, color = Finora.Text)
        if (preview.from != null && preview.to != null) {
            Text(
                "Statement ${prettyDate(preview.from)} – ${prettyDate(preview.to)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Finora.AccentSoft,
            )
        }
    }

    if (preview.holdings.isNotEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle("Check before adding")
            Text(
                "Funds you already have are replaced with the statement's version; everything else stays.",
                style = MaterialTheme.typography.bodySmall,
                color = Finora.Muted,
            )
            Spacer(Modifier.height(4.dp))
            preview.holdings.forEach { h ->
                val purchases = h.lots.size
                ListRow(
                    icon = Icons.Outlined.PieChart,
                    title = h.name,
                    subtitle = "${kindLabel(h.kind)} · $purchases purchase${if (purchases == 1) "" else "s"}",
                    amount = rupees(h.value),
                    caption = "${trim(h.units)} units" + if (viewModel.replaces(h)) " · replaces yours" else "",
                )
            }
        }
    }

    if (preview.skipped.isNotEmpty()) {
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle("Not imported")
            preview.skipped.forEach {
                Spacer(Modifier.height(10.dp))
                Text(it.name, style = MaterialTheme.typography.titleSmall, color = Finora.Text)
                Text(it.reason, style = MaterialTheme.typography.bodySmall, color = Finora.Muted)
            }
        }
    }

    WarningsCard(preview.warnings)
}
