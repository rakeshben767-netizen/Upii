package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.MerchantSettings
import com.example.data.PaymentLink
import com.example.data.PlanStatus
import com.example.data.UserProfile
import com.example.data.YEARLY_PLAN_PAISE
import com.example.domain.LocalizedCopy
import com.example.domain.PayLiteEngine
import com.example.domain.SUPPORTED_LANGUAGES
import com.example.ui.components.InfoBanner
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountScreen(
    isAdmin: Boolean,
    profile: UserProfile?,
    settings: MerchantSettings,
    links: List<PaymentLink>,
    languageCode: String,
    nowEpochMs: Long,
    copy: LocalizedCopy,
    onSelectLanguage: (String) -> Unit,
    onSaveMyUpi: (String, String) -> Unit,
    onSaveMerchantSettings: (MerchantSettings) -> Unit,
    onSubmitSubscriptionUtr: (String) -> Unit,
    onSignOut: () -> Unit,
    onToast: (String) -> Unit,
    onOpenSetupWizard: () -> Unit = {},
    onOpenPrivacyPage: () -> Unit = {},
    onDisconnectGmail: () -> Unit = {},
) {
    val context = LocalContext.current
    var legalDialog by remember { mutableStateOf<String?>(null) }
    var subUtr by remember { mutableStateOf("") }

    var myUpi by remember(profile?.upiId) { mutableStateOf(profile?.upiId.orEmpty()) }
    var myPayee by remember(profile?.payeeName) { mutableStateOf(profile?.payeeName.orEmpty().ifBlank { profile?.displayName.orEmpty() }) }

    var mUpi by remember(settings.upiId) { mutableStateOf(settings.upiId) }
    var mPayee by remember(settings.payeeName) { mutableStateOf(settings.payeeName) }
    var mAppName by remember(settings.appName) { mutableStateOf(settings.appName) }
    var mWhatsapp by remember(settings.whatsappNumber) { mutableStateOf(settings.whatsappNumber) }
    var mSupportEmail by remember(settings.supportEmail) { mutableStateOf(settings.supportEmail) }
    var mSenders by remember(settings.bankAlertSenders) { mutableStateOf(settings.bankAlertSenders) }

    val daysLeft = profile?.daysUntilPlanExpiry(nowEpochMs)

    legalDialog?.let { title ->
        AlertDialog(
            onDismissRequest = { legalDialog = null },
            title = { Text(title) },
            text = {
                Text(
                    when (title) {
                        "Terms" -> "PayLite is an experimental learning tool, not a licensed payment gateway. Funds move directly from payer to merchant UPI ID. Merchants must independently verify bank credits before fulfilling orders. Bank and UPI app limits apply."
                        "Privacy" -> "Google Sign-In authenticates your account. Orders, payment links, and settings are isolated per user in Firestore. PayLite never stores UPI PINs, bank passwords, or card numbers."
                        "Refund Policy" -> "Because PayLite never holds or routes funds, refunds for merchandise orders must be initiated directly by the merchant. The ₹599/year software plan can be reviewed by contacting owner support."
                        else -> "Support Email: ${settings.supportEmail}\nSupport Phone: ${settings.supportPhone.ifBlank { "Not set" }}\nWhatsApp: ${settings.whatsappNumber.ifBlank { "Not set" }}"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = { TextButton(onClick = { legalDialog = null }) { Text("Close") } }
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile Summary
            item {
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile?.displayName.orEmpty().ifBlank { "PayLite User" }, style = MaterialTheme.typography.titleLarge)
                            Text(profile?.email.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Surface(color = MintContainer, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    if (isAdmin) "OWNER ADMIN" else (profile?.planStatus ?: "TRIAL"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OnMintContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        OutlinedButton(onClick = onSignOut, modifier = Modifier.height(48.dp).testTag("sign_out_btn")) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }

            // Gateway Setup Wizard + Gmail Status
            item {
                val step1Done = PayLiteEngine.isValidUpiId(profile?.upiId.orEmpty())
                val gmailConnected = (profile?.gmailConnectionState ?: "DISCONNECTED") != "DISCONNECTED"
                val step2Done = gmailConnected
                val step3Done = profile?.apiKeyPreview?.isNotBlank() == true || links.isNotEmpty()
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Gateway Setup Wizard", style = MaterialTheme.typography.titleMedium)
                        ChecklistRow("1. Enter business name & UPI ID", step1Done)
                        ChecklistRow("2. Choose bank & Gmail (${profile?.parsedBank?.displayName ?: "HDFC"})", step2Done)
                        ChecklistRow("3. Copy /pay.js code & webhook secret preview", step3Done)
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onOpenSetupWizard,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("account_open_wizard_btn")
                        ) { Text("Open 4-Step Setup Wizard") }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenPrivacyPage,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("account_open_privacy_btn")
                            ) { Text("Privacy & Gmail") }
                            if (gmailConnected) {
                                OutlinedButton(
                                    onClick = onDisconnectGmail,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("account_disconnect_gmail_btn")
                                ) { Text("Disconnect Gmail") }
                            }
                        }
                    }
                }
            }

            // 13-Language Switcher (Live RTL for Urdu)
            item {
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Language (13 Indian Languages + Urdu RTL)", style = MaterialTheme.typography.titleMedium)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

            // ₹599/Year Pricing & Subscribe Card
            item {
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.StarOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Yearly Plan — ₹599", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(copy.pricingHeadline, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        Text(copy.pricingComparison, style = MaterialTheme.typography.bodySmall)
                        InfoBanner(text = copy.pricingDisclaimer, containerColor = AmberContainer, contentColor = OnAmberContainer)

                        if (daysLeft != null && daysLeft <= 15) {
                            InfoBanner(
                                text = "Reminder: Your plan expires in $daysLeft day(s). Renewing adds 365 days.",
                                containerColor = AmberContainer,
                                contentColor = OnAmberContainer
                            )
                        }

                        HorizontalDivider()
                        Text(
                            "To subscribe/renew: pay ${PayLiteEngine.formatInr(YEARLY_PLAN_PAISE)} to ${settings.upiId} (${settings.payeeName}) and submit the 12-digit UTR below.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val uri = PayLiteEngine.buildUpiDeepLink(settings.upiId, settings.payeeName, YEARLY_PLAN_PAISE, "PAYLITE599")
                                    if (!ShareHelper.launchUpiApp(context, uri)) onToast("Open your UPI app & pay ${settings.upiId}")
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Pay ₹599 via UPI") }
                        }
                        OutlinedTextField(
                            value = subUtr,
                            onValueChange = { subUtr = it.filter { c -> c.isDigit() }.take(12) },
                            label = { Text("12-digit UTR for ₹599 plan") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onSubmitSubscriptionUtr(subUtr); subUtr = "" },
                            enabled = PayLiteEngine.isValidUtr(subUtr),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text(if (profile?.parsedPlanStatus == PlanStatus.ACTIVE) "Renew (+365 days)" else "Submit for Approval") }
                    }
                }
            }

            // Personal UPI Profile
            item {
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Your Payment Link UPI Profile", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(value = myUpi, onValueChange = { myUpi = it.trim() }, label = { Text("Your UPI ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = myPayee, onValueChange = { myPayee = it }, label = { Text("Payee Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { onSaveMyUpi(myUpi, myPayee) }, modifier = Modifier.height(48.dp)) {
                            Text("Save My UPI")
                        }
                    }
                }
            }

            // Owner Merchant Settings
            if (isAdmin) {
                item {
                    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Owner Store Settings", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(value = mUpi, onValueChange = { mUpi = it.trim() }, label = { Text("Merchant UPI ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = mPayee, onValueChange = { mPayee = it }, label = { Text("Merchant Payee Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = mAppName, onValueChange = { mAppName = it }, label = { Text("App / Store Brand Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = mWhatsapp, onValueChange = { mWhatsapp = it }, label = { Text("WhatsApp Support Number (with 91)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = mSupportEmail, onValueChange = { mSupportEmail = it }, label = { Text("Support Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = mSenders, onValueChange = { mSenders = it }, label = { Text("Allowed Bank Alert Senders (CSV)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = {
                                    onSaveMerchantSettings(
                                        settings.copy(
                                            upiId = mUpi,
                                            payeeName = mPayee,
                                            appName = mAppName,
                                            whatsappNumber = mWhatsapp,
                                            supportEmail = mSupportEmail,
                                            bankAlertSenders = mSenders
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) { Text("Save Store Settings") }
                        }
                    }
                }
            }

            // WhatsApp Support & Legal Pages
            item {
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Support & Legal", style = MaterialTheme.typography.titleMedium)
                        Button(
                            onClick = {
                                val phone = settings.whatsappNumber.ifBlank { "919999999999" }
                                ShareHelper.openWhatsAppShare(context, "Hi PayLite Support, I need help with my account.", phone)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("WhatsApp Support")
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Terms", "Privacy", "Refund Policy", "Contact").forEach { page ->
                                OutlinedButton(onClick = {
                                    if (page == "Privacy") onOpenPrivacyPage() else legalDialog = page
                                }) { Text(page) }
                            }
                        }
                        Text(
                            "Backup tip: Export orders CSV regularly from Admin > Orders and verify credits in your bank statement.",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ChecklistRow(label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
