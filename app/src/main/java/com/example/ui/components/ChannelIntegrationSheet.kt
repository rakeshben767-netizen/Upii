package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.example.ui.theme.JetBrainsMono
import com.example.util.ShareHelper

enum class LinkChannel(
    val label: String,
    val badge: String,
    val icon: ImageVector,
    val summary: String,
    val deliverables: List<String>,
) {
    OFFLINE_STORE(
        label = "Offline Store",
        badge = "Counter & QR",
        icon = Icons.Outlined.Storefront,
        summary = "Best for shops, cafes, clinics & WhatsApp billing.",
        deliverables = listOf(
            "Fixed-amount Counter UPI QR (scan & download PNG)",
            "Direct UPI payment link (upi://pay)",
            "One-tap WhatsApp bill share message",
        )
    ),
    ONLINE_APP(
        label = "App",
        badge = "Online • Android",
        icon = Icons.Outlined.Android,
        summary = "Best for Kotlin / Compose / Flutter / React Native apps.",
        deliverables = listOf(
            "UPI Deep Link Intent (GPay, PhonePe, Paytm + chooser)",
            "Copyable Android Kotlin launch snippet + fallback",
            "API key preview & HMAC-SHA256 webhook verification",
        )
    ),
    ONLINE_WEBSITE(
        label = "Website",
        badge = "Online • Web",
        icon = Icons.Outlined.Language,
        summary = "Best for HTML, React, Next.js, WordPress & Shopify.",
        deliverables = listOf(
            "Hosted <iframe> embed checkout widget",
            "pay.js modal popup button snippet",
            "Backend cURL order API + HMAC webhook verification",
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
            text = "Where will you use this link?",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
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
                    modifier = Modifier.testTag("channel_${channel.name.lowercase()}")
                )
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${selected.badge} — What you get:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                selected.deliverables.forEach { item ->
                    Text(
                        text = "• $item",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelIntegrationDialog(
    link: PaymentLink,
    profile: UserProfile?,
    initialChannel: LinkChannel,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var channel by remember(link.id, initialChannel) { mutableStateOf(initialChannel) }

    val apiKeyHint = profile?.apiKeyPreview?.ifBlank { "pl_live_YOUR_API_KEY" } ?: "pl_live_YOUR_API_KEY"
    val webhookSecretHint = profile?.webhookSecretPreview?.ifBlank { "whsec_YOUR_SECRET" } ?: "whsec_YOUR_SECRET"
    val webhookUrl = profile?.webhookUrl.orEmpty()
    val upiUri = remember(link.id) {
        PayLiteEngine.buildUpiDeepLink(
            link.upiId,
            link.payeeName,
            link.amountPaise,
            link.note.ifBlank { link.id.take(12) }
        )
    }
    val shareUrl = "https://paylite.app/p/${link.id}"
    val shareText = "Pay ${PayLiteEngine.formatInr(link.amountPaise)} to ${link.payeeName} (${link.upiId})\n" +
        (if (link.note.isNotBlank()) "Note: ${link.note}\n" else "") +
        shareUrl

    val androidSnippet = remember(link.id, apiKeyHint) {
        PayLiteEngine.buildAndroidAppSnippet(upiUri, link.payeeName, apiKeyHint)
    }
    val iframeSnippet = remember(link.id) { PayLiteEngine.buildEmbedIframeSnippet(link.id) }
    val payJsSnippet = remember(link.id, apiKeyHint) {
        PayLiteEngine.buildGatewayPayJsSnippet(link.payeeName, apiKeyHint, link.amountPaise, link.id)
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
                Text("Setup & Integration Kit", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${link.payeeName} • ${PayLiteEngine.formatInr(link.amountPaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LinkChannel.entries.forEach { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch.label, maxLines = 1) },
                            modifier = Modifier.testTag("kit_tab_${ch.name.lowercase()}")
                        )
                    }
                }

                when (channel) {
                    LinkChannel.OFFLINE_STORE -> {
                        QrCodeCard(
                            upiUri = upiUri,
                            payeeName = link.payeeName,
                            amountPaise = link.amountPaise,
                            sizeDp = 156,
                            onShareQr = { bmp ->
                                ShareHelper.shareBitmapPng(
                                    context,
                                    bmp,
                                    "paylite_${link.id}.png",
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
                                    ShareHelper.copyText(context, "UPI Link", upiUri)
                                    onToast("UPI link copied")
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy URI")
                            }
                            Button(
                                onClick = { ShareHelper.openWhatsAppShare(context, shareText) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp")
                            }
                        }
                        SetupStepsCard(
                            title = "Offline Store Setup Steps",
                            steps = listOf(
                                "Print or show the QR code at your counter so customers scan with any UPI app.",
                                "For phone/chat orders, tap WhatsApp to send the exact bill link.",
                                "Check your bank app / SMS for credit before handing over the order.",
                                "Mark the link Paid inside the Links tab once credit is confirmed."
                            )
                        )
                    }

                    LinkChannel.ONLINE_APP -> {
                        SetupStepsCard(
                            title = "App Setup Steps (Android / Mobile)",
                            steps = listOf(
                                "Add <queries> for scheme=\"upi\" inside AndroidManifest.xml so Android 11+ can list GPay, PhonePe & Paytm.",
                                "Paste the Kotlin UPI Intent snippet below into your Pay button and handle the return cleanly.",
                                "Keep a fallback UI (Copy UPI ID + QR code) if no UPI app is installed.",
                                "Never mark orders Paid from the app button tap — verify bank credit or signed webhook on your server.",
                                "Store your API Key ($apiKeyHint) and Webhook Secret on your server, never inside the APK."
                            )
                        )
                        CopyableCodeCard(
                            title = "1. Direct UPI Deep Link",
                            code = upiUri,
                            onCopy = {
                                ShareHelper.copyText(context, "UPI Deep Link", upiUri)
                                onToast("UPI deep link copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "2. Android Kotlin Launcher Snippet",
                            code = androidSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "Android Kotlin Snippet", androidSnippet)
                                onToast("Kotlin snippet copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "3. Server Webhook HMAC Verification",
                            code = webhookSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "Webhook Verify Snippet", webhookSnippet)
                                onToast("Webhook snippet copied")
                            }
                        )
                    }

                    LinkChannel.ONLINE_WEBSITE -> {
                        SetupStepsCard(
                            title = "Website Setup Steps (HTML / React / Shopify)",
                            steps = listOf(
                                "Create each order & calculate amount on your backend server using the cURL/API format below.",
                                "Paste either the pay.js popup snippet or the <iframe> widget on your checkout page.",
                                "Configure your HTTPS Webhook URL in Setup Wizard / Account → Developer.",
                                "Verify the X-PayLite-Signature HMAC-SHA256 header on every webhook callback before fulfilling orders.",
                                "Replace YOUR-PAYLITE-SERVER with your deployed backend host (required for live /pay.js & webhooks)."
                            )
                        )
                        CopyableCodeCard(
                            title = "1. Embed <iframe> Widget",
                            code = iframeSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "Embed Iframe Snippet", iframeSnippet)
                                onToast("Iframe snippet copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "2. pay.js Modal Button",
                            code = payJsSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "pay.js Snippet", payJsSnippet)
                                onToast("pay.js snippet copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "3. Backend Order API (cURL)",
                            code = curlSnippet,
                            onCopy = {
                                ShareHelper.copyText(context, "API cURL Snippet", curlSnippet)
                                onToast("API cURL copied")
                            }
                        )
                        CopyableCodeCard(
                            title = "4. Webhook HMAC-SHA256 Check",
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
