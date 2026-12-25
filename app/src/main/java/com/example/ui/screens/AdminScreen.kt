package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AuditLogEntry
import com.example.data.MerchantSettings
import com.example.data.PaymentLink
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.data.SubscriptionOrder
import com.example.data.SupportTicket
import com.example.domain.AlertMatchResult
import com.example.domain.FunnelSummary
import com.example.domain.LocalizedCopy
import com.example.domain.PayLiteEngine
import com.example.domain.ReconciliationItem
import com.example.domain.ReconciliationStatus
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberReview
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnMintContainer
import com.example.ui.components.EmptyStateView
import com.example.ui.components.InfoBanner
import com.example.ui.components.KpiCard
import com.example.ui.components.StatusPill
import com.example.util.ShareHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AdminSection(val label: String) {
    ORDERS("Orders"),
    FUNNEL("Funnel"),
    ALERTS("Bank Alerts"),
    RECONCILE("CSV Recon"),
    PLANS("Plans & Abuse"),
    DEVELOPER("API & Webhook"),
    AUDIT("Audit Log"),
}

@Composable
fun AdminScreen(
    isAdmin: Boolean,
    settings: MerchantSettings,
    sessions: List<PaymentSession>,
    links: List<PaymentLink>,
    subscriptions: List<SubscriptionOrder>,
    tickets: List<SupportTicket>,
    auditLogs: List<AuditLogEntry>,
    funnel: FunnelSummary,
    alertResults: List<AlertMatchResult>,
    reconResults: List<ReconciliationItem>,
    copy: LocalizedCopy,
    onSetOrderState: (PaymentSession, SessionState) -> Unit,
    onOpenSession: (String) -> Unit,
    onParseAlert: (String, String, String) -> Unit,
    onRunCsvReconcile: (String) -> Unit,
    onMarkReconciled: () -> Unit,
    onReviewSubscription: (SubscriptionOrder, Boolean) -> Unit,
    onToggleLinkDisabled: (String, Boolean) -> Unit,
    onResolveTicket: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var section by remember { mutableStateOf(AdminSection.ORDERS) }
    var orderFilter by remember { mutableStateOf<SessionState?>(null) }

    val csvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (text.isNotBlank()) onRunCsvReconcile(text) else onToast("Selected CSV file is empty")
            } catch (e: Exception) {
                onToast("Could not read CSV: ${e.localizedMessage}")
            }
        }
    }

    val collectedPaise = remember(sessions) {
        sessions.filter { it.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED) }.sumOf { it.amountPaise }
    }
    val underReviewCount = remember(sessions) { sessions.count { it.parsedState == SessionState.UNDER_REVIEW } }
    val codCount = remember(sessions) { sessions.count { it.parsedState == SessionState.COD_PLACED } }
    val queueCount = remember(sessions) { sessions.count { it.parsedState == SessionState.QUEUED } }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                InfoBanner(
                    text = if (isAdmin) copy.experimentalBanner else "Merchant view — only the owner email can approve bank payments & manage plans.",
                    icon = Icons.Outlined.Security,
                    containerColor = AmberContainer,
                    contentColor = OnAmberContainer
                )
            }

            // KPI Bento Grid
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        title = "Verified",
                        value = PayLiteEngine.formatInr(collectedPaise),
                        subtitle = "${sessions.count { it.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED) }} orders",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Under Review",
                        value = "$underReviewCount",
                        subtitle = "Check bank app",
                        accentColor = AmberReview,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        title = "COD / Queue",
                        value = "$codCount / $queueCount",
                        subtitle = "Active FIFO",
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "Conversion",
                        value = "${funnel.conversionPercent}%",
                        subtitle = "${funnel.approved}/${funnel.pageOpened} paid",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Sub-section pills
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AdminSection.entries) { item ->
                        FilterChip(
                            selected = section == item,
                            onClick = { section = item },
                            label = { Text(item.label) },
                            modifier = Modifier.testTag("admin_tab_${item.name.lowercase()}")
                        )
                    }
                }
            }

            when (section) {
                AdminSection.ORDERS -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Orders (${sessions.size})", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(
                                onClick = {
                                    val csv = PayLiteEngine.exportOrdersToCsv(sessions)
                                    ShareHelper.shareCsvFile(context, csv, "paylite_orders.csv")
                                },
                                modifier = Modifier.height(48.dp).testTag("export_orders_csv_btn")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export CSV")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = orderFilter == null,
                                    onClick = { orderFilter = null },
                                    label = { Text("All") }
                                )
                            }
                            items(listOf(SessionState.UNDER_REVIEW, SessionState.ACTIVE, SessionState.QUEUED, SessionState.PAID, SessionState.COD_PLACED, SessionState.EXPIRED)) { st ->
                                FilterChip(
                                    selected = orderFilter == st,
                                    onClick = { orderFilter = st },
                                    label = { Text(st.label) }
                                )
                            }
                        }
                    }

                    val filtered = if (orderFilter == null) sessions else sessions.filter { it.parsedState == orderFilter }
                    if (filtered.isEmpty()) {
                        item { EmptyStateView("No matching orders", "Create a checkout in the Demo Store to see live orders here.") }
                    } else {
                        items(filtered, key = { it.id }) { s ->
                            AdminOrderCard(
                                session = s,
                                isAdmin = isAdmin,
                                onOpen = { onOpenSession(s.id) },
                                onApprove = { onSetOrderState(s, SessionState.PAID) },
                                onReject = { onSetOrderState(s, SessionState.FAILED) },
                                onRefundNoted = { onSetOrderState(s, SessionState.REFUND_NOTED) }
                            )
                        }
                    }
                }

                AdminSection.FUNNEL -> {
                    item {
                        Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Checkout Funnel (Privacy-safe, no PII)", style = MaterialTheme.typography.titleMedium)
                                FunnelBar("Page Opened", funnel.pageOpened, funnel.pageOpened, InfoBlue)
                                FunnelBar("UPI Button Tapped", funnel.upiTapped, funnel.pageOpened, MaterialTheme.colorScheme.primary)
                                FunnelBar("QR Shared / Saved", funnel.qrDownloaded, funnel.pageOpened, MaterialTheme.colorScheme.secondary)
                                FunnelBar("Marked 'I Have Paid'", funnel.markedPaid, funnel.pageOpened, AmberReview)
                                FunnelBar("Approved (PAID)", funnel.approved, funnel.pageOpened, MaterialTheme.colorScheme.primary)
                                FunnelBar("Failed", funnel.failed, funnel.pageOpened, ErrorCrimson)
                                FunnelBar("Expired", funnel.expired, funnel.pageOpened, ErrorCrimson)
                            }
                        }
                    }
                }

                AdminSection.ALERTS -> {
                    item {
                        BankAlertMatcherCard(
                            allowedSenders = settings.bankAlertSenders,
                            isAdmin = isAdmin,
                            onParse = onParseAlert
                        )
                    }
                    items(alertResults) { result ->
                        AlertResultCard(result)
                    }
                }

                AdminSection.RECONCILE -> {
                    item {
                        Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Bank Statement CSV Reconciliation", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Upload a bank CSV (columns: date,utr,amount,description) using Android's zero-permission file picker, or run a quick sample reconciliation.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { csvPicker.launch(arrayOf("text/*", "text/csv")) }) {
                                        Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Upload CSV")
                                    }
                                    OutlinedButton(onClick = {
                                        val firstUtr = sessions.firstOrNull { it.utr.isNotBlank() }?.utr ?: "412345678901"
                                        val firstAmt = sessions.firstOrNull { it.utr.isNotBlank() }?.let { PayLiteEngine.formatAmountPlain(it.amountPaise) } ?: "499.00"
                                        val sample = "date,utr,amount,description\n2026-12-25,$firstUtr,$firstAmt,UPI CR\n2026-12-25,998877665544,250.00,UNKNOWN CR"
                                        onRunCsvReconcile(sample)
                                    }) { Text("Load Sample") }
                                }
                                if (isAdmin && reconResults.any { it.status == ReconciliationStatus.MATCHED }) {
                                    Button(onClick = onMarkReconciled) { Text("Mark Matched Orders RECONCILED") }
                                }
                            }
                        }
                    }
                    items(reconResults) { item ->
                        ReconItemCard(item)
                    }
                }

                AdminSection.PLANS -> {
                    item { Text("Yearly Plan Requests (₹599)", style = MaterialTheme.typography.titleMedium) }
                    if (subscriptions.isEmpty()) {
                        item { EmptyStateView("No subscription claims", "₹599/year UPI plan requests will appear here for owner verification.") }
                    } else {
                        items(subscriptions, key = { it.id }) { sub ->
                            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sub.userEmail, style = MaterialTheme.typography.titleSmall)
                                        Text("UTR: ${sub.utr} • ${sub.status}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono))
                                    }
                                    if (isAdmin && sub.status == "UNDER_REVIEW") {
                                        Row {
                                            IconButton(onClick = { onReviewSubscription(sub, true) }) {
                                                Icon(Icons.Rounded.Check, contentDescription = "Approve plan", tint = OnMintContainer)
                                            }
                                            IconButton(onClick = { onReviewSubscription(sub, false) }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Reject plan", tint = ErrorCrimson)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("Reported Payment Links", style = MaterialTheme.typography.titleMedium)
                    }
                    val reported = links.filter { it.reportedCount > 0L || it.disabled }
                    if (reported.isEmpty()) {
                        item { Text("No reported links right now.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        items(reported, key = { it.id }) { link ->
                            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${link.payeeName} (${link.upiId})", style = MaterialTheme.typography.titleSmall)
                                        Text("Reports: ${link.reportedCount} • disabled=${link.disabled}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (isAdmin) {
                                        OutlinedButton(onClick = { onToggleLinkDisabled(link.id, !link.disabled) }) {
                                            Text(if (link.disabled) "Re-enable" else "Disable")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("Support Tickets (${tickets.count { it.status == "OPEN" }} open)", style = MaterialTheme.typography.titleMedium)
                    }
                    items(tickets, key = { it.id }) { t ->
                        Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t.subject, style = MaterialTheme.typography.titleSmall)
                                    Text(t.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isAdmin && t.status == "OPEN") {
                                    TextButton(onClick = { onResolveTicket(t.id) }) { Text("Resolve") }
                                } else {
                                    Text(t.status, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                AdminSection.DEVELOPER -> {
                    item { DeveloperIntegrationCard(settings = settings, onToast = onToast) }
                }

                AdminSection.AUDIT -> {
                    if (auditLogs.isEmpty()) {
                        item { EmptyStateView("No audit logs yet", "Every owner approval, rejection, link disable, or settings edit is logged here.") }
                    } else {
                        val sdf = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US)
                        items(auditLogs, key = { it.id }) { log ->
                            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(log.action, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                        Text(log.createdAt?.toDate()?.let { sdf.format(it) } ?: "now", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(log.details, style = MaterialTheme.typography.bodySmall)
                                    Text("Actor: ${log.actorEmail}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun AdminOrderCard(
    session: PaymentSession,
    isAdmin: Boolean,
    onOpen: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onRefundNoted: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(session.orderId, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono))
                StatusPill(session.parsedState)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(session.productTitle, style = MaterialTheme.typography.titleSmall)
                    if (session.utr.isNotBlank()) {
                        Text("UTR: ${session.utr}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (session.uniquePaiseOffset > 0L) {
                        Text(
                            "Unique offset: +₹0.${"%02d".format(session.uniquePaiseOffset)} (base ${PayLiteEngine.formatInr(session.effectiveBaseAmountPaise)})",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (session.bankAlertMatched || session.autoDetected) {
                        Surface(color = MintContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                if (session.autoDetected) "AUTO-PAID • DKIM ${session.dkimVerifiedDomain}" else "Bank alert found",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnMintContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (session.bankAlertNote.isNotBlank() && session.parsedState == SessionState.UNDER_REVIEW) {
                        Text(
                            session.bankAlertNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberReview
                        )
                    }
                    if (session.webhookSignaturePreview.isNotBlank()) {
                        Text(
                            "Webhook X-Sig: ${session.webhookSignaturePreview.take(18)}…",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    PayLiteEngine.formatInr(session.amountPaise, includeDecimals = session.uniquePaiseOffset > 0L || session.amountPaise % 100L != 0L),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onOpen) { Text("Inspect") }
                if (isAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (session.parsedState in setOf(SessionState.UNDER_REVIEW, SessionState.ACTIVE, SessionState.COD_PLACED, SessionState.EXPIRED)) {
                            Button(
                                onClick = onApprove,
                                modifier = Modifier.height(48.dp).testTag("admin_approve_${session.orderId}")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Approve")
                            }
                            OutlinedButton(
                                onClick = onReject,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Reject", modifier = Modifier.size(16.dp))
                            }
                        } else if (session.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED)) {
                            OutlinedButton(onClick = onRefundNoted, modifier = Modifier.height(48.dp)) {
                                Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refund Noted")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FunnelBar(label: String, count: Int, total: Int, color: androidx.compose.ui.graphics.Color) {
    val progress = if (total <= 0) 0f else (count.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                "$count (${(progress * 100).toInt()}%)",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
        )
    }
}

@Composable
private fun BankAlertMatcherCard(
    allowedSenders: String,
    isAdmin: Boolean,
    onParse: (String, String, String) -> Unit,
) {
    var sender by remember { mutableStateOf("alerts@hdfcbank.net") }
    var authHeader by remember { mutableStateOf("Authentication-Results: spf=pass dkim=pass") }
    var body by remember { mutableStateOf("Dear Customer, Rs.499.00 credited to your A/c via UPI. Ref No: 412345678901.") }

    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Bank Credit Alert Parser", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Allowlist: $allowedSenders\nChecks sender allowlist, SPF/DKIM pass, exact INR amount, time window, and single-use UTR.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(value = sender, onValueChange = { sender = it }, label = { Text("Sender Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = authHeader, onValueChange = { authHeader = it }, label = { Text("Authentication-Results Header") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Bank Alert Body") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = { onParse(sender, authHeader, body) },
                enabled = isAdmin,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (isAdmin) "Verify & Match Alert" else "Owner Admin Only")
            }
        }
    }
}

@Composable
private fun AlertResultCard(result: AlertMatchResult) {
    val (bg, fg, title, desc) = when (result) {
        is AlertMatchResult.ExactMatch -> Triple(MintContainer, OnMintContainer, "Exact Match: ${result.session.orderId}").let {
            listOf(it.first, it.second, it.third, "UTR ${result.alert.utr} • ${PayLiteEngine.formatInr(result.alert.amountPaise ?: 0L)} — flagged UNDER_REVIEW")
        }
        is AlertMatchResult.Ambiguous -> listOf(AmberContainer, OnAmberContainer, "Ambiguous Alert (${result.candidates.size})", result.reason)
        is AlertMatchResult.Unmatched -> listOf(ErrorContainer, OnErrorContainer, "Unmatched / Rejected Alert", result.reason)
    }
    Surface(color = bg as androidx.compose.ui.graphics.Color, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title as String, style = MaterialTheme.typography.titleSmall, color = fg as androidx.compose.ui.graphics.Color)
            Text(desc as String, style = MaterialTheme.typography.bodySmall, color = fg)
        }
    }
}

@Composable
private fun ReconItemCard(item: ReconciliationItem) {
    val (bg, fg) = when (item.status) {
        ReconciliationStatus.MATCHED -> MintContainer to OnMintContainer
        ReconciliationStatus.AMOUNT_MISMATCH, ReconciliationStatus.DUPLICATE_UTR -> ErrorContainer to OnErrorContainer
        else -> AmberContainer to OnAmberContainer
    }
    Surface(color = bg, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${item.status.name} • ${item.orderId}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold), color = fg)
                Text(item.utr, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = fg)
            }
            Text(item.note, style = MaterialTheme.typography.bodySmall, color = fg)
        }
    }
}

@Composable
private fun DeveloperIntegrationCard(
    settings: MerchantSettings,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val demoPayload = """{"event":"PAID","orderId":"ORD-HB-1001","amountPaise":49900}"""
    val demoTs = remember { Date().time / 1000L }
    val sig = remember(demoTs) { PayLiteEngine.computeWebhookSignature(demoTs, demoPayload, "whsec_demo_secret") }
    val payJsSnippet = remember { PayLiteEngine.buildPayJsSnippet(49900L, "tok_srv_signed_882a") }

    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Merchant API & Webhook Console", style = MaterialTheme.typography.titleMedium)
            Text("API Key: ${settings.apiKeyHint}  •  Secret: ${settings.webhookSecretHint}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono))
            Text("Note: Secrets live server-side; the app displays previews only.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Text("REST Endpoints", style = MaterialTheme.typography.labelLarge)
            Text(
                "POST /api/v1/payments  (idempotent by orderId)\nGET  /api/v1/payments/:id\nRetries: 5 attempts with exponential backoff",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono)
            )
            HorizontalDivider()
            Text("Live HMAC-SHA256 Signature Sample", style = MaterialTheme.typography.labelLarge)
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                Text(
                    "X-Timestamp: $demoTs\nX-Signature: $sig",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    modifier = Modifier.padding(10.dp)
                )
            }
            HorizontalDivider()
            Text("/pay.js Modal Button Snippet", style = MaterialTheme.typography.labelLarge)
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                Text(
                    payJsSnippet,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    modifier = Modifier.padding(10.dp)
                )
            }
            Button(onClick = {
                ShareHelper.copyText(context, "PayLite /pay.js", payJsSnippet)
                onToast("Copied /pay.js snippet")
            }) { Text("Copy /pay.js Snippet") }
        }
    }
}
