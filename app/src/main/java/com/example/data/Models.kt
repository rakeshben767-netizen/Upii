package com.example.data

import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

const val OWNER_EMAIL = "rakeshben35@gmail.com"
const val YEARLY_PLAN_PAISE = 49900L // ₹499.00
const val YEARLY_PLAN_DAYS = 365
const val TRIAL_DURATION_DAYS = 7
const val TRIAL_MAX_LINKS = 5
const val ACTIVE_SLOT_DURATION_MS = 5 * 60 * 1000L // 5 minutes

enum class SessionState(val label: String) {
    CREATED("Created"),
    QUEUED("Queued"),
    ACTIVE("Active"),
    PROCESSING("Processing"),
    UNDER_REVIEW("Under Review"),
    PAID("Paid"),
    COD_PLACED("COD Placed"),
    FAILED("Failed"),
    EXPIRED("Expired"),
    CANCELLED("Cancelled"),
    RECONCILED("Reconciled"),
    REFUND_NOTED("Refund Noted");

    val isTerminal: Boolean
        get() = this in setOf(PAID, FAILED, CANCELLED, RECONCILED, REFUND_NOTED)

    companion object {
        fun fromRaw(raw: String): SessionState =
            entries.firstOrNull { it.name == raw } ?: CREATED
    }
}

