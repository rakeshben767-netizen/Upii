package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BankConfig
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.data.UserProfile
import com.example.domain.AutoPayOutcome
import com.example.domain.PayLiteEngine
import com.example.domain.QrCodeGenerator
import com.example.ui.screens.parseBrandColorSafe
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper
import com.example.util.UpiAppTarget

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandedCheckoutSheet(
    session: PaymentSession,
    profile: UserProfile?,
    isAdmin: Boolean,
    nowEpochMs: Long,
    autoPayOutcome: AutoPayOutcome?,
    onDismiss: () -> Unit,
    onSubmitUtr: (String) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val brandColor = remember(profile?.brandColorHex) {
        parseBrandColorSafe(profile?.brandColorHex ?: "#0B3B2E")
    }
    val businessName = profile?.effectiveBusinessName?.ifBlank { session.payeeName } ?: session.payeeName
    val bank = profile?.parsedBank ?: BankConfig.HDFC

    val upiUri = remember(session.merchantUpiId, businessName, session.amountPaise, session.orderId) {
        PayLiteEngine.buildUpiDeepLink(
            upiId = session.merchantUpiId,
            payeeName = businessName,
            amountPaise = session.amountPaise,
            note = session.orderId
        )
    }
    val qrBitmap = remember(upiUri, profile?.brandColorHex) {
        val fgInt = try {
            android.graphics.Color.parseColor((profile?.brandColorHex ?: "#0B3B2E").trim())
        } catch (_: Exception) {
            android.graphics.Color.parseColor("#0B3B2E")
        }
        runCatching { QrCodeGenerator.renderBitmap(upiUri, 420, foregroundColor = fgInt) }.getOrNull()
    }
    val remainingMs = (session.expiresAtEpochMs - nowEpochMs).coerceAtLeast(0L)
    var utrInput by remember(session.id) { mutableStateOf(session.utr) }

    val isSuccess = session.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED) || autoPayOutcome is AutoPayOutcome.AutoPaid
    val successScale by animateFloatAsState(
        targetValue = if (isSuccess) 1f else 0.8f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "success_scale"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("branded_checkout_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Razorpay-style Branded Gradient Header
            val merchantInitials = remember(businessName) {
                businessName.split(" ").filter { it.isNotBlank() }.take(2)
                    .joinToString("") { it.first().uppercase() }.ifBlank { "PL" }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(DeepEmerald, brandColor)))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Text(
                            merchantInitials,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            businessName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${session.productTitle} • ${session.orderId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                "0% Fee • Direct UPI",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close checkout", tint = Color.White)
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Outlined.AccessTime, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                Text(
                                    PayLiteEngine.formatCountdown(remainingMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Razorpay-style Payable Amount Banner
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (session.uniquePaiseOffset > 0L) "Pay exact amount for bank matching" else "Payable Amount (Direct UPI)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        PayLiteEngine.formatInr(session.amountPaise, includeDecimals = session.uniquePaiseOffset > 0L),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = DeepEmerald,
                        modifier = Modifier.testTag("checkout_exact_amount_text")
                    )
                    if (session.uniquePaiseOffset > 0L) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Base ${PayLiteEngine.formatInr(session.effectiveBaseAmountPaise)} + ₹0.${"%02d".format(session.uniquePaiseOffset)} unique ID",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (session.amountPaise > PayLiteEngine.UPI_BANK_LIMIT_PAISE) {
                        Spacer(Modifier.height(6.dp))
                        Surface(color = AmberContainer, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                "Note: Bank/NPCI UPI apps typically limit a single transfer to ₹1,00,000.",
                                style = MaterialTheme.typography.labelSmall,
                                color = OnAmberContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(session.parsedState)
                        TextButton(
                            onClick = {
                                ShareHelper.copyText(context, "Exact INR Amount", PayLiteEngine.formatAmountPlain(session.amountPaise))
                                onToast("Copied ${PayLiteEngine.formatInr(session.amountPaise, true)}")
                            }
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy exact")
                        }
                    }
                }
            }

            AnimatedContent(targetState = isSuccess, label = "checkout_result_anim") { paid ->
                if (paid) {
                    val outcome = autoPayOutcome as? AutoPayOutcome.AutoPaid
                    Surface(
                        color = MintContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth().testTag("checkout_success_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .scale(successScale)
                                    .background(brandColor, CircleShape)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Payment verified", tint = Color.White, modifier = Modifier.size(38.dp))
                            }
                            Text(
                                if (session.parsedState == SessionState.PAID || session.parsedState == SessionState.RECONCILED) "Payment Confirmed!" else "Auto-PAID Rules Passed!",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = OnMintContainer
                            )
                            Text(
                                text = "UTR: ${outcome?.utr ?: session.utr} • DKIM: ${outcome?.dkimDomain ?: session.dkimVerifiedDomain.ifBlank { bank.dkimDomain }}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                color = OnMintContainer,
                                textAlign = TextAlign.Center
                            )
                            val sig = outcome?.webhookSignature ?: session.webhookSignaturePreview
                            if (sig.isNotBlank()) {
                                Surface(color = Color.White.copy(alpha = 0.7f), shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "Signed Webhook Preview\nX-Signature: ${sig.take(36)}…",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = OnMintContainer,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                            if (session.parsedState !in setOf(SessionState.PAID, SessionState.RECONCILED)) {
                                Text(
                                    "Test mode note: in production, your backend server writes PAID to Firestore and POSTs the signed webhook.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnMintContainer,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val receipt = PayLiteEngine.buildReceiptText(session, businessName)
                                        ShareHelper.openWhatsAppShare(context, receipt)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("checkout_share_receipt_btn")
                                ) {
                                    Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Receipt", maxLines = 1)
                                }
                                Button(
                                    onClick = onDismiss,
                                    colors = ButtonDefaults.buttonColors(containerColor = brandColor),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("Done", maxLines = 1)
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // QR Code
                        if (qrBitmap != null) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Image(
                                        bitmap = qrBitmap.asImageBitmap(),
                                        contentDescription = "UPI QR code for ${PayLiteEngine.formatInr(session.amountPaise, true)}",
                                        modifier = Modifier.size(188.dp).padding(10.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Scan with any UPI app • ${session.merchantUpiId}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Dedicated GPay / PhonePe / Paytm buttons
                        Text("Pay instantly with", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UpiAppButton(
                                label = "GPay",
                                color = Color(0xFF1A73E8),
                                modifier = Modifier.weight(1f).testTag("btn_pay_gpay"),
                                onClick = {
                                    if (!ShareHelper.launchSpecificUpiApp(context, upiUri, UpiAppTarget.GPAY)) {
                                        onToast("No UPI app installed on this device")
                                    }
                                }
                            )
                            UpiAppButton(
                                label = "PhonePe",
                                color = Color(0xFF5F259F),
                                modifier = Modifier.weight(1f).testTag("btn_pay_phonepe"),
                                onClick = {
                                    if (!ShareHelper.launchSpecificUpiApp(context, upiUri, UpiAppTarget.PHONEPE)) {
                                        onToast("No UPI app installed on this device")
                                    }
                                }
                            )
                            UpiAppButton(
                                label = "Paytm",
                                color = Color(0xFF00BAF2),
                                modifier = Modifier.weight(1f).testTag("btn_pay_paytm"),
                                onClick = {
                                    if (!ShareHelper.launchSpecificUpiApp(context, upiUri, UpiAppTarget.PAYTM)) {
                                        onToast("No UPI app installed on this device")
                                    }
                                }
                            )
                        }

                        // Any UPI app chooser & Copy UPI ID fallback
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!ShareHelper.launchUpiApp(context, upiUri)) {
                                        onToast("No UPI app found — copy UPI ID or scan QR")
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("btn_pay_any_upi")
                            ) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Any UPI app", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    ShareHelper.copyText(context, "UPI ID", session.merchantUpiId)
                                    onToast("Copied ${session.merchantUpiId}")
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("btn_copy_upi_id")
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy UPI ID", maxLines = 1)
                            }
                        }

                        // Sticky-style Pay Now CTA
                        Button(
                            onClick = {
                                if (!ShareHelper.launchUpiApp(context, upiUri)) {
                                    ShareHelper.copyText(context, "UPI ID", session.merchantUpiId)
                                    onToast("UPI ID copied — open your UPI app or scan QR")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = brandColor),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("btn_sticky_pay_now")
                        ) {
                            Text(
                                "Pay Now • ${PayLiteEngine.formatInr(session.amountPaise, session.uniquePaiseOffset > 0L)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        // Waiting for payment / Under Review status + Approve/Reject
                        if (session.parsedState == SessionState.UNDER_REVIEW || autoPayOutcome is AutoPayOutcome.UnderReview) {
                            val reason = (autoPayOutcome as? AutoPayOutcome.UnderReview)?.reason ?: session.bankAlertNote.ifBlank { "Awaiting bank alert confirmation" }
                            Surface(
                                color = AmberContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth().testTag("checkout_under_review_banner")
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Confirmation Pending — Check Bank", style = MaterialTheme.typography.titleSmall, color = OnAmberContainer, fontWeight = FontWeight.Bold)
                                    Text(reason, style = MaterialTheme.typography.bodySmall, color = OnAmberContainer)
                                    if (isAdmin) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = onApprove, modifier = Modifier.weight(1f).height(48.dp)) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Approve")
                                            }
                                            OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f).height(48.dp)) {
                                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Reject")
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.AccessTime, contentDescription = null, tint = brandColor, modifier = Modifier.size(18.dp))
                                    Text(
                                        "Waiting for payment • Window expires in ${PayLiteEngine.formatCountdown(remainingMs)}. Auto-confirmed only by DKIM-verified ${bank.displayName} alert.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        HorizontalDivider()

                        // Manual claim fallback (never auto-marks PAID)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = utrInput,
                                onValueChange = { if (it.length <= 12) utrInput = it.filter(Char::isDigit) },
                                label = { Text("Optional 12-digit ref") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("sheet_utr_input")
                            )
                            Button(
                                onClick = { onSubmitUtr(utrInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.height(54.dp).testTag("sheet_paid_btn")
                            ) {
                                Text("I paid")
                            }
                        }
                        Text(
                            "A button tap never marks PAID. Money goes directly to ${session.merchantUpiId}; PayLite never holds funds.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpiAppButton(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.height(48.dp)
    ) {
        Text(label, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
