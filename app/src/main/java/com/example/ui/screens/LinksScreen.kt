package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.BuyerClaimState
import com.example.data.LinkCreatorStatus
import com.example.data.PaymentLink
import com.example.data.PlanStatus
import com.example.data.TRIAL_DURATION_DAYS
import com.example.data.TRIAL_MAX_LINKS
import com.example.data.UserProfile
import com.example.domain.LocalizedCopy
import com.example.domain.PayLiteEngine
import com.example.ui.components.ChannelIntegrationDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.InfoBanner
import com.example.ui.components.LinkChannel
import com.example.ui.components.LinkChannelSelector
import com.example.ui.components.QrCodeCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

private enum class LinkFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    PAID("Paid"),
    FAILED("Failed"),
    EXPIRED("Expired"),
}

@Composable
fun LinksScreen(
    profile: UserProfile?,
    links: List<PaymentLink>,
    nowEpochMs: Long,
    copy: LocalizedCopy,
    onCreateLink: (upiId: String, payeeName: String, amount: String, note: String, expiryDays: Int, onDone: () -> Unit) -> Unit,
    onUpdateStatus: (String, LinkCreatorStatus) -> Unit,
    onReviewBuyerClaim: (String, Boolean) -> Unit,
    onSubmitBuyerUtr: (PaymentLink, String, () -> Unit) -> Unit,
    onReportLink: (String) -> Unit,
    onOpenMore: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var previewLink by remember { mutableStateOf<PaymentLink?>(null) }
    var kitLink by remember { mutableStateOf<Pair<PaymentLink, LinkChannel>?>(null) }
    var pendingKitChannel by remember { mutableStateOf<LinkChannel?>(null) }
    var lastSeenTopLinkId by remember { mutableStateOf(links.firstOrNull()?.id) }
    var selectedFilter by remember { mutableStateOf(LinkFilter.ALL) }

    // Auto-open the chosen channel's Setup & Integration Kit right after link creation
    val topLink = links.firstOrNull()
    LaunchedEffect(topLink?.id, pendingKitChannel) {
        val channel = pendingKitChannel
        if (channel != null && topLink != null && topLink.id != lastSeenTopLinkId) {
            kitLink = topLink to channel
            pendingKitChannel = null
            lastSeenTopLinkId = topLink.id
        }
    }

    val filteredLinks = remember(links, selectedFilter, nowEpochMs) {
        links.filter { link ->
            val expired = link.isExpiredAt(nowEpochMs)
            when (selectedFilter) {
                LinkFilter.ALL -> true
                LinkFilter.PENDING -> !expired && !link.disabled && link.parsedCreatorStatus == LinkCreatorStatus.PENDING
                LinkFilter.PAID -> link.parsedCreatorStatus == LinkCreatorStatus.COMPLETED
                LinkFilter.FAILED -> link.parsedCreatorStatus == LinkCreatorStatus.FAILED || link.disabled
                LinkFilter.EXPIRED -> expired
            }
        }
    }
    val paidTotal = remember(links) {
        links.filter { it.parsedCreatorStatus == LinkCreatorStatus.COMPLETED }.sumOf { it.amountPaise }
    }
    val pendingTotal = remember(links, nowEpochMs) {
        links.filter { !it.isExpiredAt(nowEpochMs) && !it.disabled && it.parsedCreatorStatus == LinkCreatorStatus.PENDING }.sumOf { it.amountPaise }
    }

    val canCreate = profile?.canCreateLinks(nowEpochMs) ?: true
    val trialUsed = profile?.trialLinksUsed ?: 0L
    val daysLeft = profile?.daysUntilPlanExpiry(nowEpochMs)

    if (showCreateDialog) {
        CreateLinkDialog(
            defaultUpi = profile?.upiId.orEmpty(),
            defaultPayee = profile?.payeeName.orEmpty().ifBlank { profile?.displayName.orEmpty() },
            onDismiss = { showCreateDialog = false },
            onCreate = { upi, payee, amt, note, exp, channel ->
                lastSeenTopLinkId = links.firstOrNull()?.id
                pendingKitChannel = channel
                onCreateLink(upi, payee, amt, note, exp) { showCreateDialog = false }
            }
        )
    }

    previewLink?.let { link ->
        PayerPreviewDialog(
            link = link,
            nowEpochMs = nowEpochMs,
            copy = copy,
            onDismiss = { previewLink = null },
            onSubmitUtr = { utr -> onSubmitBuyerUtr(link, utr) { previewLink = null } },
            onReport = { onReportLink(link.id) },
            onToast = onToast
        )
    }

    kitLink?.let { (link, channel) ->
        ChannelIntegrationDialog(
            link = link,
            profile = profile,
            initialChannel = channel,
            onDismiss = { kitLink = null },
            onToast = onToast
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                // Totals & Quota Summary
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = if (canCreate) MaterialTheme.colorScheme.primaryContainer else AmberContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val planTitle = when {
                                    profile?.isOwner == true -> "Unlimited Links"
                                    profile?.parsedPlanStatus == PlanStatus.ACTIVE -> "Active${daysLeft?.let { " • $it days left" } ?: ""}"
                                    else -> "Free quota: $trialUsed / $TRIAL_MAX_LINKS links ($TRIAL_DURATION_DAYS days)"
                                }
                                Text(
                                    planTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (canCreate) OnMintContainer else OnAmberContainer
                                )
                                Text(
                                    "0% commission • Direct to your UPI ID",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (canCreate) OnMintContainer else OnAmberContainer
                                )
                            }
                            if (profile?.isOwner != true && (!canCreate || (daysLeft != null && daysLeft <= 15))) {
                                TextButton(onClick = onOpenMore) { Text("₹499/yr") }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Paid Total", style = MaterialTheme.typography.labelSmall, color = if (canCreate) OnMintContainer else OnAmberContainer)
                                Text(
                                    PayLiteEngine.formatInr(paidTotal),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                    color = if (canCreate) OnMintContainer else OnAmberContainer
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pending Total", style = MaterialTheme.typography.labelSmall, color = if (canCreate) OnMintContainer else OnAmberContainer)
                                Text(
                                    PayLiteEngine.formatInr(pendingTotal),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                    color = if (canCreate) OnMintContainer else OnAmberContainer
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Count", style = MaterialTheme.typography.labelSmall, color = if (canCreate) OnMintContainer else OnAmberContainer)
                                Text(
                                    links.size.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                    color = if (canCreate) OnMintContainer else OnAmberContainer
                                )
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { if (canCreate) showCreateDialog = true else onOpenMore() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("create_payment_link_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (canCreate) copy.createLink else "Limit Reached — Open Settings (₹499/yr)", fontWeight = FontWeight.Bold)
                }
            }

            item {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(LinkFilter.entries, key = { it.name }) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label, maxLines = 1) },
                            modifier = Modifier.testTag("links_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filteredLinks.isEmpty()) {
                item {
                    EmptyStateView(
                        title = if (links.isEmpty()) "No payment links yet" else "No ${selectedFilter.label.lowercase()} links",
                        subtitle = if (links.isEmpty()) {
                            "Create a direct UPI link & QR for your own UPI ID. Payers verify your name and pay straight to you."
                        } else {
                            "Switch filters above or create a new payment link."
                        },
                        icon = Icons.Outlined.Link,
                        actionLabel = if (links.isEmpty() && canCreate) copy.createLink else null,
                        onAction = if (links.isEmpty() && canCreate) ({ showCreateDialog = true }) else null
                    )
                }
            } else {
                items(filteredLinks, key = { it.id }) { link ->
                    PaymentLinkCard(
                        link = link,
                        nowEpochMs = nowEpochMs,
                        copy = copy,
                        onPreview = { previewLink = link },
                        onShowEmbed = { kitLink = link to LinkChannel.ONLINE_WEBSITE },
                        onUpdateStatus = { onUpdateStatus(link.id, it) },
                        onReviewClaim = { approve -> onReviewBuyerClaim(link.id, approve) },
                        onToast = onToast
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun PaymentLinkCard(
    link: PaymentLink,
    nowEpochMs: Long,
    copy: LocalizedCopy,
    onPreview: () -> Unit,
    onShowEmbed: () -> Unit,
    onUpdateStatus: (LinkCreatorStatus) -> Unit,
    onReviewClaim: (Boolean) -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val expired = link.isExpiredAt(nowEpochMs)
    val shareUrl = "https://paylite.app/p/${link.id}"
    val shareText = "Pay ${PayLiteEngine.formatInr(link.amountPaise)} to ${link.payeeName} (${link.upiId})\n${if (link.note.isNotBlank()) "Note: ${link.note}\n" else ""}$shareUrl"

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(link.payeeName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        link.upiId,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (link.note.isNotBlank()) {
                        Text(link.note, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        PayLiteEngine.formatInr(link.amountPaise),
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (link.disabled) {
                        Text("DISABLED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    } else if (expired) {
                        Text("EXPIRED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Buyer UTR Claim Alert
            if (link.parsedClaimState == BuyerClaimState.UNDER_REVIEW) {
                Surface(color = AmberContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Payer submitted UTR", style = MaterialTheme.typography.labelMedium, color = OnAmberContainer)
                            Text(link.buyerUtr, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), color = OnAmberContainer)
                        }
                        Row {
                            IconButton(onClick = { onReviewClaim(true) }) {
                                Icon(Icons.Rounded.Check, contentDescription = "Approve payer UTR claim", tint = OnMintContainer)
                            }
                            IconButton(onClick = { onReviewClaim(false) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Reject payer UTR claim", tint = OnErrorContainer)
                            }
                        }
                    }
                }
            }

            // Seller status chips
            Text(copy.markedBySeller, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LinkCreatorStatus.entries.forEach { st ->
                    FilterChip(
                        selected = link.parsedCreatorStatus == st,
                        onClick = { onUpdateStatus(st) },
                        label = { Text(st.name) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row {
                    IconButton(onClick = {
                        ShareHelper.copyText(context, "PayLite Link", shareUrl)
                        onToast("Link copied")
                    }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy link")
                    }
                    IconButton(onClick = {
                        ShareHelper.openWhatsAppShare(context, shareText)
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share via WhatsApp")
                    }
                    IconButton(onClick = onShowEmbed) {
                        Icon(Icons.Outlined.Code, contentDescription = "Open Offline Store / App / Website setup kit")
                    }
                }
                OutlinedButton(onClick = onPreview, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Payer View")
                }
            }
        }
    }
}

@Composable
private fun CreateLinkDialog(
    defaultUpi: String,
    defaultPayee: String,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, Int, LinkChannel) -> Unit,
) {
    var selectedChannel by remember { mutableStateOf(LinkChannel.OFFLINE_STORE) }
    var upi by remember { mutableStateOf(defaultUpi) }
    var payee by remember { mutableStateOf(defaultPayee) }
    var amount by remember { mutableStateOf("299") }
    var note by remember { mutableStateOf("") }
    var expiryDays by remember { mutableIntStateOf(7) }

    val validUpi = PayLiteEngine.isValidUpiId(upi)
    val validAmount = PayLiteEngine.parseRupeesToPaise(amount) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Payment Link") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinkChannelSelector(
                    selected = selectedChannel,
                    onSelect = { selectedChannel = it }
                )
                OutlinedTextField(
                    value = upi,
                    onValueChange = { upi = it.trim() },
                    label = { Text("Your UPI ID") },
                    placeholder = { Text("yourshop@okicici") },
                    isError = upi.isNotBlank() && !validUpi,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_upi_input")
                )
                OutlinedTextField(
                    value = payee,
                    onValueChange = { payee = it },
                    label = { Text("Payee Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_payee_input")
                )
                val parsedLinkPaise = PayLiteEngine.parseRupeesToPaise(amount)
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }.take(13) },
                    label = { Text("Amount (₹1 – ₹1,00,00,00,000)") },
                    supportingText = {
                        if (amount.isNotBlank() && !validAmount) {
                            Text("Enter ₹1 to ₹1,00,00,00,000 (1 Billion)")
                        } else if (parsedLinkPaise != null && parsedLinkPaise > PayLiteEngine.UPI_BANK_LIMIT_PAISE) {
                            Text(
                                "Bank/NPCI UPI apps usually limit a single transfer to ₹1,00,000.",
                                color = OnAmberContainer
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amount.isNotBlank() && !validAmount,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("link_amount_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(120) },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Expiry", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Never", 1 to "24h", 7 to "7d", 30 to "30d").forEach { (days, lbl) ->
                        FilterChip(
                            selected = expiryDays == days,
                            onClick = { expiryDays = days },
                            label = { Text(lbl) }
                        )
                    }
                }
                Text(
                    "After creating, the ${selectedChannel.label} setup kit & copyable code will open automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(upi, payee, amount, note, expiryDays, selectedChannel) },
                enabled = validUpi && payee.isNotBlank() && validAmount,
                modifier = Modifier.testTag("confirm_create_link_btn")
            ) {
                Text("Create & Get Kit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PayerPreviewDialog(
    link: PaymentLink,
    nowEpochMs: Long,
    copy: LocalizedCopy,
    onDismiss: () -> Unit,
    onSubmitUtr: (String) -> Unit,
    onReport: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val expired = link.isExpiredAt(nowEpochMs)
    val upiUri = remember(link.id) {
        PayLiteEngine.buildUpiDeepLink(link.upiId, link.payeeName, link.amountPaise, link.note.ifBlank { link.id.take(12) })
    }
    var utr by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("/p/${link.id.take(10)}…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (link.disabled || expired) {
                    InfoBanner(
                        text = if (link.disabled) "This payment link has been disabled by the administrator." else "This payment link has expired. QR and Pay button are hidden.",
                        containerColor = ErrorContainer,
                        contentColor = OnErrorContainer
                    )
                } else {
                    InfoBanner(text = copy.verifyPayeeNote)
                    QrCodeCard(
                        upiUri = upiUri,
                        payeeName = link.payeeName,
                        amountPaise = link.amountPaise,
                        sizeDp = 160,
                        onShareQr = { bmp ->
                            ShareHelper.shareBitmapPng(context, bmp, "paylite_${link.id}.png", "Pay ${PayLiteEngine.formatInr(link.amountPaise)} to ${link.payeeName}")
                        }
                    )
                    Button(
                        onClick = {
                            val ok = ShareHelper.launchUpiApp(context, upiUri)
                            if (!ok) onToast("No UPI app found — scan QR or copy UPI ID")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(copy.payWithUpi)
                    }
                    OutlinedTextField(
                        value = utr,
                        onValueChange = { utr = it.filter { c -> c.isDigit() }.take(12) },
                        label = { Text(copy.enterUtrHint) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSubmitUtr(utr) },
                        enabled = PayLiteEngine.isValidUtr(utr),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(copy.iHavePaid)
                    }
                }
                TextButton(onClick = onReport) {
                    Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text("Report this link", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
