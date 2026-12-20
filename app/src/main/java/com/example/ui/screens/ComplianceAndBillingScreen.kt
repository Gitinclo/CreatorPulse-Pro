package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.example.BuildConfig
import com.example.auth.findActivity
import com.example.billing.BillingUiSnapshot
import com.example.data.ProTier
import com.example.data.RightsLedgerEntry
import com.example.data.StudioClientSettings
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.StudioViewModel
import com.example.ui.StudioWorkspaceState
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.StatusBanner
import com.example.ui.components.StudioBadgeChip
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PhosphorMint
import com.example.ui.theme.StudioCarbonSlate
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioMidnightGraphite
import com.example.ui.theme.StudioObsidian

@OptIn(ExperimentalLayoutApi::class)
@UnstableApi
@Composable
fun ComplianceAndBillingScreen(
    workspace: StudioWorkspaceState,
    settings: StudioClientSettings,
    profile: UserProfile?,
    rightsState: UiState<List<RightsLedgerEntry>>,
    billingSnapshot: BillingUiSnapshot,
    effectiveTier: ProTier,
    viewModel: StudioViewModel,
    onSignOutAfterErasure: () -> Unit
) {
    val context = LocalContext.current
    var companionUrlInput by rememberSaveable(settings.companionBaseUrl) { mutableStateOf(settings.companionBaseUrl) }
    var showEraseDialog by remember { mutableStateOf(false) }

    if (workspace.dpdpExportJson != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDpdpExport() },
            title = { Text("India DPDP Portable Archive (JSON)") },
            text = {
                Text(
                    text = workspace.dpdpExportJson.take(2200),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissDpdpExport() }) {
                    Text("Close")
                }
            }
        )
    }

    if (showEraseDialog) {
        AlertDialog(
            onDismissRequest = { showEraseDialog = false },
            title = { Text("Confirm DPDP Right-to-Erasure") },
            text = {
                Text("This permanently deletes your Firestore projects, rights ledger, consent logs, cost records, and local cached exports.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEraseDialog = false
                        viewModel.eraseAllUserData(onErased = onSignOutAfterErasure)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioMagenta)
                ) {
                    Text("Erase All Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEraseDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (workspace.errorMessage != null) {
            item { StatusBanner(message = workspace.errorMessage, isError = true) }
        } else if (workspace.statusMessage != null) {
            item { StatusBanner(message = workspace.statusMessage, isSuccess = true) }
        }

        // 1. YPP Originality, COPPA & EU AI Act Art. 50
        item {
            val ypp = workspace.yppReport
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCarbonSlate),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioSectionHeader(
                        title = "YPP Originality & Policy Gate",
                        subtitle = "July 2025 Inauthentic Content + COPPA + EU AI Act Art. 50",
                        badge = if (ypp.monetizationEligible) "MONETIZABLE" else "NEEDS REVIEW",
                        badgeColor = if (ypp.monetizationEligible) PhosphorMint else AmberWarning
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricReadoutCard(
                            label = "Originality Score",
                            value = "${ypp.originalityScore} / 100",
                            accent = if (ypp.originalityScore >= 65) PhosphorMint else StudioMagenta,
                            icon = Icons.Rounded.Shield,
                            modifier = Modifier.weight(1f)
                        )
                        MetricReadoutCard(
                            label = "Ad Suitability",
                            value = if (ypp.adSuitabilityPassed) "PASSED" else "FLAGGED",
                            accent = if (ypp.adSuitabilityPassed) PhosphorMint else StudioMagenta,
                            icon = Icons.Rounded.Gavel,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ypp.findings.forEach { f ->
                        Text("• $f", style = MaterialTheme.typography.bodySmall)
                    }
                    ypp.recommendations.forEach { r ->
                        Text("→ $r", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("containsSyntheticMedia (YouTube Flag)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Required when AI visuals/voice resemble realistic scenes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = workspace.activeProject.containsSyntheticMedia,
                            onCheckedChange = {
                                viewModel.updateComplianceFlags(it, workspace.activeProject.selfDeclaredMadeForKids)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("COPPA selfDeclaredMadeForKids", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Sets COPPA children's content metadata before upload", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = workspace.activeProject.selfDeclaredMadeForKids,
                            onCheckedChange = {
                                viewModel.updateComplianceFlags(workspace.activeProject.containsSyntheticMedia, it)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("UK OSA / COPPA Creator Age Assured", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Account holder confirms adult creator eligibility", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = profile?.ageAssured ?: true,
                            onCheckedChange = { viewModel.updateUserAgeAssurance(it) }
                        )
                    }
                }
            }
        }

        // 2. Google Play Billing & Monetization
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCarbonSlate),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioSectionHeader(
                        title = "Play Billing Subscriptions",
                        subtitle = billingSnapshot.statusMessage,
                        badge = effectiveTier.title.uppercase(),
                        badgeColor = ElectricCyan
                    )

                    ProTier.entries.forEach { tier ->
                        val active = effectiveTier == tier
                        val displayPrice = billingSnapshot.formattedPricesByProductId[tier.productId] ?: tier.fallbackPriceUsd
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(if (active) ElectricCyan.copy(alpha = 0.12f) else StudioMidnightGraphite)
                                .border(
                                    1.dp,
                                    if (active) ElectricCyan else StudioHairlineBorder,
                                    MaterialTheme.shapes.medium
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tier.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                StudioBadgeChip(text = displayPrice, tint = if (active) PhosphorMint else ElectricCyan)
                            }
                            Text(tier.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (tier != ProTier.FREE && !active) {
                                Button(
                                    onClick = {
                                        val act = context.findActivity()
                                        if (act != null) viewModel.launchTierPurchase(act, tier)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = StudioObsidian
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("subscribe_${tier.productId}")
                                ) {
                                    Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Subscribe ($displayPrice)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.billingRepo.queryCatalogAndRestorePurchases() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("restore_purchases_button")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore Play Purchases")
                    }

                    // Strict debug-only entitlement override (completely stripped from Release builds)
                    if (BuildConfig.DEBUG) {
                        Text(
                            text = "DEBUG-ONLY Entitlement Preview (stripped in release)",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("FREE", "CREATOR_PRO", "STUDIO_TEAM").forEach { tierName ->
                                FilterChip(
                                    selected = settings.debugPreviewTier == tierName,
                                    onClick = { viewModel.setDebugPreviewTier(tierName) },
                                    label = { Text(tierName) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. India DPDP Consent, Companion Backend SSRF Guard & Erasure
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCarbonSlate),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StudioSectionHeader(
                        title = "India DPDP & Companion Security",
                        subtitle = "Granular biometric/voice consent, portable JSON export & SSRF URL guard"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric / Voice AI Processing Consent", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Logs immutable consent trail to Firestore /consent_logs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.biometricVoiceConsent,
                            onCheckedChange = { granted ->
                                viewModel.recordDpdpConsent(biometricVoiceConsent = granted, processorAccepted = true)
                            }
                        )
                    }

                    OutlinedTextField(
                        value = companionUrlInput,
                        onValueChange = { companionUrlInput = it },
                        label = { Text("Optional Companion Upload HTTPS URL (SSRF-Guarded)") },
                        placeholder = { Text("https://studio-api.yourdomain.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { viewModel.saveCompanionServerUrl(companionUrlInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_companion_url_button")
                    ) {
                        Text("Validate & Save Companion URL")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.exportDpdpUserData() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dpdp_export_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Data")
                        }
                        Button(
                            onClick = { showEraseDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioMagenta,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dpdp_erase_button")
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Erase Data")
                        }
                    }
                }
            }
        }

        // 4. Commercial-Rights Asset Ledger & C2PA Manifest
        item {
            StudioSectionHeader(
                title = "Commercial-Rights & C2PA Ledger",
                subtitle = "Append-only Firestore provenance hashes",
                badge = if (rightsState is UiState.Success) "${rightsState.data.size} ENTRIES" else "SYNCING"
            )
        }

        if (rightsState is UiState.Success) {
            items(rightsState.data.take(12), key = { it.id.ifBlank { it.hashCode().toString() } }) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(StudioCarbonSlate)
                        .border(1.dp, StudioHairlineBorder, MaterialTheme.shapes.medium)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StudioBadgeChip(text = entry.assetType, tint = ElectricCyan)
                        StudioBadgeChip(
                            text = if (entry.commercialRightsAttested) "RIGHTS ATTESTED" else "UNATTESTED",
                            tint = if (entry.commercialRightsAttested) PhosphorMint else AmberWarning
                        )
                    }
                    Text(entry.sourceModelOrLicense, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (entry.attributionNote.isNotBlank()) {
                        Text(entry.attributionNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (entry.assetSha256.isNotBlank()) {
                        Text("SHA-256: ${entry.assetSha256.take(24)}...", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    }
                }
            }
        }
    }
}
