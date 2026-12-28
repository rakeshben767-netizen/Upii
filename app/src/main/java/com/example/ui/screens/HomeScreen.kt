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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnGoldSoft
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

private enum class HomeMode(val label: String, val icon: ImageVector) {
    STORE("Store", Icons.Outlined.Storefront),
    APP("App", Icons.Outlined.Android),
    WEBSITE("Website", Icons.Outlined.Language),
}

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
    onOpenSubscriptionPopup: () -> Unit,
    onGoToLinks: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var homeMode by remember { mutableStateOf(HomeMode.STORE) }
    var storeOpenRandomQr by remember { mutableStateOf(true) }
    var onlineMultiPrice by remember { mutableStateOf(true) }

    var amountInput by remember { mutableStateOf("200") }
    var noteInput by remember { mutableStateOf("") }
    var selectedExpiryDays by remember { mutableStateOf(1) }
    var newPriceInput by remember { mutableStateOf("") }
    var showCodePreview by remember { mutableStateOf(false) }

    val multiPrices = remember { mutableStateListOf(250L, 473L, 600L, 449L, 299L) }

    val effectiveUpi = profile?.upiId.orEmpty().ifBlank { settings.upiId }
    val effectiveBusiness = profile?.effectiveBusinessName.orEmpty().ifBlank { settings.payeeName.ifBlank { "PayLite" } }
    val hasValidUpi = PayLiteEngine.isValidUpiId(profile?.upiId.orEmpty())
    val hasBusiness = profile?.hasBusinessName == true
    val hasGmail = profile?.isGmailConnected == true
    val setupComplete = hasValidUpi && hasBusiness && hasGmail

    val isProActive = profile?.parsedPlanStatus == PlanStatus.ACTIVE || profile?.isOwner == true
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
            isProActive -> "∞"
            else -> ((TRIAL_MAX_LINKS - (profile?.trialLinksUsed ?: 0L)).coerceAtLeast(0L)).toString()
        }
    }

    val isOpenAmountActive = homeMode == HomeMode.STORE && storeOpenRandomQr
    val liveUpiUri = remember(effectiveUpi, effectiveBusiness, parsedPaise, noteInput, isOpenAmountActive) {
        if (!PayLiteEngine.isValidUpiId(effectiveUpi)) return@remember null
        if (isOpenAmountActive) {
            PayLiteEngine.buildOpenUpiQrLink(effectiveUpi, effectiveBusiness, noteInput.trim())
        } else if (parsedPaise != null) {
            PayLiteEngine.buildUpiDeepLink(
                upiId = effectiveUpi,
                payeeName = effectiveBusiness,
                amountPaise = parsedPaise,
                note = noteInput.trim().ifBlank { "Bill" }
            )
        } else null
    }

    val apiHint = profile?.apiKeyPreview.orEmpty().ifBlank { settings.apiKeyHint }
    val activeOnlineSnippet = remember(homeMode, onlineMultiPrice, effectiveUpi, effectiveBusiness, apiHint, multiPrices.toList(), parsedPaise, profile?.brandColorHex) {
        when (homeMode) {
            HomeMode.STORE -> "" // Strictly NO website/code snippets for Store mode!
            HomeMode.APP -> {
                if (onlineMultiPrice) {
                    PayLiteEngine.buildDynamicAndroidAppSnippet(effectiveUpi, effectiveBusiness, apiHint, multiPrices.toList())
                } else {
                    val uri = PayLiteEngine.buildUpiDeepLink(effectiveUpi, effectiveBusiness, parsedPaise ?: 20000L, noteInput.ifBlank { "Order" })
                    PayLiteEngine.buildAndroidAppSnippet(uri, effectiveBusiness, apiHint)
                }
            }
            HomeMode.WEBSITE -> {
                // Zero-API Razorpay-style popup works on Netlify/HTML/WordPress with NO server required!
                PayLiteEngine.buildZeroApiRazorpayWebsiteSnippet(
                    upiId = effectiveUpi,
                    businessName = effectiveBusiness,
                    brandColorHex = profile?.brandColorHex ?: "#009B5A",
                    samplePricesRupees = if (onlineMultiPrice) multiPrices.toList() else listOf((parsedPaise ?: 20000L) / 100L)
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Radiant Chamakta-Dhamakta Emerald + Gold Hero Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(DeepEmerald, EmeraldPrimary, Color(0xFF00B86B))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Brush.linearGradient(listOf(EmeraldGlow, EmeraldBright)))
                                ) {
                                    Icon(
                                        Icons.Rounded.Bolt,
                                        contentDescription = "PayLite",
                                        tint = DeepEmerald,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = effectiveBusiness,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (hasValidUpi) effectiveUpi else "Complete UPI setup",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                color = if (isProActive) GoldSoft else GoldBright,
                                shape = RoundedCornerShape(999.dp),
                                onClick = onOpenSubscriptionPopup,
                                modifier = Modifier.testTag("home_pro_badge_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        if (isProActive) Icons.Rounded.AutoAwesome else Icons.Rounded.WorkspacePremium,
                                        contentDescription = "PayLite Pro",
                                        tint = DeepEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isProActive) "PRO 0%" else "₹499 PRO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                        color = DeepEmerald
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HeroStatTile("Paid", PayLiteEngine.formatInr(paidTotalPaise), Modifier.weight(1f))
                            HeroStatTile("Pending", pendingCount.toString(), Modifier.weight(0.68f))
                            HeroStatTile("Left", linksLeftText, Modifier.weight(0.62f))
                        }
                    }
                }
            }

            // 3-Way Glossy Mode Selector: Store (QR only) | App | Website
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HomeMode.entries.forEach { mode ->
                            val selected = homeMode == mode
                            Surface(
                                onClick = {
                                    homeMode = mode
                                    showCodePreview = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) EmeraldPrimary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_mode_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        mode.icon,
                                        contentDescription = mode.label,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        mode.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Required Setup Gate Card (shown until Business, UPI & Gmail read-only are configured)
            item {
                AnimatedVisibility(visible = !setupComplete) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = GoldSoft),
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.3f)),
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
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = OnGoldSoft, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Complete setup before live payments",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OnGoldSoft
                                )
                            }
                            SetupCheckItem("Business name", hasBusiness)
                            SetupCheckItem("Direct UPI ID (e.g. name@okaxis)", hasValidUpi)
                            SetupCheckItem("Read-only Gmail & bank sender (${profile?.parsedBank?.displayName ?: "HDFC"})", hasGmail)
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

            // MODE CONTENT: Store (PURE QR ONLY — NO Website Options!) vs App / Website (Single or Multi-Price)
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (homeMode == HomeMode.STORE) {
                            // STORE MODE: STRICTLY QR ONLY (Random/Open ₹ OR Fixed Individual ₹)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Store Counter QR",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                                )
                                Surface(color = MintContainer, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        "QR Only",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = OnMintContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = storeOpenRandomQr,
                                    onClick = { storeOpenRandomQr = true },
                                    label = { Text("Random / Any ₹ QR") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MintContainer,
                                        selectedLabelColor = OnMintContainer
                                    ),
                                    modifier = Modifier.testTag("home_store_open_qr")
                                )
                                FilterChip(
                                    selected = !storeOpenRandomQr,
                                    onClick = { storeOpenRandomQr = false },
                                    label = { Text("Fixed Amount ₹ QR") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MintContainer,
                                        selectedLabelColor = OnMintContainer
                                    ),
                                    modifier = Modifier.testTag("home_store_fixed_qr")
                                )
                            }

                            if (!storeOpenRandomQr) {
                                AmountInputAndPresets(
                                    amountInput = amountInput,
                                    onAmountChange = { amountInput = it },
                                    isError = amountInput.isNotBlank() && parsedPaise == null,
                                    presets = listOf("200", "299", "399", "500")
                                )
                            } else {
                                Surface(
                                    color = MintContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Customer scans this QR in GPay, PhonePe, or Paytm and enters ANY amount they want (e.g. ₹50, ₹267, ₹1,450).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnMintContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it.take(80) },
                                label = { Text("Shop / Counter Note (optional)") },
                                placeholder = { Text("e.g. Counter 1 or Bill #42") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (!storeOpenRandomQr) {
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
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("home_pay_checkout_btn")
                                ) {
                                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (parsedPaise != null) "Open Checkout • ${PayLiteEngine.formatInr(parsedPaise)}" else "Open Checkout",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            // APP OR WEBSITE MODE: Single Fixed Price OR Dynamic Multi-Price (250, 376, 600, 449, 299...)
                            val modeLabel = if (homeMode == HomeMode.APP) "App Integration" else "Website Integration"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    modeLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                                )
                                Surface(color = GoldSoft, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        if (onlineMultiPrice) "Multi-Price" else "Single Price",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = OnGoldSoft,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !onlineMultiPrice,
                                    onClick = { onlineMultiPrice = false },
                                    label = { Text("Single Price (e.g. ₹200)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MintContainer,
                                        selectedLabelColor = OnMintContainer
                                    ),
                                    modifier = Modifier.testTag("home_single_price_chip")
                                )
                                FilterChip(
                                    selected = onlineMultiPrice,
                                    onClick = { onlineMultiPrice = true },
                                    label = { Text("Multi-Price (Any ₹)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MintContainer,
                                        selectedLabelColor = OnMintContainer
                                    ),
                                    modifier = Modifier.testTag("home_multi_price_chip")
                                )
                            }

                            if (onlineMultiPrice) {
                                Text(
                                    "Tap any product price to preview checkout & QR, or add your own:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    multiPrices.forEach { price ->
                                        FilterChip(
                                            selected = amountInput == price.toString(),
                                            onClick = {
                                                amountInput = price.toString()
                                                noteInput = "Product ₹$price"
                                            },
                                            label = {
                                                Text(
                                                    "₹$price",
                                                    fontFamily = JetBrainsMono,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = EmeraldPrimary,
                                                selectedLabelColor = Color.White
                                            ),
                                            modifier = Modifier.testTag("multi_price_$price")
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newPriceInput,
                                        onValueChange = { newPriceInput = it.filter(Char::isDigit).take(10) },
                                        label = { Text("Add price (₹1 – ₹100Cr)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).testTag("add_custom_price_input")
                                    )
                                    Button(
                                        onClick = {
                                            val v = newPriceInput.toLongOrNull()
                                            if (v != null && v in 1L..PayLiteEngine.MAX_AMOUNT_RUPEES && !multiPrices.contains(v)) {
                                                multiPrices.add(v)
                                                amountInput = v.toString()
                                                newPriceInput = ""
                                                onToast("Added ₹$v to ${homeMode.label} price list")
                                            }
                                        },
                                        enabled = (newPriceInput.toLongOrNull() ?: 0L) in 1L..PayLiteEngine.MAX_AMOUNT_RUPEES,
                                        colors = ButtonDefaults.buttonColors(containerColor = DeepEmerald),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(52.dp).testTag("add_custom_price_btn")
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = "Add price", modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Add")
                                    }
                                }
                            } else {
                                AmountInputAndPresets(
                                    amountInput = amountInput,
                                    onAmountChange = { amountInput = it },
                                    isError = amountInput.isNotBlank() && parsedPaise == null,
                                    presets = listOf("200", "299", "449", "600")
                                )
                            }

                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it.take(100) },
                                label = { Text("Product / Order Note (optional)") },
                                placeholder = { Text("e.g. Order #108") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (!hasValidUpi || !hasBusiness) {
                                            onOpenSetupWizard()
                                            return@Button
                                        }
                                        onCreateExactCheckout(amountInput, noteInput)
                                    },
                                    enabled = !isBusy && parsedPaise != null,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                    modifier = Modifier.weight(1f).height(52.dp).testTag("home_pay_checkout_btn")
                                ) {
                                    Text(
                                        if (parsedPaise != null) "Test ${PayLiteEngine.formatInr(parsedPaise)}" else "Test Pay",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showCodePreview = !showCodePreview },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, EmeraldPrimary),
                                    modifier = Modifier.weight(1f).height(52.dp).testTag("home_toggle_code_btn")
                                ) {
                                    Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (showCodePreview) "Hide Code" else "Get Code", maxLines = 1, fontWeight = FontWeight.Bold)
                                }
                            }

                            AnimatedVisibility(visible = showCodePreview) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (homeMode == HomeMode.WEBSITE) {
                                                    "PayLite Cosmic Popup (Paste before </body>)"
                                                } else {
                                                    "${homeMode.label} ${if (onlineMultiPrice) "Multi-Price" else "Single-Price"} Code"
                                                },
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                            )
                                            TextButton(
                                                onClick = {
                                                    ShareHelper.copyText(context, "${homeMode.label} Code", activeOnlineSnippet)
                                                    onToast("${homeMode.label} code copied!")
                                                }
                                            ) {
                                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy code", modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Copy")
                                            }
                                        }
                                        if (homeMode == HomeMode.WEBSITE) {
                                            Text(
                                                "Same cosmic payment screen as this app! Remove any old custom popup script in index.html, then paste ONCE before </body>. Works for ₹1–₹1,00,00,00,000.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OnMintContainer
                                            )
                                        }
                                        Text(
                                            text = activeOnlineSnippet,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 18,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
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
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("home_create_link_btn")
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (canCreateLink) "Save Link to History (${PayLiteEngine.formatInr(parsedPaise ?: 0L)})" else "Free Limit Reached (₹499 PRO)",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Live QR Card (Open/Random ₹ in Store mode OR Fixed exact ₹ in any mode)
            if (liveUpiUri != null) {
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
                                    Text(
                                        if (isOpenAmountActive) "Open / Random ₹ QR" else "Instant Exact QR",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    if (isOpenAmountActive) "Any ₹" else PayLiteEngine.formatInr(parsedPaise ?: 0L),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.ExtraBold),
                                    color = EmeraldPrimary
                                )
                            }

                            QrCodeCard(
                                upiUri = liveUpiUri,
                                payeeName = effectiveBusiness,
                                amountPaise = if (isOpenAmountActive) 0L else (parsedPaise ?: 0L),
                                sizeDp = 188,
                                onShareQr = { bmp ->
                                    val desc = if (isOpenAmountActive) {
                                        "Scan & pay any amount to $effectiveBusiness ($effectiveUpi)"
                                    } else {
                                        "Pay exact ${PayLiteEngine.formatInr(parsedPaise ?: 0L)} to $effectiveBusiness ($effectiveUpi)"
                                    }
                                    ShareHelper.shareBitmapPng(context, bmp, "paylite_qr.png", desc)
                                }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        ShareHelper.copyText(context, "UPI Payment Link", liveUpiUri)
                                        onToast("UPI QR link copied")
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
                                        val amtText = if (isOpenAmountActive) "any amount" else "exact ${PayLiteEngine.formatInr(parsedPaise ?: 0L)}"
                                        val msg = "Pay $amtText to $effectiveBusiness\nUPI ID: $effectiveUpi${if (noteInput.isNotBlank()) "\nNote: $noteInput" else ""}\n$liveUpiUri"
                                        ShareHelper.openWhatsAppShare(context, msg)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00B86B)),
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

            // Pending Alerts needing review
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

            // Security Disclaimer
            item {
                Surface(
                    color = MintContainer.copy(alpha = 0.4f),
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
                            color = OnMintContainer
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountInputAndPresets(
    amountInput: String,
    onAmountChange: (String) -> Unit,
    isError: Boolean,
    presets: List<String>,
) {
    val parsedPaise = PayLiteEngine.parseRupeesToPaise(amountInput)
    OutlinedTextField(
        value = amountInput,
        onValueChange = { raw -> onAmountChange(raw.filter { it.isDigit() || it == '.' }.take(13)) },
        label = { Text("Exact Amount (₹1 – ₹1,00,00,00,000)") },
        supportingText = {
            if (isError) {
                Text("Enter ₹1 to ₹1,00,00,00,000 (1 Billion)")
            } else if (parsedPaise != null && parsedPaise > PayLiteEngine.UPI_BANK_LIMIT_PAISE) {
                Text(
                    "Bank/NPCI UPI apps usually limit a single transfer to ₹1,00,000.",
                    color = OnAmberContainer
                )
            }
        },
        prefix = {
            Text(
                "₹ ",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = EmeraldPrimary
                )
            )
        },
        textStyle = MaterialTheme.typography.headlineSmall.copy(
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 26.sp
        ),
        singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = EmeraldPrimary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth().testTag("home_amount_input")
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        presets.forEach { preset ->
            FilterChip(
                selected = amountInput == preset,
                onClick = { onAmountChange(preset) },
                label = {
                    Text(
                        "₹$preset",
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldPrimary,
                    selectedLabelColor = Color.White
                ),
                modifier = Modifier.testTag("preset_$preset")
            )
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
        color = Color.White.copy(alpha = 0.16f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.ExtraBold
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
            tint = if (done) EmeraldPrimary else OnGoldSoft,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (done) FontWeight.Normal else FontWeight.SemiBold
            ),
            color = OnGoldSoft
        )
    }
}
