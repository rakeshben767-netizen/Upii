package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AdminPanelSettings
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.getFirebaseAuthOrNull
import com.example.auth.signOutUser
import com.example.data.MerchantSettings
import com.example.data.PayLiteRepository
import com.example.data.UiState
import com.example.domain.AppStrings
import com.example.ui.AppTab
import com.example.ui.OfflinePreviewAppShell
import com.example.ui.PayLiteViewModel
import com.example.data.SessionState
import com.example.ui.components.BrandedCheckoutSheet
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CheckoutScreen
import com.example.ui.screens.LinksScreen
import com.example.ui.screens.PrivacyDisclosureSheet
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.screens.StoreScreen
import com.example.ui.theme.PayLiteTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PayLiteTheme {
                PayLiteRoot()
            }
        }
    }
}

@Composable
private fun PayLiteRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        try {
            CredentialManager.create(context)
        } catch (_: Exception) {
            null
        }
    }
    val firebaseAuth = remember(context) { getFirebaseAuthOrNull(context) }

    var currentUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth?.currentUser) }
    var showOfflinePreview by remember { mutableStateOf(false) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    LaunchedEffect(firebaseAuth, credentialManager) {
        if (firebaseAuth != null && credentialManager != null && currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = firebaseAuth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (firebaseAuth == null && showOfflinePreview) {
        OfflinePreviewAppShell(onExitPreview = { showOfflinePreview = false })
    } else if (user == null || firebaseAuth == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = firebaseAuth?.currentUser },
            onOpenOfflinePreview = if (firebaseAuth == null) {
                { showOfflinePreview = true }
            } else {
                null
            }
        )
    } else {
        key(user.uid) {
            val dbId = remember(context) { context.getString(R.string.firestore_database_id) }
            val firestoreDb = remember(dbId) {
                try {
                    FirebaseFirestore.getInstance(dbId)
                } catch (_: Exception) {
                    null
                }
            }
            if (firestoreDb == null) {
                ErrorStateView("Firebase Firestore is not initialized in this build.")
            } else {
                val vm: PayLiteViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val appDbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(appDbId)
                            PayLiteViewModel(
                                repository = PayLiteRepository(db, firebaseAuth),
                                currentUserId = user.uid,
                                userEmail = user.email.orEmpty(),
                                displayName = user.displayName.orEmpty(),
                                isOwnerVerified = user.isEmailVerified && user.email.equals("rakeshben35@gmail.com", ignoreCase = true)
                            )
                        }
                    }
                )
                PayLiteAppShell(
                    vm = vm,
                    onSignOut = {
                        signOutUser(credentialManager, scope) {
                            currentUser = null
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayLiteAppShell(
    vm: PayLiteViewModel,
    onSignOut: () -> Unit,
) {
    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val languageCode by vm.languageCode.collectAsStateWithLifecycle()
    val nowEpochMs by vm.nowEpochMs.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val activeSessionId by vm.activeSessionId.collectAsStateWithLifecycle()

    val profileState by vm.userProfile.collectAsStateWithLifecycle()
    val settingsState by vm.merchantSettings.collectAsStateWithLifecycle()
    val sessionsState by vm.sessions.collectAsStateWithLifecycle()
    val linksState by vm.paymentLinks.collectAsStateWithLifecycle()
    val subsState by vm.subscriptions.collectAsStateWithLifecycle()
    val ticketsState by vm.supportTickets.collectAsStateWithLifecycle()
    val auditState by vm.auditLogs.collectAsStateWithLifecycle()
    val funnelState by vm.funnelEvents.collectAsStateWithLifecycle()
    val alertResults by vm.alertMatchResults.collectAsStateWithLifecycle()
    val reconResults by vm.reconciliationResults.collectAsStateWithLifecycle()
    val showSetupWizard by vm.showSetupWizard.collectAsStateWithLifecycle()
    val showPrivacyPage by vm.showPrivacyPage.collectAsStateWithLifecycle()
    val checkoutSheetSessionId by vm.checkoutSheetSessionId.collectAsStateWithLifecycle()
    val lastAutoPayOutcome by vm.lastAutoPayOutcome.collectAsStateWithLifecycle()

    val copy = remember(languageCode) { AppStrings.forCode(languageCode) }
    val direction = if (AppStrings.isRtl(languageCode)) LayoutDirection.Rtl else LayoutDirection.Ltr
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val settings = (settingsState as? UiState.Success)?.data ?: MerchantSettings()
    val profile = (profileState as? UiState.Success)?.data
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val links = (linksState as? UiState.Success)?.data.orEmpty()
    val subs = (subsState as? UiState.Success)?.data.orEmpty()
    val tickets = (ticketsState as? UiState.Success)?.data.orEmpty()
    val auditLogs = (auditState as? UiState.Success)?.data.orEmpty()
    val funnel = remember(funnelState) {
        vm.computeFunnel((funnelState as? UiState.Success)?.data.orEmpty())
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
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            navItems.forEach { (tab, label, icons) ->
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { vm.selectTab(tab) },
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
                                    onClick = { vm.selectTab(tab) },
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
                                isBusy = isBusy,
                                copy = copy,
                                onBuyProduct = { prod, testQueue -> vm.startProductCheckout(prod, testQueue, openAsSheet = true) },
                                onOpenSession = { vm.openCheckoutSheetFor(it) },
                                onOpenSetupWizard = { vm.openSetupWizard(true) },
                                sellerDisplayName = profile?.effectiveBusinessName.orEmpty().ifBlank { settings.payeeName },
                                sellerUpiId = profile?.upiId.orEmpty().ifBlank { settings.upiId }
                            )

                            AppTab.CHECKOUT -> when (sessionsState) {
                                is UiState.Loading -> LoadingStateView("Loading checkout...")
                                is UiState.Error -> ErrorStateView((sessionsState as UiState.Error).message)
                                is UiState.Success -> CheckoutScreen(
                                    sessions = sessions,
                                    selectedSessionId = activeSessionId,
                                    settings = settings,
                                    nowEpochMs = nowEpochMs,
                                    isBusy = isBusy,
                                    copy = copy,
                                    onSelectSession = { vm.openSession(it) },
                                    onGoToStore = { vm.selectTab(AppTab.STORE) },
                                    onPromoteQueued = { vm.promoteQueuedSession(it) },
                                    onMarkExpired = { vm.markSessionExpired(it) },
                                    onCancelSession = { vm.cancelSession(it) },
                                    onSubmitPaid = { s, utr, done -> vm.submitPaidClaim(s, utr, done) },
                                    onPlaceCod = { vm.placeCod(it) },
                                    onRecordFunnel = { t, m -> vm.recordFunnel(t, m) },
                                    onCreateTicket = { sid, sub, msg, done -> vm.submitSupportTicket(sid, sub, msg, done) },
                                    onToast = { vm.emitToast(it) }
                                )
                            }

                            AppTab.LINKS -> when (linksState) {
                                is UiState.Loading -> LoadingStateView("Loading payment links...")
                                is UiState.Error -> ErrorStateView((linksState as UiState.Error).message)
                                is UiState.Success -> LinksScreen(
                                    profile = profile,
                                    links = links,
                                    nowEpochMs = nowEpochMs,
                                    copy = copy,
                                    onCreateLink = { upi, payee, amt, note, exp, done ->
                                        vm.createPaymentLink(upi, payee, amt, note, exp) { done() }
                                    },
                                    onUpdateStatus = { id, st -> vm.updateLinkStatus(id, st) },
                                    onReviewBuyerClaim = { id, ok -> vm.reviewLinkBuyerClaim(id, ok) },
                                    onSubmitBuyerUtr = { link, utr, done -> vm.submitLinkUtr(link, utr, done) },
                                    onReportLink = { vm.reportLink(it) },
                                    onOpenPricing = { vm.selectTab(AppTab.ACCOUNT) },
                                    onToast = { vm.emitToast(it) }
                                )
                            }

                            AppTab.ADMIN -> AdminScreen(
                                isAdmin = vm.isAdmin,
                                settings = settings,
                                sessions = sessions,
                                links = links,
                                subscriptions = subs,
                                tickets = tickets,
                                auditLogs = auditLogs,
                                funnel = funnel,
                                alertResults = alertResults,
                                reconResults = reconResults,
                                copy = copy,
                                onSetOrderState = { s, st -> vm.adminSetOrderState(s, st) },
                                onOpenSession = { vm.openSession(it) },
                                onParseAlert = { sender, hdr, body -> vm.parseAndMatchBankAlert(sender, hdr, body) },
                                onRunCsvReconcile = { vm.runBankCsvReconciliation(it) },
                                onMarkReconciled = { vm.markMatchedOrdersReconciled() },
                                onReviewSubscription = { order, approve -> vm.reviewSubscription(order, approve) },
                                onToggleLinkDisabled = { id, dis -> vm.adminToggleLinkDisabled(id, dis) },
                                onResolveTicket = { vm.resolveTicket(it) },
                                onToast = { vm.emitToast(it) }
                            )

                            AppTab.ACCOUNT -> AccountScreen(
                                isAdmin = vm.isAdmin,
                                profile = profile,
                                settings = settings,
                                links = links,
                                languageCode = languageCode,
                                nowEpochMs = nowEpochMs,
                                copy = copy,
                                onSelectLanguage = { vm.setLanguage(it) },
                                onSaveMyUpi = { u, p -> vm.updateMyUpiProfile(u, p) },
                                onSaveMerchantSettings = { vm.saveMerchantSettings(it) },
                                onSubmitSubscriptionUtr = { vm.submitSubscription(it) },
                                onSignOut = onSignOut,
                                onToast = { vm.emitToast(it) },
                                onOpenSetupWizard = { vm.openSetupWizard(true) },
                                onOpenPrivacyPage = { vm.openPrivacyPage(true) },
                                onDisconnectGmail = { vm.disconnectGmail() }
                            )
                        }
                    }
                }
            }

            // Full-screen overlay for Setup Wizard
            if (showSetupWizard) {
                SetupWizardScreen(
                    profile = profile,
                    isBusy = isBusy,
                    onClose = { vm.openSetupWizard(false) },
                    onSaveStep1 = { name, upi, color, done -> vm.saveWizardStep1(name, upi, color, done) },
                    onSaveStep2BankAndGmail = { bank, email, done -> vm.saveWizardBankAndGmail(bank, email, done) },
                    onDisconnectGmail = { vm.disconnectGmail() },
                    onSaveStep3Developer = { url, rotate, done -> vm.saveWizardDeveloperStep(url, rotate, done) },
                    onStartTestPayment = { vm.startTestCheckoutPayment() },
                    onOpenPrivacyPage = { vm.openPrivacyPage(true) },
                    onToast = { vm.emitToast(it) }
                )
            }

            // Full-screen overlay for Privacy & Gmail Read-Only Disclosure
            if (showPrivacyPage) {
                PrivacyDisclosureSheet(
                    profile = profile,
                    onDisconnectGmail = { vm.disconnectGmail() },
                    onClose = { vm.openPrivacyPage(false) }
                )
            }

            // Branded Checkout ModalBottomSheet
            val sheetSession = checkoutSheetSessionId?.let { id -> sessions.firstOrNull { it.id == id } }
            if (sheetSession != null) {
                BrandedCheckoutSheet(
                    session = sheetSession,
                    profile = profile,
                    isAdmin = vm.isAdmin,
                    nowEpochMs = nowEpochMs,
                    autoPayOutcome = lastAutoPayOutcome,
                    onDismiss = { vm.dismissCheckoutSheet() },
                    onSubmitUtr = { utr -> vm.submitPaidClaim(sheetSession, utr) },
                    onSimulateEmail = { sender, hdr, body, ts ->
                        vm.simulateAutoPayEmail(sheetSession, sender, hdr, body, ts)
                    },
                    onApprove = { vm.adminSetOrderState(sheetSession, SessionState.PAID) },
                    onReject = { vm.adminSetOrderState(sheetSession, SessionState.FAILED) },
                    onOpenFullCheckout = {
                        vm.dismissCheckoutSheet()
                        vm.openSession(sheetSession.id)
                    },
                    onToast = { vm.emitToast(it) }
                )
            }
        }
    }
}
