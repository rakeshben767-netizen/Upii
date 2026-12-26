package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MerchantSettings
import com.example.data.PaymentLink
import com.example.data.PlanStatus
import com.example.data.TRIAL_DURATION_DAYS
import com.example.data.TRIAL_MAX_LINKS
import com.example.data.UserProfile
import com.example.data.YEARLY_PLAN_PAISE
import com.example.domain.LocalizedCopy
import com.example.domain.PayLiteEngine
import com.example.domain.SUPPORTED_LANGUAGES
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoreScreen(
    profile: UserProfile?,
    settings: MerchantSettings,
    links: List<PaymentLink>,
    languageCode: String,
    nowEpochMs: Long,
    copy: LocalizedCopy,
    onSelectLanguage: (String) -> Unit,
    onSaveMyUpi: (upiId: String, payeeName: String) -> Unit,
    onSubmitSubscriptionUtr: (String) -> Unit,
    onOpenSetupWizard: () -> Unit,
    onOpenPrivacyPage: () -> Unit,
    onDisconnectGmail: () -> Unit,
    onReportLink: (String) -> Unit,
    onSignOut: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var legalDialog by remember { mutableStateOf<String?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportLinkId by remember { mutableStateOf("") }
    var showIntegrationSnippets by remember { mutableStateOf(false) }
    var showRenewalForm by remember { mutableStateOf(false) }
    var subUtr by remember { mutableStateOf("") }

    var myUpi by remember(profile?.upiId) { mutableStateOf(profile?.upiId.orEmpty()) }
    var myBusiness by remember(profile?.businessName, profile?.payeeName) {
        mutableStateOf(profile?.effectiveBusinessName.orEmpty())
    }

    val daysLeft = profile?.daysUntilPlanExpiry(nowEpochMs)
    val usedCount = (profile?.trialLinksUsed ?: 0L).coerceAtLeast(0L)
    val isActiveSub = profile?.parsedPlanStatus == PlanStatus.ACTIVE || profile?.isOwner == true
    val initials = remember(profile?.effectiveBusinessName, profile?.displayName) {
        (profile?.displayName.orEmpty().ifBlank { profile?.effectiveBusinessName.orEmpty() })
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "PL" }
    }

    legalDialog?.let { title ->
        AlertDialog(
            onDismissRequest = { legalDialog = null },
            title = { Text(title) },
            text = {
                Text(
                    when (title) {
                        "Terms" -> "PayLite is a direct UPI billing & verification tool, not a licensed payment gateway. Money moves straight from payer to your UPI ID. Merchants must verify bank credits before delivering goods or services."
                        "Refund Policy" -> "Because PayLite never holds or routes funds, order refunds are handled directly by the seller. For ₹499/year software license questions, contact support."
                        else -> "Email: ${settings.supportEmail}\nPhone: ${settings.supportPhone.ifBlank { "Not configured" }}\nWhatsApp: ${settings.whatsappNumber.ifBlank { "Not configured" }}"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = { TextButton(onClick = { legalDialog = null }) { Text("Close") } }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report a Payment Link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the link ID (e.g. lnk_abc123) if a payment link looks suspicious or abusive.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reportLinkId,
                        onValueChange = { reportLinkId = it.trim() },
                        label = { Text("Link ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("report_link_id_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reportLinkId.isNotBlank()) {
                            onReportLink(reportLinkId)
                            reportLinkId = ""
                            showReportDialog = false
                        }
                    },
                    enabled = reportLinkId.isNotBlank()
                ) { Text("Report") }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text("Cancel") } }
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Luxury Merchant Profile Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(DeepEmerald, EmeraldPrimary)))
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    initials,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            Column {
                                Text(
                                    profile?.displayName.orEmpty().ifBlank { "PayLite Merchant" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    profile?.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.height(48.dp).testTag("sign_out_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = "Sign out", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Exit")
                        }
                    }
                }
            }

            // Required Setup & Read-Only Gmail Connection
            item {
                val upiOk = profile?.hasValidUpi == true
                val bizOk = profile?.hasBusinessName == true
                val gmailOk = profile?.isGmailConnected == true
                val bank = profile?.parsedBank
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.MailOutline, contentDescription = null, tint = EmeraldPrimary)
                            Text("Setup & Bank Alerts", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        StatusCheckRow("Business name (${profile?.effectiveBusinessName.orEmpty()})", bizOk)
                        StatusCheckRow("UPI ID (${profile?.upiId.orEmpty().ifBlank { "Not set" }})", upiOk)
                        StatusCheckRow(
                            if (gmailOk) "Gmail read-only: ${profile?.gmailConnectedEmail}" else "Connect Gmail (read-only)",
                            gmailOk
                        )
                        if (bank != null) {
                            Text(
                                "Allowed bank sender: ${bank.senderAddresses.first()} (DKIM: ${bank.dkimDomain})",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onOpenSetupWizard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("more_open_wizard_btn")
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Configure Setup Wizard")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenPrivacyPage,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("more_privacy_btn")
                            ) { Text("Gmail Privacy") }
                            if (gmailOk) {
                                OutlinedButton(
                                    onClick = onDisconnectGmail,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("more_disconnect_gmail_btn")
                                ) { Text("Disconnect") }
                            }
                        }
                    }
                }
            }

            // Quick UPI & Business Editor
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Business & UPI Profile", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        OutlinedTextField(
                            value = myBusiness,
                            onValueChange = { myBusiness = it },
                            label = { Text("Business / Payee Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = myUpi,
                            onValueChange = { myUpi = it.trim() },
                            label = { Text("Direct UPI ID") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onSaveMyUpi(myUpi, myBusiness) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp).testTag("more_save_upi_btn")
                        ) {
                            Text("Save Changes")
                        }
                    }
                }
            }

            // Subtle Subscription Status & Free Usage Quota (NO Pricing Page!)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Account Status", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Surface(color = MintContainer, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = if (isActiveSub) "ACTIVE" else "FREE LIMIT",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OnMintContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isActiveSub && daysLeft != null) {
                                "₹499/year active • $daysLeft days remaining • 0% commission"
                            } else {
                                copy.subscriptionHeadline
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isActiveSub) {
                            val progress = (usedCount.toFloat() / TRIAL_MAX_LINKS.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                color = EmeraldPrimary,
                                trackColor = MintContainer,
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                "Free quota: $usedCount / $TRIAL_MAX_LINKS links used ($TRIAL_DURATION_DAYS-day window)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { showRenewalForm = !showRenewalForm },
                            modifier = Modifier.testTag("toggle_renewal_form_btn")
                        ) {
                            Text(if (showRenewalForm) "Hide renewal details" else "Activate / Renew (₹499/yr)")
                        }
                        AnimatedVisibility(visible = showRenewalForm) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                HorizontalDivider()
                                Text(
                                    "Send ₹499 directly to ${settings.upiId} (${settings.payeeName}) and enter the 12-digit UTR for verification.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                OutlinedButton(
                                    onClick = {
                                        val uri = PayLiteEngine.buildUpiDeepLink(settings.upiId, settings.payeeName, YEARLY_PLAN_PAISE, "PAYLITE499")
                                        if (!ShareHelper.launchUpiApp(context, uri)) {
                                            onToast("Pay ₹499 to ${settings.upiId} in your UPI app")
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) { Text("Pay ₹499 via UPI App") }
                                OutlinedTextField(
                                    value = subUtr,
                                    onValueChange = { subUtr = it.filter(Char::isDigit).take(12) },
                                    label = { Text("12-digit UTR number") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        onSubmitSubscriptionUtr(subUtr)
                                        subUtr = ""
                                    },
                                    enabled = PayLiteEngine.isValidUtr(subUtr),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) { Text("Submit UTR for Activation") }
                            }
                        }
                    }
                }
            }

            // Website & App Integration (Zero-API Razorpay Popup first + optional backend API/webhooks)
            item {
                val apiHint = profile?.apiKeyPreview.orEmpty().ifBlank { settings.apiKeyHint }
                val whHint = profile?.webhookSecretPreview.orEmpty().ifBlank { settings.webhookSecretHint }
                val upiForCode = profile?.upiId.orEmpty().ifBlank { settings.upiId }
                val bizForCode = profile?.effectiveBusinessName?.ifBlank { "PayLite" } ?: "PayLite"
                val samplePrices = remember { listOf(250L, 473L, 600L, 449L, 299L) }
                val zeroApiSnippet = remember(upiForCode, bizForCode, profile?.brandColorHex) {
                    PayLiteEngine.buildZeroApiRazorpayWebsiteSnippet(
                        upiId = upiForCode,
                        businessName = bizForCode,
                        brandColorHex = profile?.brandColorHex ?: "#009B5A",
                        samplePricesRupees = samplePrices
                    )
                }
                val payJsSnippet = remember(bizForCode, apiHint) {
                    PayLiteEngine.buildDynamicMultiPricePayJsSnippet(
                        businessName = bizForCode,
                        apiKeyHint = apiHint,
                        samplePricesRupees = samplePrices
                    )
                }
                val iframeSnippet = remember { PayLiteEngine.buildDynamicMultiPriceIframeSnippet(samplePrices) }
                val androidSnippet = remember(upiForCode, bizForCode, apiHint) {
                    PayLiteEngine.buildDynamicAndroidAppSnippet(
                        upiId = upiForCode,
                        businessName = bizForCode,
                        apiKeyHint = apiHint,
                        samplePricesRupees = samplePrices
                    )
                }
                val webhookSnippet = remember(whHint) { PayLiteEngine.buildWebhookVerifySnippet(whHint) }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.Code, contentDescription = null, tint = EmeraldPrimary)
                                Text("Dynamic Web & App Code", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            TextButton(onClick = { showIntegrationSnippets = !showIntegrationSnippets }) {
                                Text(if (showIntegrationSnippets) "Hide" else "View")
                            }
                        }
                        Text(
                            "Zero-API Razorpay popup works immediately on Netlify/HTML for ANY price ₹1 – ₹1,00,00,00,000. No server or API key needed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AnimatedVisibility(visible = showIntegrationSnippets) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SnippetBox(title = "Website: Zero-API Razorpay Popup (Recommended)", code = zeroApiSnippet) {
                                    ShareHelper.copyText(context, "PayLite Zero-API Popup", zeroApiSnippet)
                                    onToast("Zero-API Razorpay popup copied")
                                }
                                SnippetBox(title = "App: Zero-API Kotlin Multi-Price", code = androidSnippet) {
                                    ShareHelper.copyText(context, "Android Kotlin", androidSnippet)
                                    onToast("Kotlin multi-price snippet copied")
                                }
                                SnippetBox(title = "Optional Server: /pay.js Multi-Price", code = payJsSnippet) {
                                    ShareHelper.copyText(context, "Dynamic pay.js", payJsSnippet)
                                    onToast("Optional pay.js snippet copied")
                                }
                                SnippetBox(title = "Optional Server: <iframe> Widget", code = iframeSnippet) {
                                    ShareHelper.copyText(context, "Dynamic iframe", iframeSnippet)
                                    onToast("Optional iframe snippet copied")
                                }
                                SnippetBox(title = "Optional Server: Webhook HMAC Verify", code = webhookSnippet) {
                                    ShareHelper.copyText(context, "Webhook Verify", webhookSnippet)
                                    onToast("Webhook verifier copied")
                                }
                            }
                        }
                    }
                }
            }

            // 13 Indian Languages + Urdu RTL
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Language, contentDescription = null, tint = EmeraldPrimary)
                            Text("Language (13 Languages)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SUPPORTED_LANGUAGES.forEach { lang ->
                                FilterChip(
                                    selected = languageCode == lang.code,
                                    onClick = { onSelectLanguage(lang.code) },
                                    label = { Text(lang.nativeName) },
                                    modifier = Modifier.testTag("lang_${lang.code}")
                                )
                            }
                        }
                    }
                }
            }

            // Support, Legal & Report Link
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = EmeraldPrimary)
                            Text("Support & Legal", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        Button(
                            onClick = {
                                val phone = settings.whatsappNumber.ifBlank { "919999999999" }
                                ShareHelper.openWhatsAppShare(context, "Hi PayLite Support, I need help with my account.", phone)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("WhatsApp Support", fontWeight = FontWeight.SemiBold)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Terms", "Privacy", "Refund Policy", "Contact").forEach { page ->
                                OutlinedButton(
                                    onClick = {
                                        if (page == "Privacy") onOpenPrivacyPage() else legalDialog = page
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) { Text(page) }
                            }
                            OutlinedButton(
                                onClick = { showReportDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(6.dp))
                                Text("Report Link", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Text(
                            text = copy.subscriptionDisclaimer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StatusCheckRow(label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SnippetBox(
    title: String,
    code: String,
    onCopy: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                TextButton(onClick = onCopy) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy $title", modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
            }
            Text(
                text = code,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
