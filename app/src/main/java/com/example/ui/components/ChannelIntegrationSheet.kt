package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PaymentLink
import com.example.data.UserProfile
import com.example.domain.PayLiteEngine
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

enum class LinkChannel(
    val label: String,
    val badge: String,
    val icon: ImageVector,
    val summary: String,
    val deliverables: List<String>,
) {
    OFFLINE_STORE(
        label = "Store",
        badge = "Counter QR Only",
        icon = Icons.Outlined.Storefront,
        summary = "Shops, cafes & clinics — Open/Random ₹ QR or Fixed ₹ QR.",
        deliverables = listOf(
            "Random / Open Amount QR (customer types any ₹ amount)",
            "Fixed Individual QR (e.g. ₹200 or ₹399 only)",
            "Downloadable PNG QR & one-tap WhatsApp bill share",
        )
    ),
    ONLINE_APP(
        label = "App",
        badge = "Android / Mobile App",
        icon = Icons.Outlined.Android,
        summary = "Single fixed price OR dynamic multi-price (₹250, ₹376, ₹600, ₹449, ₹299...).",
        deliverables = listOf(
            "Fixed ₹200 OR dynamic multi-price Kotlin launcher",
            "Works with GPay, PhonePe, Paytm & any UPI app",
            "Server webhook HMAC-SHA256 verification snippet",
        )
    ),
    ONLINE_WEBSITE(
        label = "Website",
        badge = "Web / Netlify / E-commerce",
        icon = Icons.Outlined.Language,
        summary = "Zero-API Razorpay-style popup for ANY price ₹1 – ₹1,00,00,00,000.",
        deliverables = listOf(
            "Instant Zero-API Razorpay-style popup (no server or API key needed)",
            "Auto-hooks Buy ₹473 / ₹694 / multi-product buttons on Netlify & HTML",
            "Optional server-mode /pay.js, <iframe>, cURL & HMAC webhook code",
        )
    )
}