enum class PaymentMode {
    UPI, COD;
    companion object {
        fun fromRaw(raw: String): PaymentMode =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class LinkCreatorStatus {
    PENDING, COMPLETED, FAILED;
    companion object {
        fun fromRaw(raw: String): LinkCreatorStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class BuyerClaimState {
    NONE, UNDER_REVIEW, APPROVED, REJECTED;
    companion object {
        fun fromRaw(raw: String): BuyerClaimState =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class PlanStatus {
    TRIAL, ACTIVE, EXPIRED, NONE;
    companion object {
        fun fromRaw(raw: String): PlanStatus =
            entries.firstOrNull { it.name == raw } ?: TRIAL
    }
}

enum class FunnelEventType {
    PAGE_OPENED, UPI_TAPPED, QR_DOWNLOADED, MARKED_PAID, APPROVED, FAILED, EXPIRED;
    companion object {
        fun fromRaw(raw: String): FunnelEventType =
            entries.firstOrNull { it.name == raw } ?: PAGE_OPENED
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class BankConfig(
    val code: String,
    val displayName: String,
    val dkimDomain: String,
    val senderAddresses: List<String>,
) {
    HDFC(
        code = "HDFC",
        displayName = "HDFC Bank",
        dkimDomain = "hdfcbank.net",
        senderAddresses = listOf("alerts@hdfcbank.net", "alerts@hdfcbank.com")
    ),
    ICICI(
        code = "ICICI",
        displayName = "ICICI Bank",
        dkimDomain = "icicibank.com",
        senderAddresses = listOf("alerts@icicibank.com", "alert@icicibank.com")
    ),
    SBI(
        code = "SBI",
        displayName = "State Bank of India",
        dkimDomain = "sbi.co.in",
        senderAddresses = listOf("cbsalerts.sbi@alerts.sbi.co.in", "onlinesbi@sbi.co.in", "alerts@sbi.co.in")
    ),
    AXIS(
        code = "AXIS",
        displayName = "Axis Bank",
        dkimDomain = "axisbank.com",
        senderAddresses = listOf("alerts@axisbank.com", "alert@axisbank.com")
    ),
    KOTAK(
        code = "KOTAK",
        displayName = "Kotak Mahindra Bank",
        dkimDomain = "kotak.com",
        senderAddresses = listOf("alerts@kotak.com", "alert@kotak.com")
    );

    companion object {
        fun fromCode(code: String): BankConfig =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: HDFC
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "merchant",
    val planStatus: String = "TRIAL",
    val trialStartedAtEpochMs: Long = 0L,
    val trialLinksUsed: Long = 0L,
    val planExpiresAtEpochMs: Long = 0L,
    val upiId: String = "",
    val payeeName: String = "",
    val businessName: String = "",
    val brandColorHex: String = "#0B3B2E",
    val selectedBankCode: String = BankConfig.HDFC.code,
    val gmailConnectedEmail: String = "",
    val gmailConnectionState: String = "DISCONNECTED",
    val setupStep: Long = 1L,
    val webhookUrl: String = "",
    val apiKeyPreview: String = "",
    val webhookSecretPreview: String = "",
    val languageCode: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedPlanStatus: PlanStatus get() = PlanStatus.fromRaw(planStatus)
    val isOwner: Boolean get() = role == "owner" || email.equals(OWNER_EMAIL, ignoreCase = true)
    val parsedBank: BankConfig get() = BankConfig.fromCode(selectedBankCode)
    val isGmailConnected: Boolean get() = gmailConnectionState != "DISCONNECTED" && gmailConnectedEmail.isNotBlank()
    val hasValidUpi: Boolean get() = Regex("^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z]{2,64}$").matches(upiId.trim())
    val hasBusinessName: Boolean get() = businessName.isNotBlank() || payeeName.isNotBlank()
    val isSetupComplete: Boolean get() = hasValidUpi && hasBusinessName && isGmailConnected
    val effectiveBusinessName: String
        get() = businessName.ifBlank { payeeName.ifBlank { displayName.ifBlank { "My Business" } } }

    fun canCreateLinks(nowMs: Long): Boolean {
        if (isOwner) return true
        return when (parsedPlanStatus) {
            PlanStatus.ACTIVE -> planExpiresAtEpochMs > nowMs
            PlanStatus.TRIAL -> {
                val trialEnd = trialStartedAtEpochMs + TRIAL_DURATION_DAYS * 86_400_000L
                nowMs <= trialEnd && trialLinksUsed < TRIAL_MAX_LINKS
            }
            else -> false
        }
    }

    fun daysUntilPlanExpiry(nowMs: Long): Int? {
        if (parsedPlanStatus != PlanStatus.ACTIVE || planExpiresAtEpochMs <= 0L) return null
        return ((planExpiresAtEpochMs - nowMs) / 86_400_000L).toInt()
    }
}

@Keep
@IgnoreExtraProperties
data class MerchantSettings(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val upiId: String = "merchant@upi",
    val payeeName: String = "PayLite Store",
    val appName: String = "PayLite",
    val logoUrl: String = "",
    val brandColorHex: String = "#047857",
    val supportPhone: String = "",
    val supportEmail: String = OWNER_EMAIL,
    val whatsappNumber: String = "",
    val webhookUrl: String = "",
    val webhookSecretHint: String = "whsec_••••9a4f",
    val apiKeyHint: String = "pl_live_••••7c2b",
    val bankAlertSenders: String = "alerts@hdfcbank.net,alerts@icicibank.com,cbsalerts.sbi@alerts.sbi.co.in",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderId: String = "",
    val productTitle: String = "",
    val baseAmountPaise: Long = 0L,
    val uniquePaiseOffset: Long = 0L,
    val amountPaise: Long = 0L,
    val merchantUpiId: String = "",
    val payeeName: String = "",
    val mode: String = "UPI",
    val state: String = "CREATED",
    val queuePosition: Long = 0L,
    val utr: String = "",
    val bankAlertMatched: Boolean = false,
    val bankAlertNote: String = "",
    val autoDetected: Boolean = false,
    val dkimVerifiedDomain: String = "",
    val webhookSignaturePreview: String = "",
    val webhookPayloadPreview: String = "",
    val returnUrl: String = "",
    val receiptNumber: String = "",
    val expiresAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedState: SessionState get() = SessionState.fromRaw(state)
    val parsedMode: PaymentMode get() = PaymentMode.fromRaw(mode)
    val effectiveBaseAmountPaise: Long get() = if (baseAmountPaise > 0L) baseAmountPaise else amountPaise
}

@Keep
@IgnoreExtraProperties
data class PaymentLink(
    @DocumentId val id: String = "",
    val userId: String = "",
    val upiId: String = "",
    val payeeName: String = "",
    val amountPaise: Long = 0L,
    val note: String = "",
    val expiryEpochMs: Long = 0L,
    val creatorStatus: String = "PENDING",
    val buyerUtr: String = "",
    val buyerClaimState: String = "NONE",
    val reportedCount: Long = 0L,
    val disabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCreatorStatus: LinkCreatorStatus get() = LinkCreatorStatus.fromRaw(creatorStatus)
    val parsedClaimState: BuyerClaimState get() = BuyerClaimState.fromRaw(buyerClaimState)
    fun isExpiredAt(nowMs: Long): Boolean = expiryEpochMs > 0L && nowMs > expiryEpochMs
}

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FunnelEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventType: String = "PAGE_OPENED",
    val mode: String = "UPI",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedType: FunnelEventType get() = FunnelEventType.fromRaw(eventType)
}

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val subject: String = "",
    val message: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SubscriptionOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val amountPaise: Long = YEARLY_PLAN_PAISE,
    val utr: String = "",
    val status: String = "UNDER_REVIEW",
    val durationDays: Long = YEARLY_PLAN_DAYS.toLong(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class DemoProduct(
    val sku: String,
    val title: String,
    val subtitle: String,
    val amountPaise: Long,
    @DrawableRes val imageRes: Int,
    val badge: String,
)

val DEMO_PRODUCTS = listOf(
    DemoProduct(
        sku = "SKU-HB-01",
        title = "Merchant UPI Playbook",
        subtitle = "Step-by-step handbook on direct UPI collections, GST basics & reconciliation.",
        amountPaise = 49900L, // ₹499
        imageRes = R.drawable.prod_handbook_1798193824006,
        badge = "Digital PDF"
    ),
    DemoProduct(
        sku = "SKU-KIT-02",
        title = "Checkout Starter Kit",
        subtitle = "Reusable Kotlin & web checkout snippets, webhook verifier & QR templates.",
        amountPaise = 129900L, // ₹1,299
        imageRes = R.drawable.prod_kit_1798193823819,
        badge = "Most Popular"
    ),
    DemoProduct(
        sku = "SKU-CON-03",
        title = "1-on-1 Setup Session",
        subtitle = "45-minute live walkthrough for your store checkout, links, and bank CSV checks.",
        amountPaise = 249900L, // ₹2,499
        imageRes = R.drawable.prod_consult_1798193825896,
        badge = "Live Call"
    )
)

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
