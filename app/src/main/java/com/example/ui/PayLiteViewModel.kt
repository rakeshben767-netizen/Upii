package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AuditLogEntry
import com.example.data.BankConfig
import com.example.data.BuyerClaimState
import com.example.data.DemoProduct
import com.example.data.FunnelEvent
import com.example.data.FunnelEventType
import com.example.data.LinkCreatorStatus
import com.example.data.MerchantSettings
import com.example.data.OWNER_EMAIL
import com.example.data.PayLiteRepository
import com.example.data.PaymentLink
import com.example.data.PaymentMode
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.data.SubscriptionOrder
import com.example.data.SupportTicket
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.domain.AlertMatchResult
import com.example.domain.AutoPayOutcome
import com.example.domain.FunnelSummary
import com.example.domain.PayLiteEngine
import com.example.domain.ReconciliationItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val route: String) {
    HOME("home"),
    LINKS("links"),
    MORE("more"),
}

class PayLiteViewModel(
    private val repository: PayLiteRepository,
    val currentUserId: String,
    val userEmail: String,
    val displayName: String,
    val isOwnerVerified: Boolean,
) : ViewModel() {

    val isAdmin: Boolean = isOwnerVerified || userEmail.equals(OWNER_EMAIL, ignoreCase = true)

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _languageCode = MutableStateFlow("en")
    val languageCode: StateFlow<String> = _languageCode.asStateFlow()

    private val _nowEpochMs = MutableStateFlow(System.currentTimeMillis())
    val nowEpochMs: StateFlow<Long> = _nowEpochMs.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages = _toastMessages.asSharedFlow()

    private val _alertMatchResults = MutableStateFlow<List<AlertMatchResult>>(emptyList())
    val alertMatchResults: StateFlow<List<AlertMatchResult>> = _alertMatchResults.asStateFlow()

    private val _reconciliationResults = MutableStateFlow<List<ReconciliationItem>>(emptyList())
    val reconciliationResults: StateFlow<List<ReconciliationItem>> = _reconciliationResults.asStateFlow()

    private val _showSetupWizard = MutableStateFlow(false)
    val showSetupWizard: StateFlow<Boolean> = _showSetupWizard.asStateFlow()

    private val _showPrivacyPage = MutableStateFlow(false)
    val showPrivacyPage: StateFlow<Boolean> = _showPrivacyPage.asStateFlow()

    private val _checkoutSheetSessionId = MutableStateFlow<String?>(null)
    val checkoutSheetSessionId: StateFlow<String?> = _checkoutSheetSessionId.asStateFlow()

    private val _lastAutoPayOutcome = MutableStateFlow<AutoPayOutcome?>(null)
    val lastAutoPayOutcome: StateFlow<AutoPayOutcome?> = _lastAutoPayOutcome.asStateFlow()

    val userProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).asUiState()

    val merchantSettings: StateFlow<UiState<MerchantSettings>> =
        repository.observeMerchantSettings().asUiState()

    val sessions: StateFlow<UiState<List<PaymentSession>>> =
        repository.observeSessions(currentUserId, asAdmin = isAdmin).asUiState()

    val paymentLinks: StateFlow<UiState<List<PaymentLink>>> =
        repository.observePaymentLinks(currentUserId, asAdmin = isAdmin).asUiState()

    val subscriptions: StateFlow<UiState<List<SubscriptionOrder>>> =
        repository.observeSubscriptions(currentUserId, asAdmin = isAdmin).asUiState()

    val supportTickets: StateFlow<UiState<List<SupportTicket>>> =
        repository.observeSupportTickets(currentUserId, asAdmin = isAdmin).asUiState()

    val auditLogs: StateFlow<UiState<List<AuditLogEntry>>> =
        repository.observeAuditLogs(asAdmin = isAdmin).asUiState()

    val funnelEvents: StateFlow<UiState<List<FunnelEvent>>> =
        repository.observeFunnelEvents(asAdmin = isAdmin).asUiState()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, userEmail, displayName)
                .onFailure { emitToast(it.localizedMessage ?: "Profile sync issue") }
        }
        viewModelScope.launch {
            userProfile.collect { state ->
                if (state is UiState.Success && state.data != null) {
                    val code = state.data.languageCode
                    if (code.isNotBlank() && code != _languageCode.value) {
                        _languageCode.value = code
                    }
                }
            }
        }
        // Server-synced countdown tick
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                _nowEpochMs.value = System.currentTimeMillis()
            }
        }
    }

    private fun <T> Flow<T>.asUiState(): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: "Unable to load data"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun openSession(sessionId: String) {
        _activeSessionId.value = sessionId
        _checkoutSheetSessionId.value = sessionId
        _lastAutoPayOutcome.value = null
    }

    fun setLanguage(code: String) {
        _languageCode.value = code
        viewModelScope.launch {
            repository.updateUserPreferences(currentUserId, languageCode = code)
        }
    }

    fun emitToast(msg: String) {
        _toastMessages.tryEmit(msg)
    }

    private fun currentSettings(): MerchantSettings =
        (merchantSettings.value as? UiState.Success)?.data ?: MerchantSettings()

    private fun currentProfile(): UserProfile =
        (userProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            email = userEmail,
            displayName = displayName,
            role = if (isAdmin) "owner" else "merchant",
            trialStartedAtEpochMs = System.currentTimeMillis()
        )

    private fun currentSessions(): List<PaymentSession> =
        (sessions.value as? UiState.Success)?.data.orEmpty()

    // --- Store & Checkout Actions ---

    fun openSetupWizard(show: Boolean) {
        _showSetupWizard.value = show
    }

    fun openPrivacyPage(show: Boolean) {
        _showPrivacyPage.value = show
    }

    fun dismissCheckoutSheet() {
        _checkoutSheetSessionId.value = null
        _lastAutoPayOutcome.value = null
    }

    fun openCheckoutSheetFor(sessionId: String) {
        _activeSessionId.value = sessionId
        _checkoutSheetSessionId.value = sessionId
        _lastAutoPayOutcome.value = null
    }

    fun saveWizardStep1(businessName: String, upiId: String, brandColorHex: String, onDone: () -> Unit = {}) {
        if (businessName.isBlank()) {
            emitToast("Enter your business name")
            return
        }
        if (!PayLiteEngine.isValidUpiId(upiId)) {
            emitToast("Enter a valid UPI ID (e.g. yourstore@okaxis)")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateSetupWizardConfig(
                userId = currentUserId,
                businessName = businessName,
                upiId = upiId,
                brandColorHex = brandColorHex,
                setupStep = 2L
            ).onSuccess {
                emitToast("Step 1 saved: $businessName")
                onDone()
            }.onFailure {
                emitToast(it.localizedMessage ?: "Failed to save setup")
            }
            _isBusy.value = false
        }
    }

    fun saveWizardBankAndGmail(bank: BankConfig, gmailEmail: String, onDone: () -> Unit = {}) {
        val cleanEmail = gmailEmail.trim()
        val state = if (cleanEmail.isNotBlank() && cleanEmail.contains("@")) "PENDING_BACKEND" else "DISCONNECTED"
        viewModelScope.launch {
            _isBusy.value = true
            repository.setGmailConnection(currentUserId, cleanEmail, state, bank)
                .onSuccess {
                    repository.updateSetupWizardConfig(currentUserId, setupStep = 3L)
                    emitToast(
                        if (state == "PENDING_BACKEND") "Saved ${bank.displayName} • Gmail awaiting OAuth backend"
                        else "Saved ${bank.displayName}"
                    )
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to save bank settings") }
            _isBusy.value = false
        }
    }

    fun disconnectGmail() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.disconnectGmail(currentUserId)
                .onSuccess { emitToast("Gmail disconnected. No alert emails will be read.") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not disconnect Gmail") }
            _isBusy.value = false
        }
    }

    fun saveWizardDeveloperStep(webhookUrl: String, rotateKeys: Boolean, onDone: () -> Unit = {}) {
        val profile = currentProfile()
        val apiPreview = if (rotateKeys || profile.apiKeyPreview.isBlank()) {
            "pl_live_••••${PayLiteEngine.generateSecureId("k", 2).takeLast(4)}"
        } else profile.apiKeyPreview
        val whPreview = if (rotateKeys || profile.webhookSecretPreview.isBlank()) {
            "whsec_••••${PayLiteEngine.generateSecureId("s", 2).takeLast(4)}"
        } else profile.webhookSecretPreview
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateSetupWizardConfig(
                userId = currentUserId,
                webhookUrl = webhookUrl,
                apiKeyPreview = apiPreview,
                webhookSecretPreview = whPreview,
                setupStep = 4L
            ).onSuccess {
                emitToast(if (rotateKeys) "New key previews generated (configure secrets on server)" else "Developer settings saved")
                onDone()
            }.onFailure {
                emitToast(it.localizedMessage ?: "Save failed")
            }
            _isBusy.value = false
        }
    }

    fun startProductCheckout(product: DemoProduct, forceDuplicateQueueTest: Boolean = false, openAsSheet: Boolean = true) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val profile = currentProfile()
            val settings = currentSettings()
            val merchantUpi = profile.upiId.takeIf { PayLiteEngine.isValidUpiId(it) } ?: settings.upiId
            val merchantName = profile.effectiveBusinessName.ifBlank { settings.payeeName }
            val orderId = if (forceDuplicateQueueTest) {
                "ORD-Q-${System.currentTimeMillis() % 100000}"
            } else {
                "ORD-${product.sku.takeLast(2)}-${(System.currentTimeMillis() / 10000L) % 100000}"
            }
            repository.createOrGetCheckoutSession(
                orderId = orderId,
                productTitle = product.title,
                amountPaise = product.amountPaise,
                merchantUpiId = merchantUpi,
                payeeName = merchantName,
                mode = PaymentMode.UPI,
                forceDuplicateDemoBuyer = forceDuplicateQueueTest
            ).onSuccess { session ->
                _activeSessionId.value = session.id
                _lastAutoPayOutcome.value = null
                if (openAsSheet) {
                    _checkoutSheetSessionId.value = session.id
                } else {
                    _checkoutSheetSessionId.value = session.id
                }
                if (session.parsedState == SessionState.QUEUED) {
                    emitToast("Another checkout is active — added to queue!")
                } else {
                    emitToast("Exact amount ${PayLiteEngine.formatInr(session.amountPaise, true)} reserved for 5 min")
                }
            }.onFailure {
                emitToast(it.localizedMessage ?: "Failed to create checkout session")
            }
            _isBusy.value = false
        }
    }

    /**
     * Quick exact-amount checkout from Home: never adds paise and enforces one active payment
     * per (UPI ID, exact amount) pair.
     */
    fun createExactQuickCheckout(
        amountRupees: String,
        note: String,
        openSheet: Boolean = true,
        onCreated: (PaymentSession) -> Unit = {},
    ) {
        if (_isBusy.value) return
        val profile = currentProfile()
        if (!profile.hasValidUpi || !profile.hasBusinessName) {
            emitToast("Complete your business name & UPI ID setup first")
            _showSetupWizard.value = true
            return
        }
        val paise = PayLiteEngine.parseRupeesToPaise(amountRupees)
        if (paise == null) {
            emitToast("Enter a valid INR amount (₹1 – ₹1,00,00,00,000)")
            return
        }
        val merchantUpi = profile.upiId.trim()
        val merchantName = profile.effectiveBusinessName
        val nowMs = System.currentTimeMillis()
        if (PayLiteEngine.hasActiveExactAmountConflict(merchantUpi, paise, currentSessions(), nowMs)) {
            emitToast("Please wait — an active payment for exact ${PayLiteEngine.formatInr(paise)} is already open.")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            repository.createExactQuickSession(
                productTitle = note.trim().ifBlank { "Bill Payment" },
                amountPaise = paise,
                merchantUpiId = merchantUpi,
                payeeName = merchantName,
            ).onSuccess { session ->
                _activeSessionId.value = session.id
                _lastAutoPayOutcome.value = null
                if (openSheet) {
                    _checkoutSheetSessionId.value = session.id
                }
                emitToast("Exact ${PayLiteEngine.formatInr(session.amountPaise)} checkout ready for 5 min")
                onCreated(session)
            }.onFailure {
                emitToast(it.localizedMessage ?: "Could not start checkout")
            }
            _isBusy.value = false
        }
    }

    fun startTestCheckoutPayment() {
        val profile = currentProfile()
        val settings = currentSettings()
        val merchantUpi = profile.upiId.takeIf { PayLiteEngine.isValidUpiId(it) } ?: settings.upiId
        val merchantName = profile.effectiveBusinessName.ifBlank { settings.payeeName }
        viewModelScope.launch {
            _isBusy.value = true
            val orderId = "TEST-${System.currentTimeMillis() % 100000}"
            repository.createOrGetCheckoutSession(
                orderId = orderId,
                productTitle = "Test Gateway Payment",
                amountPaise = 1000L, // ₹10.00 + unique paise offset
                merchantUpiId = merchantUpi,
                payeeName = merchantName,
                mode = PaymentMode.UPI,
                forceDuplicateDemoBuyer = true
            ).onSuccess { session ->
                _showSetupWizard.value = false
                _activeSessionId.value = session.id
                _checkoutSheetSessionId.value = session.id
                _lastAutoPayOutcome.value = null
                emitToast("Test checkout ready: pay exact ${PayLiteEngine.formatInr(session.amountPaise, true)}")
            }.onFailure {
                emitToast(it.localizedMessage ?: "Could not start test payment")
            }
            _isBusy.value = false
        }
    }

    /**
     * Evaluates a bank credit alert email against the strict Auto-PAID rules using the seller's chosen bank.
     * In production, this runs on the server reading Gmail. In-app test mode demonstrates exact DKIM,
     * unique-paise, duplicate-UTR, and time-window behavior without weakening Firestore PAID security rules.
     */
    fun simulateAutoPayEmail(
        session: PaymentSession,
        sender: String,
        authHeader: String,
        emailBody: String,
        alertTimestampMs: Long = System.currentTimeMillis(),
    ) {
        val profile = currentProfile()
        val bank = profile.parsedBank
        val parsed = PayLiteEngine.parseBankCreditAlert(
            sender = sender,
            body = emailBody,
            authHeader = authHeader,
            allowedSendersCsv = bank.senderAddresses.joinToString(","),
            alertTimestampMs = alertTimestampMs,
            expectedBank = bank
        )
        val allSessions = currentSessions()
        val usedUtrs = allSessions
            .filter { it.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED) && it.utr.isNotBlank() }
            .map { it.utr }
            .toSet()

        val outcome = PayLiteEngine.evaluateAutoPayment(
            alert = parsed,
            bank = bank,
            pendingSessions = allSessions,
            usedUtrs = usedUtrs,
            webhookSecret = profile.webhookSecretPreview.ifBlank { "whsec_demo_preview" }
        )
        _lastAutoPayOutcome.value = outcome

        viewModelScope.launch {
            when (outcome) {
                is AutoPayOutcome.AutoPaid -> {
                    if (isAdmin) {
                        repository.adminUpdateSessionState(
                            session = outcome.session,
                            target = SessionState.PAID,
                            bankAlertMatched = true,
                            bankAlertNote = "AUTO-PAID verified via DKIM (${outcome.dkimDomain}), UTR ${outcome.utr}",
                            utr = outcome.utr,
                            autoDetected = true,
                            dkimVerifiedDomain = outcome.dkimDomain,
                            webhookSignaturePreview = outcome.webhookSignature,
                            webhookPayloadPreview = outcome.webhookPayload
                        )
                    } else {
                        repository.flagSessionForReviewWithNote(
                            session = outcome.session,
                            note = "Test match OK (DKIM ${outcome.dkimDomain}). In production server marks AUTO-PAID & sends webhook.",
                            utr = outcome.utr
                        )
                    }
                    emitToast("DKIM & unique paise matched! Signed webhook preview generated.")
                }
                is AutoPayOutcome.UnderReview -> {
                    val target = outcome.candidate ?: session
                    repository.flagSessionForReviewWithNote(
                        session = target,
                        note = outcome.reason,
                        utr = outcome.alert.utr
                    )
                    emitToast("Routed to Under Review: ${outcome.reason}")
                }
            }
        }
    }

    fun promoteQueuedSession(session: PaymentSession) {
        viewModelScope.launch {
            repository.tryPromoteQueuedSession(session)
                .onSuccess { promoted ->
                    if (promoted) emitToast("Your turn! Slot is now ACTIVE for 5 minutes.")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Queue check failed") }
        }
    }

    fun markSessionExpired(session: PaymentSession) {
        viewModelScope.launch {
            repository.updateSessionStateBuyer(session, SessionState.EXPIRED)
        }
    }

    fun cancelSession(session: PaymentSession) {
        viewModelScope.launch {
            repository.updateSessionStateBuyer(session, SessionState.CANCELLED)
                .onSuccess { emitToast("Session cancelled and slot released") }
                .onFailure { emitToast(it.localizedMessage ?: "Cancel failed") }
        }
    }

    fun submitPaidClaim(session: PaymentSession, utr: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.submitBuyerPaidClaim(session, utr)
                .onSuccess {
                    emitToast("Sent for review. Do not pay again.")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not submit UTR") }
            _isBusy.value = false
        }
    }

    fun placeCod(session: PaymentSession) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.placeCodOrder(session)
                .onSuccess { emitToast("COD order placed (money not yet received)") }
                .onFailure { emitToast(it.localizedMessage ?: "COD failed") }
            _isBusy.value = false
        }
    }

    fun recordFunnel(type: FunnelEventType, mode: String) {
        viewModelScope.launch { repository.recordFunnelEvent(type, mode) }
    }

    // --- Payment Links ---

    fun createPaymentLink(
        upiId: String,
        payeeName: String,
        amountRupees: String,
        note: String,
        expiryDays: Int,
        onCreated: (PaymentLink) -> Unit,
    ) {
        val paise = PayLiteEngine.parseRupeesToPaise(amountRupees)
        if (paise == null) {
            emitToast("Enter a valid INR amount (₹1 – ₹1,00,00,00,000)")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.createPaymentLink(currentProfile(), upiId, payeeName, paise, note, expiryDays)
                .onSuccess {
                    emitToast("Payment link created!")
                    onCreated(it)
                }
                .onFailure { emitToast(it.localizedMessage ?: "Could not create link") }
            _isBusy.value = false
        }
    }

    fun updateLinkStatus(linkId: String, status: LinkCreatorStatus) {
        viewModelScope.launch {
            repository.updateLinkCreatorStatus(linkId, status)
                .onSuccess { emitToast("Marked as ${status.name} (by creator)") }
                .onFailure { emitToast(it.localizedMessage ?: "Update failed") }
        }
    }

    fun reviewLinkBuyerClaim(linkId: String, approve: Boolean) {
        viewModelScope.launch {
            val next = if (approve) BuyerClaimState.APPROVED else BuyerClaimState.REJECTED
            repository.updateLinkClaimState(linkId, next)
                .onSuccess { emitToast(if (approve) "Claim approved (confirmed by seller)" else "Claim rejected") }
                .onFailure { emitToast(it.localizedMessage ?: "Update failed") }
        }
    }

    fun submitLinkUtr(link: PaymentLink, utr: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.submitLinkBuyerUtr(link, utr)
                .onSuccess {
                    emitToast("UTR submitted for seller review")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Invalid or reused UTR") }
        }
    }

    fun reportLink(linkId: String) {
        viewModelScope.launch {
            repository.reportPaymentLink(linkId)
                .onSuccess { emitToast("Link reported to admin") }
                .onFailure { emitToast(it.localizedMessage ?: "Report failed") }
        }
    }

    fun adminToggleLinkDisabled(linkId: String, disabled: Boolean) {
        viewModelScope.launch {
            repository.adminToggleLinkDisabled(linkId, disabled)
                .onSuccess { emitToast(if (disabled) "Link disabled" else "Link re-enabled") }
                .onFailure { emitToast(it.localizedMessage ?: "Action failed") }
        }
    }

    // --- Admin Actions ---

    fun adminSetOrderState(session: PaymentSession, target: SessionState, note: String? = null, utr: String? = null) {
        viewModelScope.launch {
            repository.adminUpdateSessionState(
                session = session,
                target = target,
                bankAlertMatched = if (note != null) true else null,
                bankAlertNote = note,
                utr = utr
            ).onSuccess {
                emitToast("Order ${session.orderId} marked ${target.label}")
            }.onFailure {
                emitToast(it.localizedMessage ?: "Admin action denied")
            }
        }
    }

    fun parseAndMatchBankAlert(sender: String, authHeader: String, body: String) {
        val settings = currentSettings()
        val parsed = PayLiteEngine.parseBankCreditAlert(
            sender = sender,
            body = body,
            authHeader = authHeader,
            allowedSendersCsv = settings.bankAlertSenders,
        )
        val allSessions = currentSessions()
        val usedUtrs = allSessions
            .filter { it.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED) && it.utr.isNotBlank() }
            .map { it.utr }
            .toSet()

        val result = PayLiteEngine.matchBankAlertToSessions(parsed, allSessions, usedUtrs)
        _alertMatchResults.value = listOf(result) + _alertMatchResults.value.take(9)

        if (result is AlertMatchResult.ExactMatch) {
            emitToast("Bank alert matched ${result.session.orderId}! Marking Under Review.")
            viewModelScope.launch {
                repository.adminUpdateSessionState(
                    session = result.session,
                    target = SessionState.UNDER_REVIEW,
                    bankAlertMatched = true,
                    bankAlertNote = "Bank alert found from ${parsed.sender} (UTR ${parsed.utr})",
                    utr = parsed.utr
                )
            }
        } else if (result is AlertMatchResult.Ambiguous) {
            emitToast("Ambiguous alert added to manual review list")
        } else if (result is AlertMatchResult.Unmatched) {
            emitToast("No single match: ${result.reason}")
        }
    }

    fun runBankCsvReconciliation(csvText: String) {
        val rows = PayLiteEngine.parseBankStatementCsv(csvText)
        if (rows.isEmpty()) {
            emitToast("No valid CSV rows found. Expected: date,utr,amount,description")
            return
        }
        val items = PayLiteEngine.reconcileStatement(rows, currentSessions())
        _reconciliationResults.value = items
        val matched = items.count { it.status == com.example.domain.ReconciliationStatus.MATCHED }
        emitToast("Parsed ${rows.size} rows: $matched exact match(es)")
    }

    fun markMatchedOrdersReconciled() {
        val matchedOrderIds = _reconciliationResults.value
            .filter { it.status == com.example.domain.ReconciliationStatus.MATCHED }
            .map { it.orderId }
            .toSet()
        val targets = currentSessions().filter { it.orderId in matchedOrderIds && it.parsedState != SessionState.RECONCILED }
        if (targets.isEmpty()) {
            emitToast("No matched orders pending reconciliation")
            return
        }
        viewModelScope.launch {
            targets.forEach { s ->
                repository.adminUpdateSessionState(s, SessionState.RECONCILED)
            }
            emitToast("Marked ${targets.size} order(s) RECONCILED")
        }
    }

    fun saveMerchantSettings(updated: MerchantSettings) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveMerchantSettings(updated)
                .onSuccess { emitToast("Merchant settings saved") }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to save settings") }
            _isBusy.value = false
        }
    }

    fun updateMyUpiProfile(upiId: String, payeeName: String) {
        if (!PayLiteEngine.isValidUpiId(upiId)) {
            emitToast("Enter a valid UPI ID (e.g. yourname@okicici)")
            return
        }
        viewModelScope.launch {
            repository.updateUserPreferences(currentUserId, upiId = upiId, payeeName = payeeName)
                .onSuccess { emitToast("Your UPI profile updated") }
                .onFailure { emitToast(it.localizedMessage ?: "Update failed") }
        }
    }

    fun submitSubscription(utr: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.submitSubscriptionUtr(utr)
                .onSuccess { emitToast("₹499 payment sent for verification") }
                .onFailure { emitToast(it.localizedMessage ?: "Could not submit subscription UTR") }
            _isBusy.value = false
        }
    }

    fun reviewSubscription(order: SubscriptionOrder, approve: Boolean) {
        viewModelScope.launch {
            repository.adminReviewSubscription(order, approve)
                .onSuccess { emitToast(if (approve) "Plan activated (+365 days)" else "Subscription rejected") }
                .onFailure { emitToast(it.localizedMessage ?: "Review failed") }
        }
    }

    fun submitSupportTicket(sessionId: String, subject: String, message: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.createSupportTicket(sessionId, subject, message)
                .onSuccess {
                    emitToast("Support ticket created")
                    onDone()
                }
                .onFailure { emitToast(it.localizedMessage ?: "Ticket failed") }
        }
    }

    fun resolveTicket(ticketId: String) {
        viewModelScope.launch {
            repository.resolveSupportTicket(ticketId)
                .onSuccess { emitToast("Ticket marked resolved") }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to resolve ticket") }
        }
    }

    fun computeFunnel(events: List<FunnelEvent>): FunnelSummary {
        val counts = events.groupingBy { it.parsedType }.eachCount()
        return FunnelSummary(
            pageOpened = counts[FunnelEventType.PAGE_OPENED] ?: 0,
            upiTapped = counts[FunnelEventType.UPI_TAPPED] ?: 0,
            qrDownloaded = counts[FunnelEventType.QR_DOWNLOADED] ?: 0,
            markedPaid = counts[FunnelEventType.MARKED_PAID] ?: 0,
            approved = counts[FunnelEventType.APPROVED] ?: 0,
            failed = counts[FunnelEventType.FAILED] ?: 0,
            expired = counts[FunnelEventType.EXPIRED] ?: 0,
        )
    }
}
