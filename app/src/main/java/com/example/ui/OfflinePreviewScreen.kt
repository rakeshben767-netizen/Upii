package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.ACTIVE_SLOT_DURATION_MS
import com.example.data.AuditLogEntry
import com.example.data.BankConfig
import com.example.data.BuyerClaimState
import com.example.data.DEMO_PRODUCTS
import com.example.data.DemoProduct
import com.example.data.FunnelEvent
import com.example.data.FunnelEventType
import com.example.data.LinkCreatorStatus
import com.example.data.MerchantSettings
import com.example.data.PaymentLink
import com.example.data.PaymentMode
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.data.SubscriptionOrder
import com.example.data.SupportTicket
import com.example.data.UserProfile
import com.example.domain.AlertMatchResult
import com.example.domain.AppStrings
import com.example.domain.AutoPayOutcome
import com.example.domain.FunnelSummary
import com.example.domain.PayLiteEngine
import com.example.domain.ReconciliationItem
import com.example.domain.ReconciliationStatus
import com.example.ui.components.BrandedCheckoutSheet
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.CheckoutScreen
import com.example.ui.screens.LinksScreen
import com.example.ui.screens.PrivacyDisclosureSheet
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.screens.StoreScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Local in-memory PayLite shell used ONLY in standalone APK builds that lack
 * Firebase configuration (`google-services.json`). Never persists to cloud or
 * bypasses Google Sign-In when Firebase is configured.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflinePreviewAppShell(
    onExitPreview: () -> Unit,
) {
    BackHandler { onExitPreview() }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val showToast: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    var selectedTab by remember { mutableStateOf(AppTab.STORE) }
    var languageCode by remember { mutableStateOf("en") }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var activeSessionId by remember { mutableStateOf<String?>(null) }
    var checkoutSheetSessionId by remember { mutableStateOf<String?>(null) }
    var showSetupWizard by remember { mutableStateOf(false) }
    var showPrivacyPage by remember { mutableStateOf(false) }
    var lastAutoPayOutcome by remember { mutableStateOf<AutoPayOutcome?>(null) }

    var settings by remember {
        mutableStateOf(
            MerchantSettings(
                id = "offline",
                ownerUid = "offline-user",
                upiId = "paylite.demo@okaxis",
                payeeName = "PayLite Local Store",
                appName = "PayLite",
                brandColorHex = "#047857",
                supportEmail = "support@paylite.local"
            )
        )
    }

    var profile by remember {
        mutableStateOf(
            UserProfile(
                id = "offline-user",
                userId = "offline-user",
                email = "preview@local.device",
                displayName = "Local Preview",
                role = "owner",
                planStatus = "TRIAL",
                trialStartedAtEpochMs = System.currentTimeMillis(),
                upiId = "paylite.demo@okaxis",
                payeeName = "PayLite Local Store",
                businessName = "PayLite Local Store",
                brandColorHex = "#047857",
                selectedBankCode = BankConfig.HDFC.code,
                gmailConnectionState = "DISCONNECTED",
                setupStep = 1L,
                apiKeyPreview = "pl_demo_••••7c2b",
                webhookSecretPreview = "whsec_••••9a4f",
                languageCode = "en"
            )
        )
    }

    var sessions by remember { mutableStateOf<List<PaymentSession>>(emptyList()) }
    var paymentLinks by remember { mutableStateOf<List<PaymentLink>>(emptyList()) }
    var subscriptions by remember { mutableStateOf<List<SubscriptionOrder>>(emptyList()) }
    var tickets by remember { mutableStateOf<List<SupportTicket>>(emptyList()) }
    var auditLogs by remember {
        mutableStateOf(
            listOf(
                AuditLogEntry(
                    id = "log-init",
                    actorUid = "offline-user",
                    actorEmail = "preview@local.device",
                    action = "OFFLINE_PREVIEW_STARTED",
                    targetId = "local",
                    details = "Running locally without cloud sync"
                )
            )
        )
    }
    var funnelEvents by remember { mutableStateOf<List<FunnelEvent>>(emptyList()) }
    var alertResults by remember { mutableStateOf<List<AlertMatchResult>>(emptyList()) }
    var reconResults by remember { mutableStateOf<List<ReconciliationItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowEpochMs = System.currentTimeMillis()
        }
    }

    fun appendAudit(action: String, targetId: String, details: String) {
        auditLogs = listOf(
            AuditLogEntry(
                id = PayLiteEngine.generateSecureId("LOG", 4),
                actorUid = "offline-user",
                actorEmail = profile.email,
                action = action,
                targetId = targetId,
                details = details
            )
        ) + auditLogs
    }

    fun startLocalCheckout(product: DemoProduct, forceQueue: Boolean, openAsSheet: Boolean) {
        val now = System.currentTimeMillis()
        val hasActive = sessions.any { it.parsedState == SessionState.ACTIVE && it.expiresAtEpochMs > now }
        val shouldQueue = forceQueue || hasActive
        val usedPending = sessions
            .filter { !it.parsedState.isTerminal && it.amountPaise > 0L }
            .map { it.amountPaise }
            .toSet()
        val (uniqueTotal, offset) = PayLiteEngine.allocateUniqueAmountPaise(product.amountPaise, usedPending)
        val id = PayLiteEngine.generateSecureId("SES", 6)
        val orderId = PayLiteEngine.generateSecureId("ORD", 4)
        val queuePos = if (shouldQueue) sessions.count { it.parsedState == SessionState.QUEUED } + 1L else 0L

        val session = PaymentSession(
            id = id,
            userId = "offline-user",
            orderId = orderId,
            productTitle = product.title,
            baseAmountPaise = product.amountPaise,
            uniquePaiseOffset = offset,
            amountPaise = uniqueTotal,
            merchantUpiId = profile.upiId.ifBlank { settings.upiId },
            payeeName = profile.effectiveBusinessName.ifBlank { settings.payeeName },
            mode = PaymentMode.UPI.name,
            state = if (shouldQueue) SessionState.QUEUED.name else SessionState.ACTIVE.name,
            queuePosition = queuePos,
            expiresAtEpochMs = now + ACTIVE_SLOT_DURATION_MS
        )
        sessions = listOf(session) + sessions
        activeSessionId = id
        lastAutoPayOutcome = null
        funnelEvents = listOf(
            FunnelEvent(
                id = PayLiteEngine.generateSecureId("EV", 4),
                userId = "offline-user",
                eventType = FunnelEventType.PAGE_OPENED.name,
                mode = PaymentMode.UPI.name
            )
        ) + funnelEvents
        if (openAsSheet) {
            checkoutSheetSessionId = id
        } else {
            selectedTab = AppTab.CHECKOUT
        }
        showToast(if (shouldQueue) "Added to FIFO queue (#$queuePos)" else "Checkout started • ${PayLiteEngine.formatInr(uniqueTotal, true)}")
    }

    val copy = remember(languageCode) { AppStrings.forCode(languageCode) }
    val direction = if (AppStrings.isRtl(languageCode)) LayoutDirection.Rtl else LayoutDirection.Ltr
    val funnelSummary = remember(funnelEvents) {
        FunnelSummary(
            pageOpened = funnelEvents.count { it.parsedType == FunnelEventType.PAGE_OPENED },
            upiTapped = funnelEvents.count { it.parsedType == FunnelEventType.UPI_TAPPED },
            qrDownloaded = funnelEvents.count { it.parsedType == FunnelEventType.QR_DOWNLOADED },
            markedPaid = funnelEvents.count { it.parsedType == FunnelEventType.MARKED_PAID },
            approved = funnelEvents.count { it.parsedType == FunnelEventType.APPROVED },
            failed = funnelEvents.count { it.parsedType == FunnelEventType.FAILED },
            expired = funnelEvents.count { it.parsedType == FunnelEventType.EXPIRED }
        )
    }

    val navItems = listOf(
        Triple(AppTab.STORE, copy.navStore, Pair(Icons.Rounded.Storefront, Icons.Outlined.Storefront)),
        Triple(AppTab.CHECKOUT, copy.navCheckout, Pair(Icons.Rounded.QrCode2, Icons.Outlined.QrCode2)),
        Triple(AppTab.LINKS, copy.navLinks, Pair(Icons.Rounded.Link, Icons.Outlined.Link)),
        Triple(AppTab.ADMIN, copy.navAdmin, Pair(Icons.Rounded.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)),
        Triple(AppTab.ACCOUNT, copy.navAccount, Pair(Icons.Rounded.AccountCircle, Icons.Outlined.AccountCircle)),
    )

    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 720.dp

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = settings.appName.ifBlank { "PayLite" },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.CloudOff,
                                    contentDescription = "Offline preview mode",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Offline Preview • Data stays on this device (no cloud sync)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            navItems.forEach { (tab, label, icons) ->
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            if (selectedTab == tab) icons.first else icons.second,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(modifier = Modifier.safeDrawingPadding()) {
                            navItems.forEach { (tab, label, icons) ->
                                NavigationRailItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            if (selectedTab == tab) icons.first else icons.second,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (selectedTab) {
                            AppTab.STORE -> StoreScreen(
                                settings = settings,
                                sessions = sessions,
                                nowEpochMs = nowEpochMs,
                                isBusy = false,
                                copy = copy,
                                onBuyProduct = { prod, testQueue -> startLocalCheckout(prod, testQueue, openAsSheet = true) },
                                onOpenSession = {
                                    activeSessionId = it
                                    checkoutSheetSessionId = it
                                    lastAutoPayOutcome = null
                                },
                                onOpenSetupWizard = { showSetupWizard = true },
                                sellerDisplayName = profile.effectiveBusinessName.ifBlank { settings.payeeName },
                                sellerUpiId = profile.upiId.ifBlank { settings.upiId }
                            )

                            AppTab.CHECKOUT -> CheckoutScreen(
                                sessions = sessions,
                                selectedSessionId = activeSessionId,
                                settings = settings,
                                nowEpochMs = nowEpochMs,
                                isBusy = false,
                                copy = copy,
                                onSelectSession = {
                                    activeSessionId = it
                                    selectedTab = AppTab.CHECKOUT
                                },
                                onGoToStore = { selectedTab = AppTab.STORE },
                                onPromoteQueued = { s ->
                                    sessions = sessions.map {
                                        if (it.id == s.id) it.copy(
                                            state = SessionState.ACTIVE.name,
                                            queuePosition = 0L,
                                            expiresAtEpochMs = System.currentTimeMillis() + ACTIVE_SLOT_DURATION_MS
                                        ) else it
                                    }
                                    showToast("Session promoted to Active")
                                },
                                onMarkExpired = { s ->
                                    sessions = sessions.map { if (it.id == s.id) it.copy(state = SessionState.EXPIRED.name) else it }
                                },
                                onCancelSession = { s ->
                                    sessions = sessions.map { if (it.id == s.id) it.copy(state = SessionState.CANCELLED.name) else it }
                                    showToast("Order cancelled")
                                },
                                onSubmitPaid = { s, utr, done ->
                                    if (!PayLiteEngine.isValidUtr(utr)) {
                                        showToast("Enter a valid 12-digit UTR")
                                    } else {
                                        sessions = sessions.map {
                                            if (it.id == s.id) it.copy(
                                                utr = utr.trim(),
                                                state = SessionState.UNDER_REVIEW.name
                                            ) else it
                                        }
                                        appendAudit("UTR_SUBMITTED", s.id, "UTR ${utr.trim()}")
                                        showToast("UTR saved locally • Pending review")
                                        done()
                                    }
                                },
                                onPlaceCod = { s ->
                                    sessions = sessions.map {
                                        if (it.id == s.id) it.copy(
                                            mode = PaymentMode.COD.name,
                                            state = SessionState.COD_PLACED.name,
                                            receiptNumber = PayLiteEngine.generateReceiptNumber(it.orderId)
                                        ) else it
                                    }
                                    showToast("COD order placed locally")
                                },
                                onRecordFunnel = { type, mode ->
                                    funnelEvents = listOf(
                                        FunnelEvent(
                                            id = PayLiteEngine.generateSecureId("EV", 4),
                                            userId = "offline-user",
                                            eventType = type.name,
                                            mode = mode
                                        )
                                    ) + funnelEvents
                                },
                                onCreateTicket = { sid, sub, msg, done ->
                                    tickets = listOf(
                                        SupportTicket(
                                            id = PayLiteEngine.generateSecureId("TKT", 4),
                                            userId = "offline-user",
                                            sessionId = sid,
                                            subject = sub,
                                            message = msg,
                                            status = "OPEN"
                                        )
                                    ) + tickets
                                    showToast("Support ticket saved locally")
                                    done()
                                },
                                onToast = showToast
                            )

                            AppTab.LINKS -> LinksScreen(
                                profile = profile,
                                links = paymentLinks,
                                nowEpochMs = nowEpochMs,
                                copy = copy,
                                onCreateLink = { upi, payee, amt, note, expDays, done ->
                                    val paise = PayLiteEngine.parseRupeesToPaise(amt)
                                    if (paise == null) {
                                        showToast("Enter a valid INR amount (₹1 – ₹10,00,000)")
                                    } else {
                                        val newLink = PaymentLink(
                                            id = PayLiteEngine.generateSecureId("LNK", 5),
                                            userId = "offline-user",
                                            upiId = upi.trim(),
                                            payeeName = payee.trim(),
                                            amountPaise = paise,
                                            note = note.trim(),
                                            expiryEpochMs = if (expDays > 0) System.currentTimeMillis() + expDays * 86_400_000L else 0L,
                                            creatorStatus = LinkCreatorStatus.PENDING.name
                                        )
                                        paymentLinks = listOf(newLink) + paymentLinks
                                        profile = profile.copy(trialLinksUsed = profile.trialLinksUsed + 1L)
                                        showToast("Payment link created locally")
                                        done()
                                    }
                                },
                                onUpdateStatus = { id, st ->
                                    paymentLinks = paymentLinks.map {
                                        if (it.id == id) it.copy(creatorStatus = st.name) else it
                                    }
                                    showToast("Link updated to ${st.name}")
                                },
                                onReviewBuyerClaim = { id, ok ->
                                    paymentLinks = paymentLinks.map {
                                        if (it.id == id) it.copy(
                                            buyerClaimState = if (ok) BuyerClaimState.APPROVED.name else BuyerClaimState.REJECTED.name,
                                            creatorStatus = if (ok) LinkCreatorStatus.COMPLETED.name else it.creatorStatus
                                        ) else it
                                    }
                                    showToast(if (ok) "Claim approved" else "Claim rejected")
                                },
                                onSubmitBuyerUtr = { link, utr, done ->
                                    if (!PayLiteEngine.isValidUtr(utr)) {
                                        showToast("Enter a valid 12-digit UTR")
                                    } else {
                                        paymentLinks = paymentLinks.map {
                                            if (it.id == link.id) it.copy(
                                                buyerUtr = utr.trim(),
                                                buyerClaimState = BuyerClaimState.UNDER_REVIEW.name
                                            ) else it
                                        }
                                        showToast("Buyer UTR saved locally")
                                        done()
                                    }
                                },
                                onReportLink = { id ->
                                    paymentLinks = paymentLinks.map {
                                        if (it.id == id) it.copy(reportedCount = it.reportedCount + 1L) else it
                                    }
                                    showToast("Report recorded locally")
                                },
                                onOpenPricing = { selectedTab = AppTab.ACCOUNT },
                                onToast = showToast
                            )

                            AppTab.ADMIN -> AdminScreen(
                                isAdmin = true,
                                settings = settings,
                                sessions = sessions,
                                links = paymentLinks,
                                subscriptions = subscriptions,
                                tickets = tickets,
                                auditLogs = auditLogs,
                                funnel = funnelSummary,
                                alertResults = alertResults,
                                reconResults = reconResults,
                                copy = copy,
                                onSetOrderState = { s, st ->
                                    sessions = sessions.map {
                                        if (it.id == s.id) it.copy(
                                            state = st.name,
                                            receiptNumber = if (st == SessionState.PAID && it.receiptNumber.isBlank()) {
                                                PayLiteEngine.generateReceiptNumber(it.orderId)
                                            } else it.receiptNumber
                                        ) else it
                                    }
                                    appendAudit("ORDER_STATE_CHANGED", s.id, "${s.state} -> ${st.name}")
                                    showToast("Order marked ${st.label}")
                                },
                                onOpenSession = {
                                    activeSessionId = it
                                    selectedTab = AppTab.CHECKOUT
                                },
                                onParseAlert = { sender, hdr, body ->
                                    val alert = PayLiteEngine.parseBankCreditAlert(
                                        sender = sender,
                                        body = body,
                                        authHeader = hdr,
                                        allowedSendersCsv = settings.bankAlertSenders
                                    )
                                    val usedUtrs = sessions.filter { it.parsedState == SessionState.PAID }.map { it.utr }.filter { it.isNotBlank() }.toSet()
                                    val match = PayLiteEngine.matchBankAlertToSessions(alert, sessions, usedUtrs)
                                    alertResults = listOf(match) + alertResults
                                    showToast("Alert parsed locally")
                                },
                                onRunCsvReconcile = { csv ->
                                    val rows = PayLiteEngine.parseBankStatementCsv(csv)
                                    reconResults = PayLiteEngine.reconcileStatement(rows, sessions)
                                    showToast("Reconciled ${rows.size} row(s)")
                                },
                                onMarkReconciled = {
                                    val matchedIds = reconResults
                                        .filter { it.status == ReconciliationStatus.MATCHED }
                                        .map { it.orderId }
                                        .toSet()
                                    sessions = sessions.map {
                                        if (it.orderId in matchedIds) it.copy(state = SessionState.RECONCILED.name) else it
                                    }
                                    showToast("Matched orders marked reconciled")
                                },
                                onReviewSubscription = { order, approve ->
                                    subscriptions = subscriptions.map {
                                        if (it.id == order.id) it.copy(status = if (approve) "APPROVED" else "REJECTED") else it
                                    }
                                    showToast(if (approve) "Subscription approved" else "Subscription rejected")
                                },
                                onToggleLinkDisabled = { id, dis ->
                                    paymentLinks = paymentLinks.map {
                                        if (it.id == id) it.copy(disabled = dis) else it
                                    }
                                },
                                onResolveTicket = { id ->
                                    tickets = tickets.map { if (it.id == id) it.copy(status = "RESOLVED") else it }
                                    showToast("Ticket resolved")
                                },
                                onToast = showToast
                            )

                            AppTab.ACCOUNT -> AccountScreen(
                                isAdmin = true,
                                profile = profile,
                                settings = settings,
                                links = paymentLinks,
                                languageCode = languageCode,
                                nowEpochMs = nowEpochMs,
                                copy = copy,
                                onSelectLanguage = {
                                    languageCode = it
                                    profile = profile.copy(languageCode = it)
                                },
                                onSaveMyUpi = { u, p ->
                                    profile = profile.copy(upiId = u.trim(), payeeName = p.trim())
                                    settings = settings.copy(upiId = u.trim(), payeeName = p.trim())
                                    showToast("UPI profile saved locally")
                                },
                                onSaveMerchantSettings = { newSettings ->
                                    settings = newSettings
                                    showToast("Store settings saved locally")
                                },
                                onSubmitSubscriptionUtr = { utr ->
                                    subscriptions = listOf(
                                        SubscriptionOrder(
                                            id = PayLiteEngine.generateSecureId("SUB", 4),
                                            userId = "offline-user",
                                            userEmail = profile.email,
                                            utr = utr.trim(),
                                            status = "UNDER_REVIEW"
                                        )
                                    ) + subscriptions
                                    showToast("Subscription UTR submitted locally")
                                },
                                onSignOut = onExitPreview,
                                onToast = showToast,
                                onOpenSetupWizard = { showSetupWizard = true },
                                onOpenPrivacyPage = { showPrivacyPage = true },
                                onDisconnectGmail = {
                                    profile = profile.copy(gmailConnectedEmail = "", gmailConnectionState = "DISCONNECTED")
                                    showToast("Gmail disconnected")
                                }
                            )
                        }
                    }
                }
            }

            if (showSetupWizard) {
                SetupWizardScreen(
                    profile = profile,
                    isBusy = false,
                    onClose = { showSetupWizard = false },
                    onSaveStep1 = { name, upi, color, done ->
                        profile = profile.copy(
                            businessName = name.trim(),
                            payeeName = name.trim(),
                            upiId = upi.trim(),
                            brandColorHex = color,
                            setupStep = 2L
                        )
                        settings = settings.copy(
                            payeeName = name.trim(),
                            upiId = upi.trim(),
                            brandColorHex = color
                        )
                        showToast("Step 1 saved locally")
                        done()
                    },
                    onSaveStep2BankAndGmail = { bank, email, done ->
                        profile = profile.copy(
                            selectedBankCode = bank.code,
                            gmailConnectedEmail = email.trim(),
                            gmailConnectionState = if (email.contains("@")) "LOCAL_SIMULATED" else "DISCONNECTED",
                            setupStep = 3L
                        )
                        showToast("Bank configured locally")
                        done()
                    },
                    onDisconnectGmail = {
                        profile = profile.copy(gmailConnectedEmail = "", gmailConnectionState = "DISCONNECTED")
                        showToast("Gmail disconnected")
                    },
                    onSaveStep3Developer = { url, rotate, done ->
                        profile = profile.copy(
                            webhookUrl = url.trim(),
                            apiKeyPreview = if (rotate) "pl_demo_••••" + PayLiteEngine.generateSecureId("", 2) else profile.apiKeyPreview,
                            setupStep = 4L
                        )
                        showToast("Developer config saved locally")
                        done()
                    },
                    onStartTestPayment = {
                        showSetupWizard = false
                        startLocalCheckout(DEMO_PRODUCTS.first(), forceQueue = false, openAsSheet = true)
                    },
                    onOpenPrivacyPage = { showPrivacyPage = true },
                    onToast = showToast
                )
            }

            if (showPrivacyPage) {
                PrivacyDisclosureSheet(
                    profile = profile,
                    onDisconnectGmail = {
                        profile = profile.copy(gmailConnectedEmail = "", gmailConnectionState = "DISCONNECTED")
                    },
                    onClose = { showPrivacyPage = false }
                )
            }

            val sheetSession = checkoutSheetSessionId?.let { id -> sessions.firstOrNull { it.id == id } }
            if (sheetSession != null) {
                BrandedCheckoutSheet(
                    session = sheetSession,
                    profile = profile,
                    isAdmin = true,
                    nowEpochMs = nowEpochMs,
                    autoPayOutcome = lastAutoPayOutcome,
                    onDismiss = {
                        checkoutSheetSessionId = null
                        lastAutoPayOutcome = null
                    },
                    onSubmitUtr = { utr ->
                        if (!PayLiteEngine.isValidUtr(utr)) {
                            showToast("Enter a valid 12-digit UTR")
                        } else {
                            sessions = sessions.map {
                                if (it.id == sheetSession.id) it.copy(utr = utr.trim(), state = SessionState.UNDER_REVIEW.name) else it
                            }
                            showToast("UTR saved locally")
                        }
                    },
                    onSimulateEmail = { sender, hdr, body, ts ->
                        val bank = profile.parsedBank
                        val alert = PayLiteEngine.parseBankCreditAlert(
                            sender = sender,
                            body = body,
                            authHeader = hdr,
                            allowedSendersCsv = bank.senderAddresses.joinToString(","),
                            alertTimestampMs = ts,
                            expectedBank = bank
                        )
                        val usedUtrs = sessions.filter { it.parsedState == SessionState.PAID }.map { it.utr }.filter { it.isNotBlank() }.toSet()
                        val pending = sessions.filter { !it.parsedState.isTerminal }
                        val outcome = PayLiteEngine.evaluateAutoPayment(
                            alert = alert,
                            bank = bank,
                            pendingSessions = pending,
                            usedUtrs = usedUtrs,
                            webhookSecret = "offline-demo-secret"
                        )
                        lastAutoPayOutcome = outcome
                        when (outcome) {
                            is AutoPayOutcome.AutoPaid -> {
                                sessions = sessions.map {
                                    if (it.id == outcome.session.id) it.copy(
                                        state = SessionState.PAID.name,
                                        utr = outcome.utr,
                                        bankAlertMatched = true,
                                        autoDetected = true,
                                        dkimVerifiedDomain = outcome.dkimDomain,
                                        webhookSignaturePreview = outcome.webhookSignature,
                                        webhookPayloadPreview = outcome.webhookPayload,
                                        receiptNumber = PayLiteEngine.generateReceiptNumber(it.orderId)
                                    ) else it
                                }
                                appendAudit("AUTO_PAID_LOCAL", outcome.session.id, "UTR ${outcome.utr}")
                                showToast("Auto-PAID verified locally!")
                            }
                            is AutoPayOutcome.UnderReview -> {
                                showToast("Routed to Under Review: ${outcome.reason}")
                            }
                        }
                    },
                    onApprove = {
                        sessions = sessions.map {
                            if (it.id == sheetSession.id) it.copy(
                                state = SessionState.PAID.name,
                                receiptNumber = PayLiteEngine.generateReceiptNumber(it.orderId)
                            ) else it
                        }
                        showToast("Order approved locally")
                    },
                    onReject = {
                        sessions = sessions.map {
                            if (it.id == sheetSession.id) it.copy(state = SessionState.FAILED.name) else it
                        }
                        showToast("Order marked failed")
                    },
                    onOpenFullCheckout = {
                        checkoutSheetSessionId = null
                        activeSessionId = sheetSession.id
                        selectedTab = AppTab.CHECKOUT
                    },
                    onToast = showToast
                )
            }
        }
    }
}
