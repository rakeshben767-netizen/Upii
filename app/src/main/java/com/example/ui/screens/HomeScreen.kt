package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp
import com.example.data.MerchantSettings
import com.example.data.PaymentLink
import com.example.data.PaymentSession
import com.example.data.PlanStatus
import com.example.data.SessionState
import com.example.data.TRIAL_MAX_LINKS
import com.example.data.UserProfile
import com.example.domain.LocalizedCopy
import com.example.domain.PayLiteEngine
import com.example.ui.components.QrCodeCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    profile: UserProfile?,
    settings: MerchantSettings,
    sessions: List<PaymentSession>,
    links: List<PaymentLink>,
    nowEpochMs: Long,
    isBusy: Boolean,
    copy: LocalizedCopy,
    onCreateExactCheckout: (amount: String, note: String) -> Unit,
    onCreatePaymentLink: (upiId: String, payeeName: String, amount: String, note: String, expiryDays: Int, onDone: () -> Unit) -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenSetupWizard: () -> Unit,
    onGoToLinks: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var amountInput by remember { mutableStateOf("267") }
    var noteInput by remember { mutableStateOf("") }
    var selectedExpiryDays by remember { mutableStateOf(1) }

    val effectiveUpi = profile?.upiId.orEmpty().ifBlank { settings.upiId }
    val effectiveBusiness = profile?.effectiveBusinessName.orEmpty().ifBlank { settings.payeeName.ifBlank { "PayLite" } }
    val hasValidUpi = PayLiteEngine.isValidUpiId(profile?.upiId.orEmpty())
    val hasBusiness = profile?.hasBusinessName == true
    val hasGmail = profile?.isGmailConnected == true
    val setupComplete = hasValidUpi && hasBusiness && hasGmail

    val parsedPaise = PayLiteEngine.parseRupeesToPaise(amountInput)
    val canCreateLink = profile?.canCreateLinks(nowEpochMs) ?: true
    val paidTotalPaise = remember(sessions) {
        sessions.filter { it.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED) }
            .sumOf { it.amountPaise }
    }
    val pendingReviewSessions = remember(sessions) {
        sessions.filter { it.parsedState == SessionState.UNDER_REVIEW }
    }
    val pendingCount = remember(sessions, links) {
        sessions.count { it.parsedState in setOf(SessionState.ACTIVE, SessionState.PROCESSING, SessionState.UNDER_REVIEW) } +
            links.count { it.parsedCreatorStatus.name == "PENDING" && !it.isExpiredAt(nowEpochMs) && !it.disabled }
    }
    val linksLeftText = remember(profile) {
        when {
            profile?.isOwner == true -> "∞"
            profile?.parsedPlanStatus == PlanStatus.ACTIVE -> "∞"
            else -> ((TRIAL_MAX_LINKS - (profile?.trialLinksUsed ?: 0L)).coerceAtLeast(0L)).toString()
        }
    }

    val liveUpiUri = remember(effectiveUpi, effectiveBusiness, parsedPaise, noteInput) {
        if (parsedPaise != null && PayLiteEngine.isValidUpiId(effectiveUpi)) {
            PayLiteEngine.buildUpiDeepLink(
                upiId = effectiveUpi,
                payeeName = effectiveBusiness,
                amountPaise = parsedPaise,
                note = noteInput.trim().ifBlank { "Bill" }
            )
        } else null
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Luxury Emerald Merchant Hero Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(DeepEmerald, EmeraldPrimary, Color(0xFF065F46))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = EmeraldBright,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Bolt,
                                            contentDescription = "PayLite",
                                            tint = DeepEmerald,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = effectiveBusiness,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (hasValidUpi) effectiveUpi else "UPI setup pending",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "0% Fee",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        // Compact Status Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HeroStatTile(
                                label = "Paid",
                                value = PayLiteEngine.formatInr(paidTotalPaise),
                                modifier = Modifier.weight(1f)
                            )
                            HeroStatTile(
                                label = "Pending",
                                value = pendingCount.toString(),
                                modifier = Modifier.weight(0.7f)
                            )
                            HeroStatTile(
                                label = "Links Left",
                                value = linksLeftText,
                                modifier = Modifier.weight(0.7f)
                            )
                        }
                    }
                }
            }

            // Required Setup Gate Card (shown until UPI + Business + Gmail read-only are configured)
            item {
                AnimatedVisibility(visible = !setupComplete) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = AmberContainer),
                        border = BorderStroke(1.dp, OnAmberContainer.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth().testTag("home_setup_gate_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = OnAmberContainer, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Complete setup to collect payments",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OnAmberContainer
                                )
                            }
                            SetupCheckItem("Business name", hasBusiness)
                            SetupCheckItem("Direct UPI ID (e.g. name@okaxis)", hasValidUpi)
                            SetupCheckItem(
                                "Read-only Gmail & bank sender (${profile?.parsedBank?.displayName ?: "HDFC"})",
                                hasGmail
                            )
                            Button(
                                onClick = onOpenSetupWizard,
                                colors = ButtonDefaults.buttonColors(containerColor = DeepEmerald, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("home_complete_setup_btn")
                            ) {
                                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Complete Setup Now", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Quick Collect Amount & Note Generator (Exact Amount — Never Adds Paise)
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Collect Exact Amount",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Surface(
                                color = MintContainer,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "Direct UPI",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = OnMintContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { raw ->
                                amountInput = raw.filter { it.isDigit() || it == '.' }.take(9)
                            },
                            label = { Text("Bill amount (₹)") },
                            prefix = {
                                Text(
                                    "₹ ",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldPrimary
                                    )
                                )
                            },
                            textStyle = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp
                            ),
                            singleLine = true,
                            isError = amountInput.isNotBlank() && parsedPaise == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("home_amount_input")
                        )

                        // Quick Preset Amounts
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("100", "267", "499", "1000").forEach { preset ->
                                FilterChip(
                                    selected = amountInput == preset,
                                    onClick = { amountInput = preset },
                                    label = {
                                        Text(
                                            "₹$preset",
                                            fontFamily = JetBrainsMono,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MintContainer,
                                        selectedLabelColor = OnMintContainer
                                    ),
                                    modifier = Modifier.testTag("preset_$preset")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = noteInput,
                            onValueChange = { noteInput = it.take(100) },
                            label = { Text("Note / Bill no. (optional)") },
                            placeholder = { Text("e.g. Table 4 or Order #108") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("home_note_input")
                        )

                        // Expiry selector
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Link valid:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val options = if (profile?.parsedPlanStatus == PlanStatus.ACTIVE || profile?.isOwner == true) {
                                listOf(1 to "24h", 7 to "7d", 30 to "30d", 0 to "Never")
                            } else {
                                listOf(1 to "24h")
                            }
                            options.forEach { (days, label) ->
                                FilterChip(
                                    selected = selectedExpiryDays == days,
                                    onClick = { selectedExpiryDays = days },
                                    label = { Text(label) }
                                )
                            }
                        }

                        // Primary Actions
                        Button(
                            onClick = {
                                if (!hasValidUpi || !hasBusiness) {
                                    onOpenSetupWizard()
                                    return@Button
                                }
                                onCreateExactCheckout(amountInput, noteInput)
                            },
                            enabled = !isBusy && parsedPaise != null,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("home_pay_checkout_btn")
                        ) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (parsedPaise != null) "Open Checkout • ${PayLiteEngine.formatInr(parsedPaise)}" else "Open Checkout",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (!hasValidUpi || !hasBusiness) {
                                    onOpenSetupWizard()
                                    return@OutlinedButton
                                }
                                onCreatePaymentLink(
                                    profile?.upiId.orEmpty(),
                                    effectiveBusiness,
                                    amountInput,
                                    noteInput,
                                    selectedExpiryDays
                                ) {
                                    onGoToLinks()
                                }
                            },
                            enabled = !isBusy && parsedPaise != null && canCreateLink,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("home_create_link_btn")
                        ) {
                            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (canCreateLink) "Save Payment Link & Kit" else "Free Link Limit Reached",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Instant Live QR Preview
            if (liveUpiUri != null && parsedPaise != null) {
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                    Text("Instant Exact QR", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                }
                                Text(
                                    PayLiteEngine.formatInr(parsedPaise),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                    color = EmeraldPrimary
                                )
                            }

                            QrCodeCard(
                                upiUri = liveUpiUri,
                                payeeName = effectiveBusiness,
                                amountPaise = parsedPaise,
                                sizeDp = 188,
                                onShareQr = { bmp ->
                                    ShareHelper.shareBitmapPng(
                                        context,
                                        bmp,
                                        "paylite_${parsedPaise}.png",
                                        "Pay exact ${PayLiteEngine.formatInr(parsedPaise)} to $effectiveBusiness ($effectiveUpi)"
                                    )
                                }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        ShareHelper.copyText(context, "UPI Payment Link", liveUpiUri)
                                        onToast("UPI payment link copied")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("home_copy_upi_btn")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy", maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        val msg = "Pay exact ${PayLiteEngine.formatInr(parsedPaise)} to $effectiveBusiness\nUPI ID: $effectiveUpi${if (noteInput.isNotBlank()) "\nNote: $noteInput" else ""}\n$liveUpiUri"
                                        ShareHelper.openWhatsAppShare(context, msg)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("home_whatsapp_btn")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("WhatsApp", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Pending Alerts needing review (if any)
            if (pendingReviewSessions.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, AmberContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Pending Verification (${pendingReviewSessions.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = OnAmberContainer
                            )
                            pendingReviewSessions.take(3).forEach { sess ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(AmberContainer.copy(alpha = 0.55f))
                                        .clickable { onOpenSession(sess.id) }
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            sess.productTitle,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            sess.bankAlertNote.ifBlank { "Check bank credit alert" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OnAmberContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        PayLiteEngine.formatInr(sess.amountPaise),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                        color = DeepEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Security & Disclaimer Footer
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (hasGmail) Icons.Outlined.MarkEmailRead else Icons.Outlined.Security,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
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
private fun HeroStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SetupCheckItem(label: String, done: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) EmeraldPrimary else OnAmberContainer,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (done) FontWeight.Normal else FontWeight.Medium
            ),
            color = OnAmberContainer
        )
    }
}
