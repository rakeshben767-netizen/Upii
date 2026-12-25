package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.FunnelEventType
import com.example.data.MerchantSettings
import com.example.data.PaymentMode
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.domain.LocalizedCopy
import com.example.domain.PayLiteEngine
import com.example.ui.components.EmptyStateView
import com.example.ui.components.InfoBanner
import com.example.ui.components.QrCodeCard
import com.example.ui.components.ReceiptDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.InfoBlueContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnInfoBlueContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

@Composable
fun CheckoutScreen(
    sessions: List<PaymentSession>,
    selectedSessionId: String?,
    settings: MerchantSettings,
    nowEpochMs: Long,
    isBusy: Boolean,
    copy: LocalizedCopy,
    onSelectSession: (String) -> Unit,
    onGoToStore: () -> Unit,
    onPromoteQueued: (PaymentSession) -> Unit,
    onMarkExpired: (PaymentSession) -> Unit,
    onCancelSession: (PaymentSession) -> Unit,
    onSubmitPaid: (PaymentSession, String, () -> Unit) -> Unit,
    onPlaceCod: (PaymentSession) -> Unit,
    onRecordFunnel: (FunnelEventType, String) -> Unit,
    onCreateTicket: (String, String, String, () -> Unit) -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val session = sessions.firstOrNull { it.id == selectedSessionId } ?: sessions.firstOrNull()

    var chosenMode by remember(session?.id) { mutableStateOf(session?.parsedMode ?: PaymentMode.UPI) }
    var utrInput by remember(session?.id) { mutableStateOf(session?.utr ?: "") }
    var showReceipt by remember { mutableStateOf(false) }
    var showTicketDialog by remember { mutableStateOf(false) }
    var upiLaunchFailed by remember(session?.id) { mutableStateOf(false) }

    // Server-controlled expiry auto-transition & queue promotion
    LaunchedEffect(session?.id, session?.state, nowEpochMs) {
        if (session == null) return@LaunchedEffect
        if (session.parsedState == SessionState.ACTIVE && session.expiresAtEpochMs in 1..nowEpochMs) {
            onMarkExpired(session)
        } else if (session.parsedState == SessionState.QUEUED) {
            // Check every 3 seconds if the active slot opened
            if ((nowEpochMs / 1000L) % 3L == 0L) onPromoteQueued(session)
        }
    }

    if (session == null) {
        EmptyStateView(
            title = "No checkout session yet",
            subtitle = "Pick any item in the Demo Store to test PayLite's UPI QR, 5-minute countdown, FIFO queue, and COD checkout.",
            actionLabel = "Open Demo Store",
            onAction = onGoToStore
        )
        return
    }

    val upiUri = remember(session.merchantUpiId, session.payeeName, session.amountPaise, session.orderId) {
        PayLiteEngine.buildUpiDeepLink(
            upiId = session.merchantUpiId,
            payeeName = session.payeeName,
            amountPaise = session.amountPaise,
            note = session.orderId
        )
    }
    val remainingMs = (session.expiresAtEpochMs - nowEpochMs).coerceAtLeast(0L)
    val state = session.parsedState

    if (showReceipt) {
        ReceiptDialog(
            session = session,
            appName = settings.appName,
            disclaimerLabel = copy.confirmedBySeller,
            onDismiss = { showReceipt = false }
        )
    }

    if (showTicketDialog) {
        SupportTicketDialog(
            orderId = session.orderId,
            onDismiss = { showTicketDialog = false },
            onSubmit = { subj, msg ->
                onCreateTicket(session.id, subj, msg) { showTicketDialog = false }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 920.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Order Summary Header
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = session.orderId,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                StatusPill(state)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(session.productTitle, style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        "Payee: ${session.payeeName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    PayLiteEngine.formatInr(session.amountPaise),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (state == SessionState.ACTIVE) {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    color = if (remainingMs < 60_000L) ErrorContainer else InfoBlueContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Schedule,
                                            contentDescription = "Server countdown",
                                            tint = if (remainingMs < 60_000L) OnErrorContainer else OnInfoBlueContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            "Slot reserved • ${PayLiteEngine.formatCountdown(remainingMs)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                            color = if (remainingMs < 60_000L) OnErrorContainer else OnInfoBlueContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // State-specific UI
                when (state) {
                    SessionState.QUEUED -> {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = AmberContainer),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = OnAmberContainer, modifier = Modifier.size(40.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "You are #${maxOf(1, session.queuePosition.toInt())} in the checkout queue",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = OnAmberContainer
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Only one buyer pays this UPI ID at a time to prevent amount conflicts. You'll be promoted automatically when the slot frees.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnAmberContainer
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { onPromoteQueued(session) }) { Text("Check Slot Now") }
                                        OutlinedButton(onClick = { onCancelSession(session) }) { Text("Cancel") }
                                    }
                                }
                            }
                        }
                    }

                    SessionState.UNDER_REVIEW -> {
                        item {
                            ResultBannerCard(
                                title = "Payment Under Review",
                                subtitle = if (session.utr.isNotBlank()) {
                                    "UTR ${session.utr} received. ${copy.underReviewNote}\n${copy.doublePayWarning}"
                                } else {
                                    "${copy.underReviewNote}\n${copy.doublePayWarning}"
                                },
                                containerColor = AmberContainer,
                                contentColor = OnAmberContainer,
                                showReceiptButton = true,
                                onViewReceipt = { showReceipt = true },
                                onSupport = { showTicketDialog = true }
                            )
                        }
                    }

                    SessionState.PAID, SessionState.RECONCILED -> {
                        item {
                            ResultBannerCard(
                                title = if (state == SessionState.RECONCILED) "Payment Reconciled" else "Order Approved (Paid)",
                                subtitle = "${copy.confirmedBySeller}${if (session.utr.isNotBlank()) " • UTR ${session.utr}" else ""}",
                                containerColor = MintContainer,
                                contentColor = OnMintContainer,
                                showReceiptButton = true,
                                onViewReceipt = { showReceipt = true },
                                onSupport = { showTicketDialog = true }
                            )
                        }
                    }

                    SessionState.COD_PLACED -> {
                        item {
                            ResultBannerCard(
                                title = "Cash on Delivery Placed",
                                subtitle = "Order placed — money has NOT been received yet. Pay cash on delivery.",
                                containerColor = InfoBlueContainer,
                                contentColor = OnInfoBlueContainer,
                                showReceiptButton = true,
                                onViewReceipt = { showReceipt = true },
                                onSupport = { showTicketDialog = true }
                            )
                        }
                    }

                    SessionState.FAILED, SessionState.CANCELLED, SessionState.REFUND_NOTED -> {
                        item {
                            ResultBannerCard(
                                title = "Order ${state.label}",
                                subtitle = "If money was debited from your bank account, submit a support ticket with your 12-digit UTR.",
                                containerColor = ErrorContainer,
                                contentColor = OnErrorContainer,
                                showReceiptButton = true,
                                onViewReceipt = { showReceipt = true },
                                onSupport = { showTicketDialog = true }
                            )
                        }
                    }

                    SessionState.EXPIRED -> {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    InfoBanner(
                                        text = "Session timer expired and the slot was released. If you already transferred money, submit your UTR below — do NOT pay again.",
                                        containerColor = ErrorContainer,
                                        contentColor = OnErrorContainer
                                    )
                                    OutlinedTextField(
                                        value = utrInput,
                                        onValueChange = { utrInput = it.filter { c -> c.isDigit() }.take(12) },
                                        label = { Text(copy.enterUtrHint) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.fillMaxWidth().testTag("expired_utr_input")
                                    )
                                    Button(
                                        onClick = { onSubmitPaid(session, utrInput) {} },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("expired_submit_utr_btn")
                                    ) {
                                        Text(copy.iAlreadyPaid)
                                    }
                                    TextButton(onClick = onGoToStore) { Text("Start fresh checkout in Store") }
                                }
                            }
                        }
                    }

                    else -> {
                        // ACTIVE / CREATED / PROCESSING checkout view
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = chosenMode == PaymentMode.UPI,
                                    onClick = { chosenMode = PaymentMode.UPI },
                                    label = { Text("UPI (0% fee)") },
                                    modifier = Modifier.testTag("mode_upi_chip")
                                )
                                FilterChip(
                                    selected = chosenMode == PaymentMode.COD,
                                    onClick = { chosenMode = PaymentMode.COD },
                                    label = { Text(copy.cashOnDelivery) },
                                    leadingIcon = { Icon(Icons.Outlined.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    modifier = Modifier.testTag("mode_cod_chip")
                                )
                            }
                        }

                        if (chosenMode == PaymentMode.COD) {
                            item {
                                Card(
                                    shape = MaterialTheme.shapes.large,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(copy.cashOnDelivery, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Placing a COD order records status COD_PLACED (order placed, not money received) and immediately frees the UPI slot for the next buyer.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = { onPlaceCod(session) },
                                            enabled = !isBusy,
                                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("confirm_cod_btn")
                                        ) {
                                            Text("Confirm Cash on Delivery (${PayLiteEngine.formatInr(session.amountPaise)})")
                                        }
                                    }
                                }
                            }
                        } else {
                            // UPI Checkout: Mobile = Button first, QR second; Wide = QR first beside controls
                            item {
                                val upiControls: @Composable (Modifier) -> Unit = { mod ->
                                    Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        InfoBanner(text = copy.verifyPayeeNote)

                                        Button(
                                            onClick = {
                                                onRecordFunnel(FunnelEventType.UPI_TAPPED, "UPI")
                                                val ok = ShareHelper.launchUpiApp(context, upiUri)
                                                upiLaunchFailed = !ok
                                                if (!ok) onToast("No UPI app detected — scan QR or copy UPI ID below.")
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(54.dp)
                                                .testTag("open_upi_app_btn")
                                        ) {
                                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(copy.payWithUpi, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                        }

                                        if (upiLaunchFailed) {
                                            InfoBanner(
                                                text = "UPI app did not open. Copy UPI ID & exact amount below or scan the QR from another phone.",
                                                containerColor = ErrorContainer,
                                                contentColor = OnErrorContainer
                                            )
                                        }

                                        // Fallbacks: Copy UPI ID & Copy Amount
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = {
                                                    ShareHelper.copyText(context, "UPI ID", session.merchantUpiId)
                                                    onToast("UPI ID copied: ${session.merchantUpiId}")
                                                },
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("copy_upi_btn")
                                            ) {
                                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(copy.copyUpiId, maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val plain = PayLiteEngine.formatAmountPlain(session.amountPaise)
                                                    ShareHelper.copyText(context, "Amount", plain)
                                                    onToast("Amount copied: ₹$plain")
                                                },
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("copy_amount_btn")
                                            ) {
                                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(copy.copyAmount, maxLines = 1)
                                            }
                                        }

                                        // 3 short steps
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = MaterialTheme.shapes.medium,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("1. ${copy.step1}", style = MaterialTheme.typography.bodySmall)
                                                Text("2. ${copy.step2}", style = MaterialTheme.typography.bodySmall)
                                                Text("3. ${copy.step3}", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }

                                        HorizontalDivider()

                                        // "I have paid" + optional 12-digit UTR
                                        Text(
                                            "Already completed the transfer?",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        OutlinedTextField(
                                            value = utrInput,
                                            onValueChange = { utrInput = it.filter { c -> c.isDigit() }.take(12) },
                                            label = { Text("${copy.enterUtrHint} (optional)") },
                                            placeholder = { Text("e.g. 412345678901") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.fillMaxWidth().testTag("checkout_utr_input")
                                        )
                                        Button(
                                            onClick = { onSubmitPaid(session, utrInput) {} },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("i_have_paid_btn")
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(copy.iHavePaid, fontWeight = FontWeight.Bold)
                                        }
                                        Text(
                                            copy.underReviewNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = { onCancelSession(session) },
                                            modifier = Modifier.align(Alignment.End)
                                        ) {
                                            Text("Cancel & free slot", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }

                                val qrBlock: @Composable (Modifier) -> Unit = { mod ->
                                    QrCodeCard(
                                        upiUri = upiUri,
                                        payeeName = session.payeeName,
                                        amountPaise = session.amountPaise,
                                        onShareQr = { bmp ->
                                            onRecordFunnel(FunnelEventType.QR_DOWNLOADED, "UPI")
                                            ShareHelper.shareBitmapPng(
                                                context,
                                                bmp,
                                                "paylite_${session.orderId}.png",
                                                "Pay ${PayLiteEngine.formatInr(session.amountPaise)} to ${session.payeeName} (${session.merchantUpiId})"
                                            )
                                        },
                                        modifier = mod
                                    )
                                }

                                if (isWide) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        qrBlock(Modifier.weight(0.45f))
                                        upiControls(Modifier.weight(0.55f))
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        upiControls(Modifier.fillMaxWidth())
                                        qrBlock(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                }

                // Recent Sessions Selector (lets user jump between active/queued/review orders)
                if (sessions.size > 1) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text("Recent Sessions (${sessions.size})", style = MaterialTheme.typography.titleSmall)
                    }
                    items(sessions.take(6), key = { it.id }) { s ->
                        val isSelected = s.id == session.id
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSession(s.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.orderId, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono))
                                    Text(s.productTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        PayLiteEngine.formatInr(s.amountPaise),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    StatusPill(s.parsedState)
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}

@Composable
private fun ResultBannerCard(
    title: String,
    subtitle: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    showReceiptButton: Boolean,
    onViewReceipt: () -> Unit,
    onSupport: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = contentColor)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = contentColor)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showReceiptButton) {
                    Button(onClick = onViewReceipt, modifier = Modifier.testTag("view_receipt_btn")) {
                        Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Receipt")
                    }
                }
                OutlinedButton(onClick = onSupport, modifier = Modifier.testTag("raise_ticket_btn")) {
                    Icon(Icons.Outlined.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Support")
                }
            }
        }
    }
}

@Composable
private fun SupportTicketDialog(
    orderId: String,
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit,
) {
    var subject by remember { mutableStateOf("Payment help for $orderId") }
    var message by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Raise Support Ticket") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Message / UTR details") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(subject, message) },
                enabled = subject.trim().length >= 2 && message.trim().length >= 5
            ) {
                Text("Submit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
