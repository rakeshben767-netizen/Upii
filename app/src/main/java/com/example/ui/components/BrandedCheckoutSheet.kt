package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BankConfig
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.data.UserProfile
import com.example.domain.AutoPayOutcome
import com.example.domain.PayLiteEngine
import com.example.domain.QrCodeGenerator
import com.example.ui.theme.JetBrainsMono
import com.example.util.ShareHelper
import com.example.util.UpiAppTarget

private val CosmicAbyss = Color(0xFF040615)
private val CosmicNavy = Color(0xFF0A0F2E)
private val CosmicIndigo = Color(0xFF17144A)
private val NeonCyan = Color(0xFF22D3EE)
private val ElectricBlue = Color(0xFF3B82F6)
private val NeonViolet = Color(0xFF8B5CF6)
private val NeonMagenta = Color(0xFFC026D3)
private val GoldBorder = Color(0xFFD9B25F)
private val GoldSoft = Color(0xFFF3DCA0)
private val GlassDark = Color(0xB80B1233)
private val MutedIce = Color(0xFFA5B4FC)
private val SoftSlate = Color(0xFF94A3B8)
private val MintGlow = Color(0xFF34D399)
private val AmberText = Color(0xFFFDE68A)
private val AmberBg = Color(0x4078350F)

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
    val qrBitmap = remember(upiUri) {
        val fgInt = android.graphics.Color.parseColor("#0A0F2E")
        runCatching { QrCodeGenerator.renderBitmap(upiUri, 512, foregroundColor = fgInt) }.getOrNull()
    }
    val remainingMs = (session.expiresAtEpochMs - nowEpochMs).coerceAtLeast(0L)
    var utrInput by remember(session.id) { mutableStateOf(session.utr) }

    val merchantInitials = remember(businessName) {
        businessName.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { "PL" }
    }
    val formattedExact = remember(session.amountPaise) {
        PayLiteEngine.formatInr(session.amountPaise, includeDecimals = true)
    }
    val formattedCompact = remember(session.amountPaise, session.uniquePaiseOffset) {
        PayLiteEngine.formatInr(session.amountPaise, includeDecimals = session.uniquePaiseOffset > 0L)
    }
    val amountWhole = remember(formattedExact) { formattedExact.substringBeforeLast('.') }
    val amountDecimals = remember(formattedExact) {
        if (formattedExact.contains('.')) "." + formattedExact.substringAfterLast('.') else ".00"
    }

    val isSuccess = session.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED) || autoPayOutcome is AutoPayOutcome.AutoPaid
    val successScale by animateFloatAsState(
        targetValue = if (isSuccess) 1f else 0.8f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "success_scale"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CosmicAbyss,
        contentColor = Color.White,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("branded_checkout_sheet")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(CosmicAbyss, CosmicNavy, CosmicIndigo, CosmicAbyss))
                )
        ) {
            CosmicNeonBackdrop(modifier = Modifier.matchParentSize())

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Handle Indicator
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.25f))
                )

                // Top Header Bar: Circular Back | Centered PayLite Logo | 100% SECURE pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Close checkout",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Brush.linearGradient(listOf(NeonCyan, ElectricBlue)))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "PayLite",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = (-0.4).sp
                            ),
                            color = Color.White
                        )
                    }

                    Surface(
                        color = Color(0x99071A2F),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            Brush.horizontalGradient(listOf(MintGlow.copy(alpha = 0.85f), NeonCyan.copy(alpha = 0.7f)))
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "100% SECURE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.5.sp
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Merchant Identity Row (Gold monogram + business name — NO "Verified Merchant" badge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF101322))
                            .border(1.2.dp, GoldBorder.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = merchantInitials,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            ),
                            color = GoldSoft
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = businessName.uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.2.sp
                            ),
                            color = Color.White.copy(alpha = 0.96f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (session.productTitle.isNotBlank()) {
                            Text(
                                text = session.productTitle.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.4.sp,
                                    fontSize = 10.sp
                                ),
                                color = GoldSoft.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Amount & Countdown Row (NO "Inclusive of all taxes")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Paying to",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedIce.copy(alpha = 0.85f)
                        )
                        Text(
                            text = businessName.uppercase(),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    ShareHelper.copyText(context, "Order ID", session.orderId)
                                    onToast("Copied Order #${session.orderId}")
                                }
                                .padding(vertical = 2.dp, horizontal = 2.dp)
                        ) {
                            Text(
                                text = "Order #${session.orderId}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = SoftSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy order ID",
                                tint = MutedIce,
                                modifier = Modifier.size(13.dp)
                            )
                        }

                        Text(
                            text = buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                ) { append(amountWhole) }
                                withStyle(
                                    SpanStyle(
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                ) { append(amountDecimals) }
                            },
                            fontFamily = JetBrainsMono,
                            maxLines = 1,
                            modifier = Modifier.testTag("checkout_exact_amount_text")
                        )
                        if (session.uniquePaiseOffset > 0L) {
                            Text(
                                text = "Base ${PayLiteEngine.formatInr(session.effectiveBaseAmountPaise)} + ₹0.${"%02d".format(session.uniquePaiseOffset)} match ID",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = NeonCyan.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Spacer(Modifier.width(10.dp))

                    // Glowing frosted Expires In card
                    Surface(
                        color = GlassDark,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            Brush.linearGradient(
                                listOf(NeonCyan.copy(alpha = 0.55f), NeonViolet.copy(alpha = 0.45f))
                            )
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccessTime,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Expires in",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = PayLiteEngine.formatCountdown(remainingMs),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = NeonCyan
                            )
                        }
                    }
                }

                if (session.amountPaise > PayLiteEngine.UPI_BANK_LIMIT_PAISE) {
                    Surface(
                        color = AmberBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AmberText.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Note: Bank/NPCI UPI apps typically limit a single transfer to ₹1,00,000.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                AnimatedContent(targetState = isSuccess, label = "checkout_result_anim") { paid ->
                    if (paid) {
                        val outcome = autoPayOutcome as? AutoPayOutcome.AutoPaid
                        Surface(
                            color = GlassDark,
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(
                                1.5.dp,
                                Brush.linearGradient(listOf(MintGlow, NeonCyan, NeonViolet))
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("checkout_success_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(66.dp)
                                        .scale(successScale)
                                        .background(
                                            Brush.linearGradient(listOf(MintGlow, NeonCyan)),
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Payment verified",
                                        tint = CosmicAbyss,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                                Text(
                                    text = if (session.parsedState == SessionState.PAID || session.parsedState == SessionState.RECONCILED) {
                                        "Payment Confirmed!"
                                    } else {
                                        "Auto-PAID Rules Passed!"
                                    },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color.White
                                )
                                Text(
                                    text = "UTR: ${outcome?.utr ?: session.utr} • DKIM: ${outcome?.dkimDomain ?: session.dkimVerifiedDomain.ifBlank { bank.dkimDomain }}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                    color = NeonCyan,
                                    textAlign = TextAlign.Center
                                )
                                val sig = outcome?.webhookSignature ?: session.webhookSignaturePreview
                                if (sig.isNotBlank()) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Signed Webhook Preview\nX-Signature: ${sig.take(36)}…",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MutedIce,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                                if (session.parsedState !in setOf(SessionState.PAID, SessionState.RECONCILED)) {
                                    Text(
                                        text = "Test mode note: in production, your backend server writes PAID to Firestore and POSTs the signed webhook.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftSlate,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val receipt = PayLiteEngine.buildReceiptText(session, businessName)
                                            ShareHelper.openWhatsAppShare(context, receipt)
                                        },
                                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("checkout_share_receipt_btn")
                                    ) {
                                        Icon(Icons.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Receipt", maxLines = 1)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Brush.horizontalGradient(listOf(ElectricBlue, NeonViolet, NeonMagenta)))
                                            .clickable(onClick = onDismiss),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(13.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Glowing Neon QR Frame — NO UPI ID or Copy bar below QR!
                            if (qrBitmap != null) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .shadow(
                                            elevation = 22.dp,
                                            shape = RoundedCornerShape(28.dp),
                                            ambientColor = NeonCyan,
                                            spotColor = NeonViolet
                                        )
                                        .border(
                                            width = 2.dp,
                                            brush = Brush.linearGradient(listOf(NeonCyan, ElectricBlue, NeonViolet, NeonMagenta)),
                                            shape = RoundedCornerShape(28.dp)
                                        )
                                        .padding(7.dp)
                                ) {
                                    // Corner bracket glow accent layer
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(Color.White)
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Image(
                                                    bitmap = qrBitmap.asImageBitmap(),
                                                    contentDescription = "UPI QR code for ${PayLiteEngine.formatInr(session.amountPaise, true)}",
                                                    modifier = Modifier.size(204.dp)
                                                )
                                                QrCornerBrackets(modifier = Modifier.size(218.dp))
                                            }
                                            Text(
                                                text = "Scan with any UPI app",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                                color = Color(0xFF1E293B),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }

                            // — PAY USING UPI — divider
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = NeonCyan.copy(alpha = 0.25f)
                                )
                                Text(
                                    text = "PAY USING UPI",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.6.sp,
                                        fontSize = 10.sp
                                    ),
                                    color = MutedIce.copy(alpha = 0.8f)
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = NeonViolet.copy(alpha = 0.25f)
                                )
                            }

                            // Glowing Glass UPI Card (launches chooser)
                            Surface(
                                color = Color(0xC20C1438),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(
                                    1.2.dp,
                                    Brush.horizontalGradient(
                                        listOf(NeonCyan.copy(alpha = 0.65f), ElectricBlue.copy(alpha = 0.55f), NeonViolet.copy(alpha = 0.65f))
                                    )
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        if (!ShareHelper.launchUpiApp(context, upiUri)) {
                                            onToast("No UPI app found — please scan the QR code")
                                        }
                                    }
                                    .testTag("btn_pay_any_upi")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    UpiWordmarkBadge()
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(34.dp)
                                            .background(Color.White.copy(alpha = 0.18f))
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "UPI",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Pay instantly via any UPI app",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedIce.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "Open UPI app chooser",
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            // Compact GPay / PhonePe / Paytm quick buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UpiQuickChip(
                                    label = "GPay",
                                    accent = Color(0xFF4285F4),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("btn_pay_gpay"),
                                    onClick = {
                                        if (!ShareHelper.launchSpecificUpiApp(context, upiUri, UpiAppTarget.GPAY)) {
                                            onToast("GPay not available — scan QR or pick another UPI app")
                                        }
                                    }
                                )
                                UpiQuickChip(
                                    label = "PhonePe",
                                    accent = Color(0xFF8B5CF6),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("btn_pay_phonepe"),
                                    onClick = {
                                        if (!ShareHelper.launchSpecificUpiApp(context, upiUri, UpiAppTarget.PHONEPE)) {
                                            onToast("PhonePe not available — scan QR or pick another UPI app")
                                        }
                                    }
                                )
                                UpiQuickChip(
                                    label = "Paytm",
                                    accent = Color(0xFF06B6D4),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("btn_pay_paytm"),
                                    onClick = {
                                        if (!ShareHelper.launchSpecificUpiApp(context, upiUri, UpiAppTarget.PAYTM)) {
                                            onToast("Paytm not available — scan QR or pick another UPI app")
                                        }
                                    }
                                )
                            }

                            // Vivid Blue -> Violet -> Magenta Primary CTA Button
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .shadow(
                                        elevation = 16.dp,
                                        shape = RoundedCornerShape(16.dp),
                                        ambientColor = ElectricBlue,
                                        spotColor = NeonMagenta
                                    )
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(ElectricBlue, Color(0xFF6366F1), NeonViolet, NeonMagenta)
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Brush.horizontalGradient(
                                            listOf(Color.White.copy(alpha = 0.55f), NeonCyan.copy(alpha = 0.4f), Color.White.copy(alpha = 0.35f))
                                        ),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        if (!ShareHelper.launchUpiApp(context, upiUri)) {
                                            onToast("No UPI app installed — please scan the QR code")
                                        }
                                    }
                                    .testTag("btn_sticky_pay_now"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.18f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Pay $formattedCompact Securely",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.2.sp
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Trust Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                TrustMiniItem(Icons.Outlined.Shield, "256-bit Encrypted")
                                Box(Modifier.width(1.dp).height(12.dp).background(Color.White.copy(alpha = 0.18f)))
                                TrustMiniItem(Icons.Outlined.Bolt, "Direct UPI")
                                Box(Modifier.width(1.dp).height(12.dp).background(Color.White.copy(alpha = 0.18f)))
                                TrustMiniItem(Icons.Outlined.FavoriteBorder, "Made for India")
                            }

                            // Under Review banner or waiting note
                            if (session.parsedState == SessionState.UNDER_REVIEW || autoPayOutcome is AutoPayOutcome.UnderReview) {
                                val reason = (autoPayOutcome as? AutoPayOutcome.UnderReview)?.reason
                                    ?: session.bankAlertNote.ifBlank { "Awaiting bank alert confirmation" }
                                Surface(
                                    color = AmberBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, AmberText.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("checkout_under_review_banner")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Confirmation Pending — Check Bank",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = AmberText
                                        )
                                        Text(
                                            text = reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AmberText.copy(alpha = 0.92f)
                                        )
                                        if (isAdmin) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = onApprove,
                                                    colors = ButtonDefaults.buttonColors(containerColor = MintGlow, contentColor = CosmicAbyss),
                                                    modifier = Modifier.weight(1f).height(48.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Approve", fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = onReject,
                                                    border = BorderStroke(1.dp, AmberText.copy(alpha = 0.5f)),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                                    modifier = Modifier.weight(1f).height(48.dp)
                                                ) {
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
                                    color = Color(0x880B1333),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AccessTime,
                                            contentDescription = null,
                                            tint = NeonCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Waiting for payment • Window expires in ${PayLiteEngine.formatCountdown(remainingMs)}. Auto-confirmed only by DKIM-verified ${bank.displayName} alert.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedIce.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }

                            // Manual claim fallback (never auto-marks PAID)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = utrInput,
                                    onValueChange = { if (it.length <= 12) utrInput = it.filter(Char::isDigit) },
                                    label = { Text("Optional 12-digit ref", color = SoftSlate) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = NeonCyan,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                        focusedContainerColor = Color(0x800B1333),
                                        unfocusedContainerColor = Color(0x660B1333),
                                        cursorColor = NeonCyan
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheet_utr_input")
                                )
                                Button(
                                    onClick = { onSubmitUtr(utrInput) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF1E2952),
                                        contentColor = GoldSoft
                                    ),
                                    border = BorderStroke(1.dp, GoldBorder.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("sheet_paid_btn")
                                ) {
                                    Text("I paid", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Footer: Powered by PayLite + Secure Strip (NO UPI ID exposed)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Powered by",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftSlate
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "PayLite",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontStyle = FontStyle.Italic
                            ),
                            color = Color.White
                        )
                    }
                    Surface(
                        color = Color(0x660A122E),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = SoftSlate,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "PayLite Direct UPI • Never holds funds",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = SoftSlate
                                )
                            }
                            Text(
                                text = "A button tap never marks PAID. Verify bank credit first.",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = SoftSlate.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CosmicNeonBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Vibrant nebula radial glows
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x5522D3EE), Color(0x0022D3EE)),
                center = Offset(w * 0.22f, h * 0.14f),
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.22f, h * 0.14f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x66A855F7), Color(0x00A855F7)),
                center = Offset(w * 0.85f, h * 0.26f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * 0.85f, h * 0.26f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x4D2563EB), Color(0x002563EB)),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = w * 0.78f
            ),
            radius = w * 0.78f,
            center = Offset(w * 0.5f, h * 0.45f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x44C026D3), Color(0x00C026D3)),
                center = Offset(w * 0.82f, h * 0.82f),
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.82f, h * 0.82f)
        )

        // Luminous sweeping aurora wave arcs
        val wave1 = Path().apply {
            moveTo(0f, h * 0.19f)
            cubicTo(w * 0.32f, h * 0.08f, w * 0.65f, h * 0.28f, w, h * 0.17f)
        }
        drawPath(
            path = wave1,
            brush = Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.22f), NeonViolet.copy(alpha = 0.42f), NeonMagenta.copy(alpha = 0.18f))),
            style = Stroke(width = 48f, cap = StrokeCap.Round)
        )
        drawPath(
            path = wave1,
            brush = Brush.horizontalGradient(listOf(NeonCyan.copy(alpha = 0.48f), Color.White.copy(alpha = 0.28f), NeonViolet.copy(alpha = 0.48f))),
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )

        val wave2 = Path().apply {
            moveTo(0f, h * 0.56f)
            cubicTo(w * 0.25f, h * 0.47f, w * 0.72f, h * 0.66f, w, h * 0.52f)
        }
        drawPath(
            path = wave2,
            brush = Brush.horizontalGradient(listOf(ElectricBlue.copy(alpha = 0.18f), NeonCyan.copy(alpha = 0.32f), NeonViolet.copy(alpha = 0.2f))),
            style = Stroke(width = 36f, cap = StrokeCap.Round)
        )

        // Subtle starry sparkles
        val stars = listOf(
            Offset(0.08f, 0.09f) to 2.2f,
            Offset(0.91f, 0.08f) to 1.8f,
            Offset(0.14f, 0.31f) to 1.6f,
            Offset(0.89f, 0.35f) to 2.3f,
            Offset(0.06f, 0.52f) to 1.7f,
            Offset(0.94f, 0.58f) to 1.9f,
            Offset(0.12f, 0.76f) to 2.1f,
            Offset(0.86f, 0.89f) to 1.6f
        )
        stars.forEach { (pt, r) ->
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = r,
                center = Offset(w * pt.x, h * pt.y)
            )
        }
    }
}