@Composable
fun LinkChannelSelector(
    selected: LinkChannel,
    onSelect: (LinkChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Where will you use this?",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LinkChannel.entries.forEach { channel ->
                FilterChip(
                    selected = selected == channel,
                    onClick = { onSelect(channel) },
                    leadingIcon = {
                        Icon(
                            channel.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(channel.label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MintContainer,
                        selectedLabelColor = OnMintContainer,
                        selectedLeadingIconColor = EmeraldPrimary
                    ),
                    modifier = Modifier.testTag("channel_${channel.name.lowercase()}")
                )
            }
        }
        Surface(
            color = MintContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.2f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${selected.badge} — What you get:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = OnMintContainer
                )
                selected.deliverables.forEach { item ->
                    Text(
                        text = "• $item",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnMintContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChannelIntegrationDialog(
    link: PaymentLink,
    profile: UserProfile?,
    initialChannel: LinkChannel,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
    samplePricesRupees: List<Long> = listOf(250L, 473L, 600L, 449L, 299L),
) {
    val context = LocalContext.current
    var channel by remember(link.id, initialChannel) { mutableStateOf(initialChannel) }
    var storeOpenAmountQr by remember(link.id) { mutableStateOf(false) }
    var multiPriceMode by remember(link.id) { mutableStateOf(true) }

    val apiKeyHint = profile?.apiKeyPreview?.ifBlank { "pl_live_YOUR_API_KEY" } ?: "pl_live_YOUR_API_KEY"
    val webhookSecretHint = profile?.webhookSecretPreview?.ifBlank { "whsec_YOUR_SECRET" } ?: "whsec_YOUR_SECRET"
    val webhookUrl = profile?.webhookUrl.orEmpty()

    val fixedUpiUri = remember(link.id) {
        PayLiteEngine.buildUpiDeepLink(
            link.upiId,
            link.payeeName,
            link.amountPaise,
            link.note.ifBlank { link.id.take(12) }
        )
    }
    val openUpiUri = remember(link.id) {
        PayLiteEngine.buildOpenUpiQrLink(
            link.upiId,
            link.payeeName,
            link.note
        )
    }
    val activeStoreUri = if (storeOpenAmountQr) openUpiUri else fixedUpiUri
    val activeStoreAmountLabel = if (storeOpenAmountQr) "Any Amount (Customer enters)" else PayLiteEngine.formatInr(link.amountPaise)
    val shareUrl = "https://paylite.app/p/${link.id}"
    val shareText = if (storeOpenAmountQr) {
        "Pay any amount to ${link.payeeName} (${link.upiId})\n$openUpiUri"
    } else {
        "Pay ${PayLiteEngine.formatInr(link.amountPaise)} to ${link.payeeName} (${link.upiId})\n" +
            (if (link.note.isNotBlank()) "Note: ${link.note}\n" else "") +
            shareUrl
    }

    val androidSnippet = remember(link.id, apiKeyHint, multiPriceMode, samplePricesRupees) {
        if (multiPriceMode) {
            PayLiteEngine.buildDynamicAndroidAppSnippet(link.upiId, link.payeeName, apiKeyHint, samplePricesRupees)
        } else {
            PayLiteEngine.buildAndroidAppSnippet(fixedUpiUri, link.payeeName, apiKeyHint)
        }
    }
    val iframeSnippet = remember(link.id, multiPriceMode, samplePricesRupees) {
        if (multiPriceMode) {
            PayLiteEngine.buildDynamicMultiPriceIframeSnippet(samplePricesRupees)
        } else {
            PayLiteEngine.buildEmbedIframeSnippet(link.id)
        }
    }
    val zeroApiPopupSnippet = remember(link.id, profile?.brandColorHex, samplePricesRupees) {
        PayLiteEngine.buildZeroApiRazorpayWebsiteSnippet(
            upiId = link.upiId,
            businessName = link.payeeName,
            brandColorHex = profile?.brandColorHex ?: "#009B5A",
            samplePricesRupees = if (multiPriceMode) samplePricesRupees else listOf((link.amountPaise / 100L).coerceAtLeast(1L))
        )
    }
    val payJsSnippet = remember(link.id, apiKeyHint, multiPriceMode, samplePricesRupees) {
        if (multiPriceMode) {
            PayLiteEngine.buildDynamicMultiPricePayJsSnippet(link.payeeName, apiKeyHint, samplePricesRupees)
        } else {
            PayLiteEngine.buildGatewayPayJsSnippet(link.payeeName, apiKeyHint, link.amountPaise, link.id)
        }
    }
    val curlSnippet = remember(link.id, apiKeyHint, webhookUrl) {
        PayLiteEngine.buildWebsiteApiCurlSnippet(link.amountPaise, link.id, webhookUrl, apiKeyHint)
    }
    val webhookSnippet = remember(webhookSecretHint) {
        PayLiteEngine.buildWebhookVerifySnippet(webhookSecretHint)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    if (initialChannel == LinkChannel.OFFLINE_STORE) "Store QR Kit" else "App & Website Kit",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    "${link.payeeName} • ${if (initialChannel == LinkChannel.OFFLINE_STORE) activeStoreAmountLabel else PayLiteEngine.formatInr(link.amountPaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // CRITICAL: Store mode NEVER shows Website or App code options!
                if (initialChannel != LinkChannel.OFFLINE_STORE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(LinkChannel.ONLINE_APP, LinkChannel.ONLINE_WEBSITE).forEach { ch ->
                            FilterChip(
                                selected = channel == ch,
                                onClick = { channel = ch },
                                label = { Text(ch.label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintContainer,
                                    selectedLabelColor = OnMintContainer
                                ),
                                modifier = Modifier.testTag("kit_tab_${ch.name.lowercase()}")
                            )
                        }
                    }

                    // Single vs Dynamic Multi-Price Switcher
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !multiPriceMode,
                            onClick = { multiPriceMode = false },
                            label = { Text("Single (${PayLiteEngine.formatInr(link.amountPaise)})") },
                            modifier = Modifier.testTag("kit_mode_single")
                        )
                        FilterChip(
                            selected = multiPriceMode,
                            onClick = { multiPriceMode = true },
                            label = { Text("Multi-Price (Any ₹)") },
                            modifier = Modifier.testTag("kit_mode_multi")
                        )
                    }
                }

                when (if (initialChannel == LinkChannel.OFFLINE_STORE) LinkChannel.OFFLINE_STORE else channel) {
                    LinkChannel.OFFLINE_STORE -> {
                        // Store QR Mode ONLY: Open/Random ₹ OR Fixed Individual ₹ (NO Website code!)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = storeOpenAmountQr,
                                onClick = { storeOpenAmountQr = true },
                                label = { Text("Random / Open ₹ QR") },
                                leadingIcon = { Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintContainer,
                                    selectedLabelColor = OnMintContainer
                                ),
                                modifier = Modifier.testTag("store_qr_open")
                            )
                            FilterChip(
                                selected = !storeOpenAmountQr,
                                onClick = { storeOpenAmountQr = false },
                                label = { Text("Fixed ${PayLiteEngine.formatInr(link.amountPaise)} QR") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintContainer,
                                    selectedLabelColor = OnMintContainer
                                ),
                                modifier = Modifier.testTag("store_qr_fixed")
                            )
                        }

                        QrCodeCard(
                            upiUri = activeStoreUri,
                            payeeName = link.payeeName,
                            amountPaise = if (storeOpenAmountQr) 0L else link.amountPaise,
                            sizeDp = 168,
                            onShareQr = { bmp ->
                                ShareHelper.shareBitmapPng(
                                    context,
                                    bmp,
                                    "paylite_store_${link.id}.png",
                                    shareText
                                )
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    ShareHelper.copyText(context, "Store UPI Link", activeStoreUri)
                                    onToast("UPI QR link copied")
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy URI")
                            }
                            Button(
                                onClick = { ShareHelper.openWhatsAppShare(context, shareText) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp")
                            }
                        }
                        SetupStepsCard(
                            title = "Store Counter Steps",
                            steps = listOf(
                                "Use Random / Open ₹ QR on your counter standee so customers enter any bill amount.",
                                "Use Fixed ₹ QR for individual fixed items (e.g. ₹200 or ₹399 only).",
                                "Share directly on WhatsApp or download PNG to print.",
                                "Verify credit in your bank app before handing over items."
                            )
                        )
                    }

                    LinkChannel.ONLINE_APP -> {
                        SetupStepsCard(
                            title = if (multiPriceMode) "Dynamic Multi-Price App Setup" else "Single-Price App Setup",
                            steps = listOf(
                                "Add <queries> for scheme=\"upi\" in AndroidManifest.xml (Android 11+).",
                                if (multiPriceMode) "Call launchPayLiteUpi(context, amountPaise, orderId, note) with ANY product price (₹250, ₹376, ₹600, ₹449, ₹299...)."
                                else "Paste the fixed-price Kotlin UPI Intent snippet into your Pay button.",
                                "Always keep a QR + Copy UPI ID fallback if no UPI app is installed.",
                                "Verify payment via bank alert / signed server webhook — never trust client button taps."
                            )
                        )
                        CopyableCodeCard(
                            title = if (multiPriceMode) "1. Dynamic Multi-Price Kotlin Helper" else "1. Android Kotlin Launcher",
                            code = androidSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "Android Kotlin Snippet", androidSnippet)
                                onToast("Kotlin snippet copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "2. Server Webhook HMAC Verification",
                            code = webhookSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "Webhook Verify Snippet", webhookSnippet)
                                onToast("Webhook snippet copied")
                            }
                        )
                    }

                    LinkChannel.ONLINE_WEBSITE -> {
                        SetupStepsCard(
                            title = "Netlify / Website 2-Step Setup (Zero API)",
                            steps = listOf(
                                "Remove any old <script src=\"https://YOUR-PAYLITE-SERVER/pay.js\"> line that caused 'Payment system load nahi hua'.",
                                "Paste the Zero-API Razorpay-style <script> below ONCE right before </body> in your HTML.",
                                "Clicking ANY Buy ₹473 / Pay ₹694 button (₹1 – ₹1,00,00,00,000) opens the QR + GPay/PhonePe/Paytm modal instantly!",
                                "Bank/NPCI UPI apps usually limit a single transfer to ₹1,00,000. Verify credit in your bank app before delivering."
                            )
                        )
                        CopyableCodeCard(
                            title = "1. Zero-API Razorpay Popup (Recommended — Works Now)",
                            code = zeroApiPopupSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "PayLite Zero-API Popup", zeroApiPopupSnippet)
                                onToast("Zero-API Razorpay popup script copied!")
                            }
                        )
                        CopyableCodeCard(
                            title = "Optional Server Mode: /pay.js (needs own backend)",
                            code = payJsSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "pay.js Snippet", payJsSnippet)
                                onToast("Optional pay.js snippet copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "Optional Server Mode: <iframe> Widget",
                            code = iframeSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "Embed Iframe Snippet", iframeSnippet)
                                onToast("Optional iframe snippet copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "Optional Server Mode: Order API (cURL)",
                            code = curlSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "API cURL Snippet", curlSnippet)
                                onToast("API cURL copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "Optional Server Mode: Webhook HMAC Check",
                            code = webhookSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "Webhook Verify Snippet", webhookSnippet)
                                onToast("Webhook snippet copied")
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun SetupStepsCard(
    title: String,
    steps: List<String>,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            steps.forEachIndexed { idx, step ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier.size(20.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Text(step, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CopyableCodeCard(
    title: String,
    code: String,
    onCopy: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = onCopy) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Copy")
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = code,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                modifier = Modifier.padding(10.dp)
            )
        }
    }
}
