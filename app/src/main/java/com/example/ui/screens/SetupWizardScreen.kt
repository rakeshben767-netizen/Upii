package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BankConfig
import com.example.data.UserProfile
import com.example.domain.PayLiteEngine
import com.example.ui.components.InfoBanner
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

private val BRAND_SWATCHES = listOf(
    "#0B3B2E" to "Emerald",
    "#1D4ED8" to "Royal Blue",
    "#7C2D12" to "Terracotta",
    "#4C1D95" to "Indigo",
    "#0F172A" to "Slate",
)

fun parseBrandColorSafe(hex: String, fallback: Color = Color(0xFF0B3B2E)): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex.trim()))
    } catch (_: Exception) {
        fallback
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    profile: UserProfile?,
    isBusy: Boolean,
    onClose: () -> Unit,
    onSaveStep1: (businessName: String, upiId: String, brandColorHex: String, onDone: () -> Unit) -> Unit,
    onSaveStep2BankAndGmail: (bank: BankConfig, gmailEmail: String, onDone: () -> Unit) -> Unit,
    onDisconnectGmail: () -> Unit,
    onSaveStep3Developer: (webhookUrl: String, rotateKeys: Boolean, onDone: () -> Unit) -> Unit,
    onStartTestPayment: () -> Unit,
    onOpenPrivacyPage: () -> Unit,
    onToast: (String) -> Unit,
) {
    BackHandler { onClose() }
    val context = LocalContext.current

    var step by remember { mutableIntStateOf((profile?.setupStep?.toInt() ?: 1).coerceIn(1, 4)) }
    var businessName by remember(profile?.businessName, profile?.payeeName) {
        mutableStateOf(profile?.effectiveBusinessName.orEmpty().ifBlank { "My Store" })
    }
    var upiId by remember(profile?.upiId) {
        mutableStateOf(profile?.upiId.orEmpty())
    }
    var brandColorHex by remember(profile?.brandColorHex) {
        mutableStateOf(profile?.brandColorHex?.ifBlank { "#0B3B2E" } ?: "#0B3B2E")
    }
    var selectedBank by remember(profile?.selectedBankCode) {
        mutableStateOf(profile?.parsedBank ?: BankConfig.HDFC)
    }
    var gmailInput by remember(profile?.gmailConnectedEmail, profile?.email) {
        mutableStateOf(profile?.gmailConnectedEmail?.ifBlank { profile.email } ?: "")
    }
    var webhookUrl by remember(profile?.webhookUrl) {
        mutableStateOf(profile?.webhookUrl.orEmpty().ifBlank { "https://yourstore.com/webhooks/paylite" })
    }

    val accentColor = remember(brandColorHex) { parseBrandColorSafe(brandColorHex) }
    val apiKeyPreview = profile?.apiKeyPreview?.ifBlank { "pl_live_••••7b21" } ?: "pl_live_••••7b21"
    val webhookSecretPreview = profile?.webhookSecretPreview?.ifBlank { "whsec_••••9a4f" } ?: "whsec_••••9a4f"
    val payJsSnippet = remember(businessName, apiKeyPreview) {
        PayLiteEngine.buildGatewayPayJsSnippet(
            businessName = businessName,
            apiKeyHint = apiKeyPreview,
            amountPaise = 49900L,
            orderToken = "tok_server_signed_order"
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Gateway Setup Wizard", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("Step $step of 4", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("wizard_close_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close setup wizard")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenPrivacyPage, modifier = Modifier.testTag("wizard_privacy_btn")) {
                        Icon(Icons.Outlined.PrivacyTip, contentDescription = "Gmail privacy details")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    LinearProgressIndicator(
                        progress = { step / 4f },
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("1. UPI", "2. Gmail", "3. Code", "4. Test").forEachIndexed { idx, label ->
                            val idxStep = idx + 1
                            FilterChip(
                                selected = step == idxStep,
                                onClick = { step = idxStep },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wizard_step_chip_$idxStep")
                            )
                        }
                    }
                }

                item {
                    AnimatedContent(targetState = step, label = "wizard_step") { current ->
                        when (current) {
                            1 -> Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Outlined.Storefront, contentDescription = null, tint = accentColor)
                                        Text("Business Name & UPI ID", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        "Buyers see your business name, brand color, and direct UPI ID inside the checkout sheet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = businessName,
                                        onValueChange = { businessName = it },
                                        label = { Text("Business / Store Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("wizard_business_name_input")
                                    )
                                    OutlinedTextField(
                                        value = upiId,
                                        onValueChange = { upiId = it },
                                        label = { Text("Your UPI ID (e.g. myshop@okicici)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("wizard_upi_input")
                                    )
                                    Text("Checkout Brand Color", style = MaterialTheme.typography.labelLarge)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        BRAND_SWATCHES.forEach { (hex, name) ->
                                            val swatchColor = parseBrandColorSafe(hex)
                                            val selected = brandColorHex.equals(hex, ignoreCase = true)
                                            Surface(
                                                shape = CircleShape,
                                                color = swatchColor,
                                                border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(40.dp)
                                                    .clickable { brandColorHex = hex }
                                                    .testTag("wizard_color_$name")
                                            ) {
                                                if (selected) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Rounded.Check, contentDescription = "$name selected", tint = Color.White, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { onSaveStep1(businessName, upiId, brandColorHex) { step = 2 } },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step1_next_btn")
                                    ) {
                                        Text("Save & Continue to Gmail")
                                    }
                                }
                            }

                            2 -> Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Outlined.AccountBalance, contentDescription = null, tint = accentColor)
                                        Text("Connect Gmail & Choose Bank", style = MaterialTheme.typography.titleMedium)
                                    }
                                    InfoBanner(
                                        text = "Read-only access (gmail.readonly): only emails from your chosen bank's sender addresses are checked for amount, 12-digit UTR & timestamp. Live background polling requires deploying the backend server & Google OAuth setup.",
                                        icon = Icons.Outlined.Security,
                                        containerColor = AmberContainer,
                                        contentColor = OnAmberContainer
                                    )
                                    Text("Select Your Alert Bank", style = MaterialTheme.typography.labelLarge)
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        BankConfig.entries.forEach { bank ->
                                            val isSelected = selectedBank == bank
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = if (isSelected) MintContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { selectedBank = bank }
                                                    .testTag("wizard_bank_${bank.code}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(bank.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                                        Text(
                                                            "DKIM: ${bank.dkimDomain} • ${bank.senderAddresses.first()}",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                            color = if (isSelected) OnMintContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (isSelected) {
                                                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = accentColor)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = gmailInput,
                                        onValueChange = { gmailInput = it },
                                        label = { Text("Gmail receiving bank alerts") },
                                        leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("wizard_gmail_input")
                                    )
                                    val gmailState = profile?.gmailConnectionState ?: "DISCONNECTED"
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (gmailState == "DISCONNECTED") MaterialTheme.colorScheme.surfaceVariant else MintContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = when (gmailState) {
                                                    "CONNECTED" -> "Connected: ${profile?.gmailConnectedEmail}"
                                                    "PENDING_BACKEND" -> "Configured (awaiting OAuth backend): ${profile?.gmailConnectedEmail}"
                                                    else -> "Gmail: Disconnected"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (gmailState == "DISCONNECTED") MaterialTheme.colorScheme.onSurfaceVariant else OnMintContainer,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (gmailState != "DISCONNECTED") {
                                                TextButton(
                                                    onClick = onDisconnectGmail,
                                                    modifier = Modifier.testTag("wizard_disconnect_gmail_btn")
                                                ) {
                                                    Icon(Icons.Outlined.LinkOff, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Disconnect", color = ErrorCrimson)
                                                }
                                            }
                                        }
                                    }
                                    TextButton(onClick = onOpenPrivacyPage, modifier = Modifier.testTag("wizard_open_privacy_text_btn")) {
                                        Icon(Icons.Outlined.PrivacyTip, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Read Privacy Page: What emails are read?")
                                    }
                                    Button(
                                        onClick = { onSaveStep2BankAndGmail(selectedBank, gmailInput) { step = 3 } },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step2_next_btn")
                                    ) {
                                        Text("Save Bank & Continue to Website Code")
                                    }
                                }
                            }

                            3 -> Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Outlined.Code, contentDescription = null, tint = accentColor)
                                        Text("Website Integration Code", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        "Secrets never live in client apps. Generate/store the real API key & HMAC webhook secret in your server Secrets panel; masked previews are shown below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = webhookUrl,
                                        onValueChange = { webhookUrl = it },
                                        label = { Text("Webhook Endpoint URL") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("wizard_webhook_url_input")
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("API Key Preview: $apiKeyPreview", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono))
                                            Text("Webhook Secret:  $webhookSecretPreview", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono))
                                            Text("Signature: X-Signature = HMAC-SHA256(timestamp.rawBody)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { onSaveStep3Developer(webhookUrl, true) {} },
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("wizard_rotate_keys_btn")
                                        ) {
                                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("New Previews")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                ShareHelper.copyText(context, "PayLite API Preview", "API_KEY_HINT=$apiKeyPreview\nWEBHOOK_SECRET_HINT=$webhookSecretPreview")
                                                onToast("Copied masked credential references")
                                            },
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy Hints")
                                        }
                                    }
                                    HorizontalDivider()
                                    Text("/pay.js Modal Snippet", style = MaterialTheme.typography.labelLarge)
                                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            payJsSnippet,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            ShareHelper.copyText(context, "PayLite /pay.js Snippet", payJsSnippet)
                                            onToast("Copied /pay.js snippet!")
                                        },
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wizard_copy_payjs_btn")
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy /pay.js Snippet")
                                    }
                                    Button(
                                        onClick = { onSaveStep3Developer(webhookUrl, false) { step = 4 } },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wizard_step3_next_btn")
                                    ) {
                                        Text("Save & Go to Test Payment")
                                    }
                                }
                            }

                            else -> Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("Ready for a Test Payment", style = MaterialTheme.typography.titleMedium)
                                    Surface(
                                        color = MintContainer,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(businessName.ifBlank { "My Store" }, style = MaterialTheme.typography.titleSmall, color = OnMintContainer, fontWeight = FontWeight.Bold)
                                            Text("UPI ID: ${upiId.ifBlank { "Configure in Step 1" }}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), color = OnMintContainer)
                                            Text("Bank: ${selectedBank.displayName} (DKIM ${selectedBank.dkimDomain})", style = MaterialTheme.typography.bodySmall, color = OnMintContainer)
                                            Text("Unique paise offset active: e.g. ₹10.01 / ₹10.02", style = MaterialTheme.typography.labelSmall, color = OnMintContainer)
                                        }
                                    }
                                    Text(
                                        "Tap below to open your branded checkout modal with GPay, PhonePe, Paytm buttons, live QR, countdown, and an interactive bank-email verifier to test Auto-PAID vs Under Review.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = onStartTestPayment,
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("wizard_launch_test_payment_btn")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Make a Test Payment (₹10 + unique paise)")
                                    }
                                    OutlinedButton(
                                        onClick = onClose,
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Text("Finish & Return to Store")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