@Composable
private fun QrCornerBrackets(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        val len = 18.dp.toPx()
        val r = 10.dp.toPx()
        val w = size.width
        val h = size.height

        // Top-left cyan
        drawPath(
            Path().apply {
                moveTo(0f, len)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                lineTo(len, 0f)
            },
            color = NeonCyan,
            style = stroke
        )
        // Top-right blue
        drawPath(
            Path().apply {
                moveTo(w - len, 0f)
                lineTo(w - r, 0f)
                quadraticTo(w, 0f, w, r)
                lineTo(w, len)
            },
            color = ElectricBlue,
            style = stroke
        )
        // Bottom-left violet
        drawPath(
            Path().apply {
                moveTo(0f, h - len)
                lineTo(0f, h - r)
                quadraticTo(0f, h, r, h)
                lineTo(len, h)
            },
            color = ElectricBlue,
            style = stroke
        )
        // Bottom-right magenta
        drawPath(
            Path().apply {
                moveTo(w - len, h)
                lineTo(w - r, h)
                quadraticTo(w, h, w, h - r)
                lineTo(w, h - len)
            },
            color = NeonViolet,
            style = stroke
        )
    }
}

@Composable
private fun UpiWordmarkBadge() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "UPI",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                fontSize = 18.sp,
                letterSpacing = (-0.5).sp
            ),
            color = Color.White
        )
        Canvas(modifier = Modifier.size(width = 10.dp, height = 16.dp)) {
            drawRoundRect(
                color = Color(0xFFF97316),
                topLeft = Offset(0f, size.height * 0.12f),
                size = Size(size.width * 0.45f, size.height * 0.76f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            val tri = Path().apply {
                moveTo(size.width * 0.45f, size.height * 0.12f)
                lineTo(size.width, size.height * 0.5f)
                lineTo(size.width * 0.45f, size.height * 0.88f)
                close()
            }
            drawPath(tri, color = Color(0xFF22C55E))
        }
    }
}

@Composable
private fun UpiQuickChip(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = Color(0xB80D1538),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrustMiniItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MutedIce.copy(alpha = 0.85f),
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = Color.White.copy(alpha = 0.78f),
            maxLines = 1
        )
    }
}
