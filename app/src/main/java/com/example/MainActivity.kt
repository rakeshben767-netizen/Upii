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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Settings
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
import com.example.data.OWNER_EMAIL
import com.example.data.PayLiteRepository
import com.example.data.PlanStatus
import com.example.data.SessionState
import com.example.data.UiState
import com.example.domain.AppStrings
import com.example.ui.AppTab
import com.example.ui.PayLiteViewModel
import com.example.ui.components.BrandedCheckoutSheet
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SubscriptionLaunchDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LinksScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PrivacyDisclosureSheet
import com.example.ui.screens.SetupWizardScreen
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
    if (user == null || firebaseAuth == null) {
        AuthScreen(onAuthSuccess = { currentUser = firebaseAuth?.currentUser })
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
                                isOwnerVerified = user.isEmailVerified && user.email.equals(OWNER_EMAIL, ignoreCase = true)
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

    val profileState by vm.userProfile.collectAsStateWithLifecycle()
    val settingsState by vm.merchantSettings.collectAsStateWithLifecycle()
    val sessionsState by vm.sessions.collectAsStateWithLifecycle()
    val linksState by vm.paymentLinks.collectAsStateWithLifecycle()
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

    // App-launch subscription popup (shown once per session for non-active/non-owner users)
    var hasShownLaunchSub by remember { mutableStateOf(false) }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    LaunchedEffect(profile?.userId, profile?.planStatus) {
        if (!hasShownLaunchSub && profile != null) {
            hasShownLaunchSub = true
            val isActive = profile.isOwner || profile.parsedPlanStatus == PlanStatus.ACTIVE
            if (!isActive) {
                showSubscriptionDialog = true
            }
        }
    }

    val navItems = listOf(
        Triple(AppTab.HOME, copy.navHome, Pair(Icons.Rounded.Home, Icons.Outlined.Home)),
        Triple(AppTab.LINKS, copy.navLinks, Pair(Icons.Rounded.Link, Icons.Outlined.Link)),
        Triple(AppTab.MORE, copy.navMore, Pair(Icons.Rounded.Settings, Icons.Outlined.Settings)),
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
                            AppTab.HOME -> HomeScreen(
                                profile = profile,
                                settings = settings,
                                sessions = sessions,
                                links = links,
                                nowEpochMs = nowEpochMs,
                                isBusy = isBusy,
                                copy = copy,
                                onCreateExactCheckout = { amt, note ->
                                    vm.createExactQuickCheckout(amt, note, openSheet = true)
                                },
                                onCreatePaymentLink = { upi, payee, amt, note, exp, done ->
                                    vm.createPaymentLink(upi, payee, amt, note, exp) { done() }
                                },
                                onOpenSession = { vm.openCheckoutSheetFor(it) },
                                onOpenSetupWizard = { vm.openSetupWizard(true) },
                                onOpenSubscriptionPopup = { showSubscriptionDialog = true },
                                onGoToLinks = { vm.selectTab(AppTab.LINKS) },
                                onToast = { vm.emitToast(it) }
                            )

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
                                    onOpenMore = { vm.selectTab(AppTab.MORE) },
                                    onToast = { vm.emitToast(it) }
                                )
                            }

                            AppTab.MORE -> MoreScreen(
                                profile = profile,
                                settings = settings,
                                links = links,
                                languageCode = languageCode,
                                nowEpochMs = nowEpochMs,
                                copy = copy,
                                onSelectLanguage = { vm.setLanguage(it) },
                                onSaveMyUpi = { u, p -> vm.updateMyUpiProfile(u, p) },
                                onSubmitSubscriptionUtr = { vm.submitSubscription(it) },
                                onOpenSetupWizard = { vm.openSetupWizard(true) },
                                onOpenPrivacyPage = { vm.openPrivacyPage(true) },
                                onDisconnectGmail = { vm.disconnectGmail() },
                                onReportLink = { vm.reportLink(it) },
                                onSignOut = onSignOut,
                                onToast = { vm.emitToast(it) }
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

            // Gateway-Style Checkout ModalBottomSheet (no login needed for payer view)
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
                    onApprove = { vm.adminSetOrderState(sheetSession, SessionState.PAID) },
                    onReject = { vm.adminSetOrderState(sheetSession, SessionState.FAILED) },
                    onToast = { vm.emitToast(it) }
                )
            }

            // App-Launch Subscription Modal (₹499/year PRO)
            if (showSubscriptionDialog) {
                SubscriptionLaunchDialog(
                    profile = profile,
                    settings = settings,
                    onDismiss = { showSubscriptionDialog = false },
                    onSubmitUtr = { utr -> vm.submitSubscription(utr) },
                    onToast = { vm.emitToast(it) }
                )
            }
        }
    }
}
