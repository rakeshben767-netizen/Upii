package com.example.data

import com.example.domain.PayLiteEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PayLiteRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing PayLite.")

    private fun currentEmail(): String = auth.currentUser?.email ?: ""

    private fun isOwnerAuth(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(OWNER_EMAIL, ignoreCase = true)
    }

    // --- User Profile ---

    suspend fun ensureUserProfile(userId: String, email: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val docRef = db.collection("users").document(userId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val role = if (isOwnerAuth()) "owner" else "merchant"
                val now = System.currentTimeMillis()
                val payload = mapOf(
                    "userId" to userId,
                    "email" to email.ifBlank { "user@paylite.app" }.take(200),
                    "displayName" to displayName.ifBlank { "PayLite Merchant" }.take(120),
                    "role" to role,
                    "planStatus" to "TRIAL",
                    "trialStartedAtEpochMs" to now,
                    "trialLinksUsed" to 0L,
                    "planExpiresAtEpochMs" to 0L,
                    "languageCode" to "en",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, est) }
                .catch { error -> logFlowError(error, OperationType.GET, path, userId); throw error }
        )
    }

    suspend fun updateUserPreferences(
        userId: String,
        displayName: String? = null,
        upiId: String? = null,
        payeeName: String? = null,
        languageCode: String? = null,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            displayName?.let { updates["displayName"] = it.trim().take(120) }
            upiId?.let { updates["upiId"] = it.trim().take(120) }
            payeeName?.let { updates["payeeName"] = it.trim().take(120) }
            languageCode?.let { updates["languageCode"] = it.trim().take(10) }
            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSetupWizardConfig(
        userId: String,
        businessName: String? = null,
        upiId: String? = null,
        brandColorHex: String? = null,
        selectedBank: BankConfig? = null,
        webhookUrl: String? = null,
        apiKeyPreview: String? = null,
        webhookSecretPreview: String? = null,
        setupStep: Long? = null,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            businessName?.let {
                val clean = it.trim().take(120)
                updates["businessName"] = clean
                updates["payeeName"] = clean
            }
            upiId?.let {
                require(PayLiteEngine.isValidUpiId(it)) { "Invalid UPI ID format (e.g. name@bank)" }
                updates["upiId"] = it.trim().take(120)
            }
            brandColorHex?.let {
                val safe = if (Regex("^#[0-9A-Fa-f]{6}$").matches(it.trim())) it.trim() else "#0B3B2E"
                updates["brandColorHex"] = safe
            }
            selectedBank?.let { updates["selectedBankCode"] = it.code }
            webhookUrl?.let { updates["webhookUrl"] = it.trim().take(500) }
            apiKeyPreview?.let { updates["apiKeyPreview"] = it.trim().take(80) }
            webhookSecretPreview?.let { updates["webhookSecretPreview"] = it.trim().take(80) }
            setupStep?.let { updates["setupStep"] = it.coerceIn(1L, 4L) }
            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setGmailConnection(
        userId: String,
        email: String,
        state: String,
        selectedBank: BankConfig,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val cleanEmail = email.trim().take(200)
            val validState = if (state in setOf("DISCONNECTED", "PENDING_BACKEND", "CONNECTED")) state else "DISCONNECTED"
            db.collection("users").document(userId).update(
                mapOf(
                    "gmailConnectedEmail" to cleanEmail,
                    "gmailConnectionState" to validState,
                    "selectedBankCode" to selectedBank.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun disconnectGmail(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            db.collection("users").document(userId).update(
                mapOf(
                    "gmailConnectedEmail" to "",
                    "gmailConnectionState" to "DISCONNECTED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Merchant Settings ---

    fun observeMerchantSettings(): Flow<MerchantSettings> = flow {
        val uid = requireUserId()
        val path = "merchant_settings"
        emitAll(
            db.collection("merchant_settings")
                .limit(1)
                .snapshots()
                .map { qs ->
                    qs.documents.firstOrNull()?.toObject(MerchantSettings::class.java, est)
                        ?: MerchantSettings()
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    suspend fun saveMerchantSettings(settings: MerchantSettings): Result<Unit> {
        val uid = requireUserId()
        val path = "merchant_settings/$uid"
        return try {
            require(PayLiteEngine.isValidUpiId(settings.upiId)) { "Invalid UPI ID format (e.g. name@bank)" }
            val safeColor = if (Regex("^#[0-9A-Fa-f]{6}$").matches(settings.brandColorHex.trim())) {
                settings.brandColorHex.trim()
            } else "#047857"
            val payload = mapOf(
                "ownerUid" to uid,
                "upiId" to settings.upiId.trim(),
                "payeeName" to settings.payeeName.trim().ifBlank { "PayLite Store" }.take(120),
                "appName" to settings.appName.trim().ifBlank { "PayLite" }.take(60),
                "logoUrl" to settings.logoUrl.trim().take(500),
                "brandColorHex" to safeColor,
                "supportPhone" to settings.supportPhone.trim().take(30),
                "supportEmail" to settings.supportEmail.trim().take(160),
                "whatsappNumber" to settings.whatsappNumber.trim().take(30),
                "webhookUrl" to settings.webhookUrl.trim().take(500),
                "webhookSecretHint" to settings.webhookSecretHint.trim().take(80),
                "apiKeyHint" to settings.apiKeyHint.trim().take(80),
                "bankAlertSenders" to settings.bankAlertSenders.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("merchant_settings").document(uid).set(payload, SetOptions.merge()).await()
            appendAuditLog("SETTINGS_UPDATED", uid, "Updated merchant UPI (${settings.upiId}) & support config")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Sessions & Atomic Single-Slot FIFO Queue ---

    fun observeSessions(userId: String, asAdmin: Boolean): Flow<List<PaymentSession>> = flow {
        val path = "sessions"
        val query = if (asAdmin) {
            db.collection("sessions")
        } else {
            db.collection("sessions").whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { qs ->
                    qs.toObjects(PaymentSession::class.java, est)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: it.expiresAtEpochMs }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    /**
     * Creates an idempotent checkout session for an orderId, acquiring the single-active-slot
     * lock inside a Firestore transaction so two buyers can NEVER both become ACTIVE.
     */
    suspend fun createOrGetCheckoutSession(
        orderId: String,
        productTitle: String,
        amountPaise: Long,
        merchantUpiId: String,
        payeeName: String,
        mode: PaymentMode = PaymentMode.UPI,
        forceDuplicateDemoBuyer: Boolean = false,
    ): Result<PaymentSession> {
        val uid = requireUserId()
        val path = "sessions"
        return try {
            require(amountPaise in 100L..PayLiteEngine.MAX_AMOUNT_PAISE) { "Amount must be between ₹1 and ₹1,00,00,00,000 (1 Billion)" }
            require(PayLiteEngine.isValidUpiId(merchantUpiId)) { "Merchant UPI ID is not configured properly" }

            // Fetch user's existing sessions to check idempotency and allocate unique paise offset
            val existingUserSessions = db.collection("sessions")
                .whereEqualTo("userId", uid)
                .get()
                .await()
                .toObjects(PaymentSession::class.java, est)

            if (!forceDuplicateDemoBuyer) {
                val existing = existingUserSessions.firstOrNull { it.orderId == orderId }
                if (existing != null) {
                    return Result.success(existing)
                }
            }

            val pendingAmounts = existingUserSessions
                .filter {
                    it.parsedMode == PaymentMode.UPI &&
                        it.parsedState in setOf(SessionState.CREATED, SessionState.QUEUED, SessionState.ACTIVE, SessionState.PROCESSING, SessionState.UNDER_REVIEW)
                }
                .map { it.amountPaise }
                .toSet()

            val (exactAmountPaise, uniqueOffsetPaise) = if (mode == PaymentMode.UPI) {
                PayLiteEngine.allocateUniqueAmountPaise(amountPaise, pendingAmounts)
            } else {
                amountPaise to 0L
            }

            val sessionId = PayLiteEngine.generateSecureId("sess", 10)
            val upiKey = PayLiteEngine.sanitizeUpiKey(merchantUpiId)
            val lockRef = db.collection("queue_locks").document(upiKey)
            val sessionRef = db.collection("sessions").document(sessionId)
            val nowMs = System.currentTimeMillis()
            val expiresMs = nowMs + ACTIVE_SLOT_DURATION_MS

            val created = db.runTransaction { tx ->
                val lockSnap = tx.get(lockRef)
                val activeId = lockSnap.getString("activeSessionId") ?: ""
                val activeExpires = lockSnap.getLong("activeExpiresAtEpochMs") ?: 0L
                val slotFree = activeId.isBlank() || activeExpires <= nowMs

                val targetState = if (mode == PaymentMode.COD) {
                    SessionState.COD_PLACED
                } else if (slotFree) {
                    SessionState.ACTIVE
                } else {
                    SessionState.QUEUED
                }
                val queuePos = if (targetState == SessionState.QUEUED) 1L else 0L
                val createState = if (targetState == SessionState.COD_PLACED) SessionState.ACTIVE else targetState

                val sessionPayload = mapOf(
                    "userId" to uid,
                    "orderId" to orderId.take(120),
                    "productTitle" to productTitle.take(140),
                    "baseAmountPaise" to amountPaise,
                    "uniquePaiseOffset" to uniqueOffsetPaise,
                    "amountPaise" to exactAmountPaise,
                    "merchantUpiId" to merchantUpiId.trim(),
                    "payeeName" to payeeName.trim().take(120),
                    "mode" to mode.name,
                    "state" to createState.name,
                    "queuePosition" to queuePos,
                    "bankAlertMatched" to false,
                    "autoDetected" to false,
                    "expiresAtEpochMs" to expiresMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                tx.set(sessionRef, sessionPayload)

                if (createState == SessionState.ACTIVE && mode == PaymentMode.UPI) {
                    tx.set(
                        lockRef,
                        mapOf(
                            "upiKey" to upiKey,
                            "activeSessionId" to sessionId,
                            "activeExpiresAtEpochMs" to expiresMs,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                PaymentSession(
                    id = sessionId,
                    userId = uid,
                    orderId = orderId,
                    productTitle = productTitle,
                    baseAmountPaise = amountPaise,
                    uniquePaiseOffset = uniqueOffsetPaise,
                    amountPaise = exactAmountPaise,
                    merchantUpiId = merchantUpiId.trim(),
                    payeeName = payeeName.trim(),
                    mode = mode.name,
                    state = createState.name,
                    queuePosition = queuePos,
                    bankAlertMatched = false,
                    autoDetected = false,
                    expiresAtEpochMs = expiresMs,
                )
            }.await()

            recordFunnelEvent(FunnelEventType.PAGE_OPENED, mode.name)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Creates an exact-amount UPI checkout session (zero paise offset added).
     * Enforces one active payment per (merchantUpiId, exactAmountPaise); otherwise returns an error
     * asking the payer to wait until the existing session completes or expires.
     */
    suspend fun createExactQuickSession(
        productTitle: String,
        amountPaise: Long,
        merchantUpiId: String,
        payeeName: String,
    ): Result<PaymentSession> {
        val uid = requireUserId()
        val path = "sessions"
        return try {
            require(amountPaise in 100L..PayLiteEngine.MAX_AMOUNT_PAISE) { "Amount must be between ₹1 and ₹1,00,00,00,000 (1 Billion)" }
            require(PayLiteEngine.isValidUpiId(merchantUpiId)) { "Complete UPI ID setup before creating a payment" }

            val nowMs = System.currentTimeMillis()
            val normalizedUpi = merchantUpiId.trim()
            val existingSessions = db.collection("sessions")
                .whereEqualTo("userId", uid)
                .get()
                .await()
                .toObjects(PaymentSession::class.java, est)

            val conflict = existingSessions.firstOrNull { s ->
                s.merchantUpiId.equals(normalizedUpi, ignoreCase = true) &&
                    s.amountPaise == amountPaise &&
                    s.parsedMode == PaymentMode.UPI &&
                    s.parsedState in setOf(SessionState.CREATED, SessionState.ACTIVE, SessionState.PROCESSING, SessionState.UNDER_REVIEW) &&
                    s.expiresAtEpochMs > nowMs
            }
            if (conflict != null) {
                throw IllegalStateException("Please wait — an active payment for exact ${PayLiteEngine.formatInr(amountPaise)} is already open for this UPI ID.")
            }

            val sessionId = PayLiteEngine.generateSecureId("pay", 10)
            val orderId = "PL-${PayLiteEngine.generateSecureId("o", 3).removePrefix("o_").uppercase()}"
            val expiresMs = nowMs + ACTIVE_SLOT_DURATION_MS
            val sessionRef = db.collection("sessions").document(sessionId)

            val payload = mapOf(
                "userId" to uid,
                "orderId" to orderId,
                "productTitle" to productTitle.trim().ifBlank { "UPI Payment" }.take(140),
                "baseAmountPaise" to amountPaise,
                "uniquePaiseOffset" to 0L,
                "amountPaise" to amountPaise,
                "merchantUpiId" to normalizedUpi,
                "payeeName" to payeeName.trim().ifBlank { "PayLite Merchant" }.take(120),
                "mode" to PaymentMode.UPI.name,
                "state" to SessionState.ACTIVE.name,
                "queuePosition" to 0L,
                "bankAlertMatched" to false,
                "autoDetected" to false,
                "expiresAtEpochMs" to expiresMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            sessionRef.set(payload).await()
            recordFunnelEvent(FunnelEventType.PAGE_OPENED, PaymentMode.UPI.name)

            Result.success(
                PaymentSession(
                    id = sessionId,
                    userId = uid,
                    orderId = orderId,
                    productTitle = productTitle.trim().ifBlank { "UPI Payment" },
                    baseAmountPaise = amountPaise,
                    uniquePaiseOffset = 0L,
                    amountPaise = amountPaise,
                    merchantUpiId = normalizedUpi,
                    payeeName = payeeName.trim().ifBlank { "PayLite Merchant" },
                    mode = PaymentMode.UPI.name,
                    state = SessionState.ACTIVE.name,
                    queuePosition = 0L,
                    bankAlertMatched = false,
                    autoDetected = false,
                    expiresAtEpochMs = expiresMs,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Tries to promote a QUEUED session to ACTIVE if the active lock has freed or expired.
     */
    suspend fun tryPromoteQueuedSession(session: PaymentSession): Result<Boolean> {
        val uid = requireUserId()
        val path = "sessions/${session.id}"
        return try {
            val upiKey = PayLiteEngine.sanitizeUpiKey(session.merchantUpiId)
            val lockRef = db.collection("queue_locks").document(upiKey)
            val sessionRef = db.collection("sessions").document(session.id)
            val nowMs = System.currentTimeMillis()
            val newExpiry = nowMs + ACTIVE_SLOT_DURATION_MS

            val promoted = db.runTransaction { tx ->
                val lockSnap = tx.get(lockRef)
                val activeId = lockSnap.getString("activeSessionId") ?: ""
                val activeExpires = lockSnap.getLong("activeExpiresAtEpochMs") ?: 0L
                val slotFree = activeId.isBlank() || activeExpires <= nowMs || activeId == session.id
                if (!slotFree) return@runTransaction false

                tx.set(
                    lockRef,
                    mapOf(
                        "upiKey" to upiKey,
                        "activeSessionId" to session.id,
                        "activeExpiresAtEpochMs" to newExpiry,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.update(
                    sessionRef,
                    mapOf(
                        "state" to SessionState.ACTIVE.name,
                        "queuePosition" to 0L,
                        "expiresAtEpochMs" to newExpiry,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                true
            }.await()

            if (promoted) Result.success(true) else Result.success(false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Buyer marks "I have paid" (optionally with 12-digit UTR).
     * NEVER marks order PAID — always transitions to UNDER_REVIEW, reserves UTR globally
     * inside a transaction, and frees the queue lock slot.
     */
    suspend fun submitBuyerPaidClaim(
        session: PaymentSession,
        utrRaw: String,
    ): Result<Unit> {
        val uid = requireUserId()
        val path = "sessions/${session.id}"
        return try {
            val cleanUtr = utrRaw.trim()
            if (cleanUtr.isNotEmpty()) {
                require(PayLiteEngine.isValidUtr(cleanUtr)) { "UTR must be exactly 12 digits" }
            }
            val sessionRef = db.collection("sessions").document(session.id)
            val upiKey = PayLiteEngine.sanitizeUpiKey(session.merchantUpiId)
            val lockRef = db.collection("queue_locks").document(upiKey)

            db.runTransaction { tx ->
                if (cleanUtr.isNotEmpty()) {
                    val utrRef = db.collection("utr_claims").document(cleanUtr)
                    val utrSnap = tx.get(utrRef)
                    if (utrSnap.exists()) {
                        throw IllegalStateException("This UTR ($cleanUtr) has already been submitted for another payment.")
                    }
                    tx.set(
                        utrRef,
                        mapOf(
                            "userId" to uid,
                            "targetId" to session.id,
                            "kind" to "SESSION",
                            "amountPaise" to session.amountPaise,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                val lockSnap = tx.get(lockRef)
                if (lockSnap.getString("activeSessionId") == session.id) {
                    tx.set(
                        lockRef,
                        mapOf(
                            "upiKey" to upiKey,
                            "activeSessionId" to "",
                            "activeExpiresAtEpochMs" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                val updates = mutableMapOf<String, Any>(
                    "state" to SessionState.UNDER_REVIEW.name,
                    "queuePosition" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanUtr.isNotEmpty()) updates["utr"] = cleanUtr
                tx.update(sessionRef, updates)
            }.await()

            recordFunnelEvent(FunnelEventType.MARKED_PAID, session.mode)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun placeCodOrder(session: PaymentSession): Result<Unit> {
        requireUserId()
        val path = "sessions/${session.id}"
        return try {
            val sessionRef = db.collection("sessions").document(session.id)
            val upiKey = PayLiteEngine.sanitizeUpiKey(session.merchantUpiId)
            val lockRef = db.collection("queue_locks").document(upiKey)
            db.runTransaction { tx ->
                val lockSnap = tx.get(lockRef)
                if (lockSnap.getString("activeSessionId") == session.id) {
                    tx.set(
                        lockRef,
                        mapOf(
                            "upiKey" to upiKey,
                            "activeSessionId" to "",
                            "activeExpiresAtEpochMs" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                tx.update(
                    sessionRef,
                    mapOf(
                        "mode" to PaymentMode.COD.name,
                        "state" to SessionState.COD_PLACED.name,
                        "queuePosition" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSessionStateBuyer(session: PaymentSession, target: SessionState): Result<Unit> {
        requireUserId()
        val path = "sessions/${session.id}"
        return try {
            require(PayLiteEngine.canTransition(session.parsedState, target, isAdmin = false)) {
                "Cannot move from ${session.parsedState.label} to ${target.label}"
            }
            val upiKey = PayLiteEngine.sanitizeUpiKey(session.merchantUpiId)
            val lockRef = db.collection("queue_locks").document(upiKey)
            val sessionRef = db.collection("sessions").document(session.id)
            db.runTransaction { tx ->
                if (target in setOf(SessionState.CANCELLED, SessionState.EXPIRED)) {
                    val lockSnap = tx.get(lockRef)
                    if (lockSnap.getString("activeSessionId") == session.id) {
                        tx.set(
                            lockRef,
                            mapOf(
                                "upiKey" to upiKey,
                                "activeSessionId" to "",
                                "activeExpiresAtEpochMs" to 0L,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                }
                tx.update(
                    sessionRef,
                    mapOf(
                        "state" to target.name,
                        "queuePosition" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            if (target == SessionState.EXPIRED) recordFunnelEvent(FunnelEventType.EXPIRED, session.mode)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSessionState(
        session: PaymentSession,
        target: SessionState,
        bankAlertMatched: Boolean? = null,
        bankAlertNote: String? = null,
        utr: String? = null,
        autoDetected: Boolean? = null,
        dkimVerifiedDomain: String? = null,
        webhookSignaturePreview: String? = null,
        webhookPayloadPreview: String? = null,
    ): Result<Unit> {
        requireUserId()
        val path = "sessions/${session.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "state" to target.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (target == SessionState.PAID && session.receiptNumber.isBlank()) {
                updates["receiptNumber"] = PayLiteEngine.generateReceiptNumber(session.orderId)
            }
            if (bankAlertMatched != null) updates["bankAlertMatched"] = bankAlertMatched
            if (bankAlertNote != null) updates["bankAlertNote"] = bankAlertNote.take(300)
            if (autoDetected != null) updates["autoDetected"] = autoDetected
            if (dkimVerifiedDomain != null) updates["dkimVerifiedDomain"] = dkimVerifiedDomain.take(120)
            if (webhookSignaturePreview != null) updates["webhookSignaturePreview"] = webhookSignaturePreview.take(128)
            if (webhookPayloadPreview != null) updates["webhookPayloadPreview"] = webhookPayloadPreview.take(600)
            if (!utr.isNullOrBlank() && PayLiteEngine.isValidUtr(utr)) updates["utr"] = utr.trim()

            db.collection("sessions").document(session.id).update(updates).await()
            appendAuditLog(
                action = "ORDER_${target.name}",
                targetId = session.id,
                details = "Order ${session.orderId} (${PayLiteEngine.formatInr(session.amountPaise, true)}) -> ${target.label}"
            )
            if (target == SessionState.PAID) recordFunnelEvent(FunnelEventType.APPROVED, session.mode)
            if (target == SessionState.FAILED) recordFunnelEvent(FunnelEventType.FAILED, session.mode)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun flagSessionForReviewWithNote(
        session: PaymentSession,
        note: String,
        utr: String? = null,
    ): Result<Unit> {
        requireUserId()
        val path = "sessions/${session.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "state" to SessionState.UNDER_REVIEW.name,
                "bankAlertNote" to note.take(300),
                "queuePosition" to 0L,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!utr.isNullOrBlank() && PayLiteEngine.isValidUtr(utr)) {
                updates["utr"] = utr.trim()
            }
            db.collection("sessions").document(session.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Payment Links ---

    fun observePaymentLinks(userId: String, asAdmin: Boolean): Flow<List<PaymentLink>> = flow {
        val path = "payment_links"
        val query = if (asAdmin) {
            db.collection("payment_links")
        } else {
            db.collection("payment_links").whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { qs ->
                    qs.toObjects(PaymentLink::class.java, est)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    suspend fun getPaymentLinkById(linkId: String): Result<PaymentLink?> {
        val path = "payment_links/$linkId"
        return try {
            val snap = db.collection("payment_links").document(linkId.trim()).get().await()
            Result.success(snap.toObject(PaymentLink::class.java, est))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createPaymentLink(
        profile: UserProfile,
        upiId: String,
        payeeName: String,
        amountPaise: Long,
        note: String,
        expiryDays: Int,
    ): Result<PaymentLink> {
        val uid = requireUserId()
        val path = "payment_links"
        return try {
            require(PayLiteEngine.isValidUpiId(upiId)) { "Invalid UPI ID format (e.g. shop@okaxis)" }
            require(payeeName.trim().isNotEmpty()) { "Payee name is required" }
            require(amountPaise in 100L..PayLiteEngine.MAX_AMOUNT_PAISE) { "Amount must be between ₹1 and ₹1,00,00,00,000 (1 Billion)" }
            val now = System.currentTimeMillis()
            if (!profile.canCreateLinks(now)) {
                throw IllegalStateException("Free limit reached ($TRIAL_MAX_LINKS links / $TRIAL_DURATION_DAYS days). Activate ₹499/year in Settings to continue.")
            }

            val linkId = PayLiteEngine.generateSecureId("lnk", 10)
            val expiryMs = if (expiryDays > 0) now + expiryDays * 86_400_000L else 0L
            val linkRef = db.collection("payment_links").document(linkId)
            val userRef = db.collection("users").document(uid)

            val payload = mapOf(
                "userId" to uid,
                "upiId" to upiId.trim(),
                "payeeName" to payeeName.trim().take(120),
                "amountPaise" to amountPaise,
                "note" to note.trim().take(180),
                "expiryEpochMs" to expiryMs,
                "creatorStatus" to LinkCreatorStatus.PENDING.name,
                "buyerClaimState" to BuyerClaimState.NONE.name,
                "reportedCount" to 0L,
                "disabled" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.runTransaction { tx ->
                tx.set(linkRef, payload)
                if (!profile.isOwner && profile.parsedPlanStatus == PlanStatus.TRIAL) {
                    val currentUsed = tx.get(userRef).getLong("trialLinksUsed") ?: 0L
                    tx.update(
                        userRef,
                        mapOf(
                            "trialLinksUsed" to (currentUsed + 1L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }.await()

            Result.success(
                PaymentLink(
                    id = linkId,
                    userId = uid,
                    upiId = upiId.trim(),
                    payeeName = payeeName.trim(),
                    amountPaise = amountPaise,
                    note = note.trim(),
                    expiryEpochMs = expiryMs,
                    creatorStatus = LinkCreatorStatus.PENDING.name,
                    buyerClaimState = BuyerClaimState.NONE.name,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLinkCreatorStatus(linkId: String, status: LinkCreatorStatus): Result<Unit> {
        requireUserId()
        val path = "payment_links/$linkId"
        return try {
            db.collection("payment_links").document(linkId).update(
                mapOf(
                    "creatorStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLinkClaimState(linkId: String, state: BuyerClaimState): Result<Unit> {
        requireUserId()
        val path = "payment_links/$linkId"
        return try {
            val updates = mutableMapOf<String, Any>(
                "buyerClaimState" to state.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (state == BuyerClaimState.APPROVED) updates["creatorStatus"] = LinkCreatorStatus.COMPLETED.name
            if (state == BuyerClaimState.REJECTED) updates["creatorStatus"] = LinkCreatorStatus.FAILED.name
            db.collection("payment_links").document(linkId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitLinkBuyerUtr(link: PaymentLink, utrRaw: String): Result<Unit> {
        val uid = requireUserId()
        val path = "payment_links/${link.id}"
        return try {
            val cleanUtr = utrRaw.trim()
            require(PayLiteEngine.isValidUtr(cleanUtr)) { "Enter a valid 12-digit UTR number" }
            val linkRef = db.collection("payment_links").document(link.id)
            val utrRef = db.collection("utr_claims").document(cleanUtr)
            db.runTransaction { tx ->
                if (tx.get(utrRef).exists()) {
                    throw IllegalStateException("UTR $cleanUtr has already been used.")
                }
                tx.set(
                    utrRef,
                    mapOf(
                        "userId" to uid,
                        "targetId" to link.id,
                        "kind" to "LINK",
                        "amountPaise" to link.amountPaise,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.update(
                    linkRef,
                    mapOf(
                        "buyerUtr" to cleanUtr,
                        "buyerClaimState" to BuyerClaimState.UNDER_REVIEW.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reportPaymentLink(linkId: String): Result<Unit> {
        requireUserId()
        val path = "payment_links/$linkId"
        return try {
            val linkRef = db.collection("payment_links").document(linkId)
            db.runTransaction { tx ->
                val count = tx.get(linkRef).getLong("reportedCount") ?: 0L
                tx.update(
                    linkRef,
                    mapOf(
                        "reportedCount" to count + 1L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminToggleLinkDisabled(linkId: String, disabled: Boolean): Result<Unit> {
        requireUserId()
        val path = "payment_links/$linkId"
        return try {
            db.collection("payment_links").document(linkId).update(
                mapOf(
                    "disabled" to disabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            appendAuditLog(if (disabled) "LINK_DISABLED" else "LINK_ENABLED", linkId, "Toggled disabled=$disabled")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Subscriptions (₹499/year) ---

    fun observeSubscriptions(userId: String, asAdmin: Boolean): Flow<List<SubscriptionOrder>> = flow {
        val path = "subscriptions"
        val query = if (asAdmin) {
            db.collection("subscriptions")
        } else {
            db.collection("subscriptions").whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { qs ->
                    qs.toObjects(SubscriptionOrder::class.java, est)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    suspend fun submitSubscriptionUtr(utrRaw: String): Result<Unit> {
        val uid = requireUserId()
        val path = "subscriptions"
        return try {
            val cleanUtr = utrRaw.trim()
            require(PayLiteEngine.isValidUtr(cleanUtr)) { "Enter a valid 12-digit UTR number" }
            val subId = PayLiteEngine.generateSecureId("sub", 8)
            val subRef = db.collection("subscriptions").document(subId)
            val utrRef = db.collection("utr_claims").document(cleanUtr)

            db.runTransaction { tx ->
                if (tx.get(utrRef).exists()) {
                    throw IllegalStateException("UTR $cleanUtr has already been used.")
                }
                tx.set(
                    utrRef,
                    mapOf(
                        "userId" to uid,
                        "targetId" to subId,
                        "kind" to "SUBSCRIPTION",
                        "amountPaise" to YEARLY_PLAN_PAISE,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.set(
                    subRef,
                    mapOf(
                        "userId" to uid,
                        "userEmail" to currentEmail().take(200),
                        "amountPaise" to YEARLY_PLAN_PAISE,
                        "utr" to cleanUtr,
                        "status" to "UNDER_REVIEW",
                        "durationDays" to YEARLY_PLAN_DAYS.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminReviewSubscription(order: SubscriptionOrder, approve: Boolean): Result<Unit> {
        requireUserId()
        val path = "subscriptions/${order.id}"
        return try {
            val subRef = db.collection("subscriptions").document(order.id)
            val userRef = db.collection("users").document(order.userId)
            val now = System.currentTimeMillis()
            val addMs = YEARLY_PLAN_DAYS * 86_400_000L

            db.runTransaction { tx ->
                tx.update(
                    subRef,
                    mapOf(
                        "status" to if (approve) "APPROVED" else "REJECTED",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                if (approve) {
                    val userSnap = tx.get(userRef)
                    val existingExpiry = userSnap.getLong("planExpiresAtEpochMs") ?: 0L
                    val base = if (existingExpiry > now) existingExpiry else now
                    tx.update(
                        userRef,
                        mapOf(
                            "planStatus" to PlanStatus.ACTIVE.name,
                            "planExpiresAtEpochMs" to (base + addMs),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }.await()
            appendAuditLog(
                if (approve) "SUB_APPROVED" else "SUB_REJECTED",
                order.id,
                "₹499 plan for ${order.userEmail} (UTR ${order.utr})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Support Tickets ---

    fun observeSupportTickets(userId: String, asAdmin: Boolean): Flow<List<SupportTicket>> = flow {
        val path = "support_tickets"
        val query = if (asAdmin) {
            db.collection("support_tickets")
        } else {
            db.collection("support_tickets").whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { qs ->
                    qs.toObjects(SupportTicket::class.java, est)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    suspend fun createSupportTicket(sessionId: String, subject: String, message: String): Result<Unit> {
        val uid = requireUserId()
        val path = "support_tickets"
        return try {
            require(subject.trim().length >= 2) { "Subject is too short" }
            require(message.trim().length >= 5) { "Please describe the issue (min 5 characters)" }
            val ticketId = PayLiteEngine.generateSecureId("tkt", 8)
            db.collection("support_tickets").document(ticketId).set(
                mapOf(
                    "userId" to uid,
                    "sessionId" to sessionId.take(128),
                    "subject" to subject.trim().take(120),
                    "message" to message.trim().take(1000),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveSupportTicket(ticketId: String): Result<Unit> {
        requireUserId()
        val path = "support_tickets/$ticketId"
        return try {
            db.collection("support_tickets").document(ticketId).update(
                mapOf(
                    "status" to "RESOLVED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            appendAuditLog("TICKET_RESOLVED", ticketId, "Resolved buyer support ticket")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Audit Logs & Funnel Events ---

    fun observeAuditLogs(asAdmin: Boolean): Flow<List<AuditLogEntry>> = flow {
        if (!asAdmin) {
            emit(emptyList())
            return@flow
        }
        val uid = requireUserId()
        val path = "audit_logs"
        emitAll(
            db.collection("audit_logs")
                .snapshots()
                .map { qs ->
                    qs.toObjects(AuditLogEntry::class.java, est)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observeFunnelEvents(asAdmin: Boolean): Flow<List<FunnelEvent>> = flow {
        if (!asAdmin) {
            emit(emptyList())
            return@flow
        }
        val uid = requireUserId()
        val path = "funnel_events"
        emitAll(
            db.collection("funnel_events")
                .snapshots()
                .map { qs -> qs.toObjects(FunnelEvent::class.java, est) }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    suspend fun recordFunnelEvent(type: FunnelEventType, mode: String) {
        val uid = auth.currentUser?.uid ?: return
        val id = PayLiteEngine.generateSecureId("evt", 8)
        try {
            db.collection("funnel_events").document(id).set(
                mapOf(
                    "userId" to uid,
                    "eventType" to type.name,
                    "mode" to mode.take(10),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "funnel_events/$id")
        }
    }

    private suspend fun appendAuditLog(action: String, targetId: String, details: String) {
        val uid = auth.currentUser?.uid ?: return
        if (!isOwnerAuth()) return
        val id = PayLiteEngine.generateSecureId("log", 8)
        try {
            db.collection("audit_logs").document(id).set(
                mapOf(
                    "actorUid" to uid,
                    "actorEmail" to currentEmail().take(200),
                    "action" to action.take(80),
                    "targetId" to targetId.take(128),
                    "details" to details.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit_logs/$id")
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val ex = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(ex, op, path)
        }
    }
}
