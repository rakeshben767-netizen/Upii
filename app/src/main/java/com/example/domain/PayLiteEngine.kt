package com.example.domain

import com.example.data.BankConfig
import com.example.data.PaymentSession
import com.example.data.SessionState
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class ParsedBankAlert(
    val sender: String,
    val spfDkimPassed: Boolean,
    val dkimDomain: String = "",
    val dkimDomainMatched: Boolean = false,
    val senderAllowed: Boolean,
    val amountPaise: Long?,
    val utr: String?,
    val alertTimestampMs: Long,
    val rawExcerpt: String,
)

sealed interface AlertMatchResult {
    data class ExactMatch(val session: PaymentSession, val alert: ParsedBankAlert) : AlertMatchResult
    data class Ambiguous(val candidates: List<PaymentSession>, val alert: ParsedBankAlert, val reason: String) : AlertMatchResult
    data class Unmatched(val alert: ParsedBankAlert, val reason: String) : AlertMatchResult
}

sealed interface AutoPayOutcome {
    data class AutoPaid(
        val session: PaymentSession,
        val alert: ParsedBankAlert,
        val utr: String,
        val dkimDomain: String,
        val webhookTimestampSec: Long,
        val webhookPayload: String,
        val webhookSignature: String,
    ) : AutoPayOutcome

    data class UnderReview(
        val candidate: PaymentSession?,
        val alert: ParsedBankAlert,
        val reason: String,
    ) : AutoPayOutcome
}

data class BankCsvRow(
    val date: String,
    val utr: String,
    val amountPaise: Long,
    val description: String,
)

enum class ReconciliationStatus {
    MATCHED, AMOUNT_MISMATCH, DUPLICATE_UTR, UNMATCHED_BANK_ROW, MISSING_IN_BANK
}

data class ReconciliationItem(
    val status: ReconciliationStatus,
    val orderId: String,
    val utr: String,
    val orderAmountPaise: Long?,
    val bankAmountPaise: Long?,
    val note: String,
)

data class FunnelSummary(
    val pageOpened: Int,
    val upiTapped: Int,
    val qrDownloaded: Int,
    val markedPaid: Int,
    val approved: Int,
    val failed: Int,
    val expired: Int,
) {
    val conversionPercent: Int
        get() = if (pageOpened <= 0) 0 else ((approved * 100f) / pageOpened).toInt().coerceIn(0, 100)
    val claimRatePercent: Int
        get() = if (pageOpened <= 0) 0 else ((markedPaid * 100f) / pageOpened).toInt().coerceIn(0, 100)
}

object PayLiteEngine {

    private val UPI_REGEX = Regex("^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z]{2,64}$")
    private val UTR_REGEX = Regex("^[0-9]{12}$")
    private val RANDOM = SecureRandom()

    fun isValidUpiId(upiId: String): Boolean = UPI_REGEX.matches(upiId.trim())

    fun isValidUtr(utr: String): Boolean = UTR_REGEX.matches(utr.trim())

    fun sanitizeUpiKey(upiId: String): String =
        upiId.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "_").take(120)

    fun generateSecureId(prefix: String, randomBytes: Int = 12): String {
        val bytes = ByteArray(randomBytes)
        RANDOM.nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "${prefix}_$hex"
    }

    fun generateReceiptNumber(orderId: String): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val suffix = orderId.filter { it.isLetterOrDigit() }.takeLast(6).uppercase(Locale.US)
        return "RCP-$datePart-$suffix"
    }

    fun formatInr(paise: Long, includeDecimals: Boolean = (paise % 100L != 0L)): String {
        val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
        format.minimumFractionDigits = if (includeDecimals) 2 else 0
        format.maximumFractionDigits = 2
        return format.format(paise / 100.0)
    }

    fun formatAmountPlain(paise: Long): String {
        val rupees = paise / 100L
        val rem = kotlin.math.abs(paise % 100L)
        return "%d.%02d".format(Locale.US, rupees, rem)
    }

    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("₹", "")
        if (cleaned.isEmpty()) return null
        val match = Regex("^([0-9]+)(?:\\.([0-9]{1,2}))?$").matchEntire(cleaned) ?: return null
        val rupees = match.groupValues[1].toLongOrNull() ?: return null
        val decStr = match.groupValues[2].padEnd(2, '0')
        val paisePart = decStr.toLongOrNull() ?: 0L
        val total = rupees * 100L + paisePart
        return if (total in 100L..100_000_000L) total else null
    }

    fun buildUpiDeepLink(
        upiId: String,
        payeeName: String,
        amountPaise: Long,
        note: String,
    ): String {
        val encPa = URLEncoder.encode(upiId.trim(), StandardCharsets.UTF_8.name())
        val encPn = URLEncoder.encode(payeeName.trim().take(60), StandardCharsets.UTF_8.name())
        val am = formatAmountPlain(amountPaise)
        val encTn = URLEncoder.encode(note.trim().take(50), StandardCharsets.UTF_8.name())
        return "upi://pay?pa=$encPa&pn=$encPn&am=$am&cu=INR&tn=$encTn"
    }

    /**
     * Builds an Open / Random Amount UPI QR URI (omits `am=` parameter so the customer
     * enters any custom amount inside PhonePe, GPay, Paytm, or any UPI app).
     */
    fun buildOpenUpiQrLink(
        upiId: String,
        payeeName: String,
        note: String = "",
    ): String {
        val encPa = URLEncoder.encode(upiId.trim(), StandardCharsets.UTF_8.name())
        val encPn = URLEncoder.encode(payeeName.trim().take(60), StandardCharsets.UTF_8.name())
        val tnPart = if (note.isNotBlank()) "&tn=${URLEncoder.encode(note.trim().take(50), StandardCharsets.UTF_8.name())}" else ""
        return "upi://pay?pa=$encPa&pn=$encPn&cu=INR$tnPart"
    }

    fun formatCountdown(remainingMs: Long): String {
        val totalSec = (remainingMs.coerceAtLeast(0L) / 1000L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return "%02d:%02d".format(Locale.US, mins, secs)
    }

    /**
     * Strict PayLite payment state machine.
     * Buyer role can NEVER move any state directly to PAID, RECONCILED, or REFUND_NOTED.
     */
    fun canTransition(from: SessionState, to: SessionState, isAdmin: Boolean): Boolean {
        if (from == to) return true
        val buyerAllowed = mapOf(
            SessionState.CREATED to setOf(SessionState.QUEUED, SessionState.ACTIVE, SessionState.CANCELLED, SessionState.COD_PLACED),
            SessionState.QUEUED to setOf(SessionState.ACTIVE, SessionState.CANCELLED, SessionState.EXPIRED),
            SessionState.ACTIVE to setOf(SessionState.PROCESSING, SessionState.UNDER_REVIEW, SessionState.COD_PLACED, SessionState.EXPIRED, SessionState.CANCELLED),
            SessionState.PROCESSING to setOf(SessionState.UNDER_REVIEW, SessionState.EXPIRED, SessionState.CANCELLED),
            SessionState.EXPIRED to setOf(SessionState.UNDER_REVIEW), // "I already paid" recovery with UTR
        )
        val adminAllowed = mapOf(
            SessionState.CREATED to setOf(SessionState.ACTIVE, SessionState.QUEUED, SessionState.CANCELLED, SessionState.FAILED),
            SessionState.QUEUED to setOf(SessionState.ACTIVE, SessionState.CANCELLED, SessionState.EXPIRED),
            SessionState.ACTIVE to setOf(SessionState.UNDER_REVIEW, SessionState.PAID, SessionState.FAILED, SessionState.EXPIRED, SessionState.CANCELLED),
            SessionState.PROCESSING to setOf(SessionState.UNDER_REVIEW, SessionState.PAID, SessionState.FAILED, SessionState.EXPIRED),
            SessionState.UNDER_REVIEW to setOf(SessionState.PAID, SessionState.FAILED, SessionState.REFUND_NOTED),
            SessionState.COD_PLACED to setOf(SessionState.PAID, SessionState.FAILED, SessionState.CANCELLED, SessionState.REFUND_NOTED),
            SessionState.PAID to setOf(SessionState.RECONCILED, SessionState.REFUND_NOTED),
            SessionState.EXPIRED to setOf(SessionState.UNDER_REVIEW, SessionState.PAID, SessionState.FAILED),
            SessionState.FAILED to setOf(SessionState.UNDER_REVIEW, SessionState.PAID),
        )
        return if (isAdmin) {
            adminAllowed[from]?.contains(to) == true || buyerAllowed[from]?.contains(to) == true
        } else {
            buyerAllowed[from]?.contains(to) == true
        }
    }

    /**
     * HMAC-SHA256 webhook signature over `"$timestamp.$rawBody"` matching X-Signature spec.
     */
    fun computeWebhookSignature(timestampSec: Long, rawBody: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal("$timestampSec.$rawBody".toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyWebhookSignature(timestampSec: Long, rawBody: String, secret: String, headerHex: String): Boolean {
        val expected = computeWebhookSignature(timestampSec, rawBody, secret)
        if (expected.length != headerHex.length) return false
        var diff = 0
        for (i in expected.indices) {
            diff = diff or (expected[i].code xor headerHex[i].lowercaseChar().code)
        }
        return diff == 0
    }

    /**
     * Adds a unique 1..99 paise offset so concurrent buyers purchasing the same base price
     * each get a distinct payable INR amount (e.g. ₹499.01, ₹499.02).
     */
    fun allocateUniqueAmountPaise(baseAmountPaise: Long, existingPendingPaise: Set<Long>): Pair<Long, Long> {
        for (offset in 1L..99L) {
            val candidate = baseAmountPaise + offset
            if (!existingPendingPaise.contains(candidate)) {
                return candidate to offset
            }
        }
        // Fallback if all 99 offsets are simultaneously occupied
        val fallbackOffset = (System.currentTimeMillis() % 99L) + 1L
        return (baseAmountPaise + fallbackOffset) to fallbackOffset
    }

    /**
     * Checks whether another unexpired active UPI payment session already exists
     * for the exact same (merchantUpiId, exactAmountPaise) pair.
     */
    fun hasActiveExactAmountConflict(
        merchantUpiId: String,
        exactAmountPaise: Long,
        sessions: List<PaymentSession>,
        nowMs: Long,
    ): Boolean {
        val normUpi = merchantUpiId.trim()
        return sessions.any { s ->
            s.merchantUpiId.equals(normUpi, ignoreCase = true) &&
                s.amountPaise == exactAmountPaise &&
                s.parsedMode == com.example.data.PaymentMode.UPI &&
                s.parsedState in setOf(
                    SessionState.CREATED,
                    SessionState.ACTIVE,
                    SessionState.PROCESSING,
                    SessionState.UNDER_REVIEW
                ) &&
                s.expiresAtEpochMs > nowMs
        }
    }

    /**
     * Parses bank credit alert emails (Gmail read-only format) for amount, 12-digit UTR,
     * sender allowlist check, SPF/DKIM authentication, and optional bank-domain DKIM check.
     */
    fun parseBankCreditAlert(
        sender: String,
        body: String,
        authHeader: String,
        allowedSendersCsv: String,
        alertTimestampMs: Long = System.currentTimeMillis(),
        expectedBank: BankConfig? = null,
    ): ParsedBankAlert {
        val normSender = sender.trim().lowercase(Locale.US)
        val allowList = if (expectedBank != null) {
            expectedBank.senderAddresses.map { it.lowercase(Locale.US) }.toSet()
        } else {
            allowedSendersCsv.split(",")
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() }
                .toSet()
        }
        val senderAllowed = allowList.contains(normSender)
        val upperAuth = authHeader.uppercase(Locale.US)
        val dkimPass = upperAuth.contains("DKIM=PASS")
        val spfPass = upperAuth.contains("SPF=PASS")
        val spfDkimPassed = if (expectedBank != null) dkimPass else (spfPass && dkimPass)

        val dkimDomainMatch = Regex(
            "(?:header\\.d|header\\.i|d)=@?([a-z0-9.\\-]+)",
            RegexOption.IGNORE_CASE
        ).find(authHeader)
        val dkimDomain = dkimDomainMatch?.groupValues?.get(1)?.lowercase(Locale.US).orEmpty()
        val dkimDomainMatched = if (expectedBank != null) {
            val target = expectedBank.dkimDomain.lowercase(Locale.US)
            dkimPass && (dkimDomain == target || dkimDomain.endsWith(".$target"))
        } else {
            dkimPass
        }

        val amountMatch = Regex(
            "(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
            RegexOption.IGNORE_CASE
        ).find(body)
        val amountPaise = amountMatch?.groupValues?.get(1)?.let { parseRupeesToPaise(it) }

        val utrMatch = Regex(
            "(?:utr|ref(?:\\s*no\\.?)?|rrn|imps|upi(?:\\s*ref)?)[:\\s#-]*([0-9]{12})\\b",
            RegexOption.IGNORE_CASE
        ).find(body) ?: Regex("\\b([0-9]{12})\\b").find(body)
        val utr = utrMatch?.groupValues?.get(1)

        return ParsedBankAlert(
            sender = sender.trim(),
            spfDkimPassed = spfDkimPassed,
            dkimDomain = dkimDomain,
            dkimDomainMatched = dkimDomainMatched,
            senderAllowed = senderAllowed,
            amountPaise = amountPaise,
            utr = utr,
            alertTimestampMs = alertTimestampMs,
            rawExcerpt = body.trim().take(180)
        )
    }

    fun matchBankAlertToSessions(
        alert: ParsedBankAlert,
        sessions: List<PaymentSession>,
        usedUtrs: Set<String>,
        windowMs: Long = 30 * 60 * 1000L, // 30-min match window
    ): AlertMatchResult {
        if (!alert.senderAllowed) return AlertMatchResult.Unmatched(alert, "Sender is not on allowlist")
        if (!alert.spfDkimPassed) return AlertMatchResult.Unmatched(alert, "SPF/DKIM verification did not pass")
        if (alert.amountPaise == null) return AlertMatchResult.Unmatched(alert, "Could not parse INR amount")
        if (alert.utr == null || !isValidUtr(alert.utr)) return AlertMatchResult.Unmatched(alert, "No valid 12-digit UTR found")
        if (usedUtrs.contains(alert.utr)) return AlertMatchResult.Unmatched(alert, "UTR ${alert.utr} already used")

        val eligible = sessions.filter { session ->
            val createdMs = session.createdAt?.toDate()?.time ?: (session.expiresAtEpochMs - 300_000L)
            val inWindow = kotlin.math.abs(alert.alertTimestampMs - createdMs) <= windowMs
            session.amountPaise == alert.amountPaise &&
                session.parsedMode == com.example.data.PaymentMode.UPI &&
                session.parsedState in setOf(SessionState.ACTIVE, SessionState.PROCESSING, SessionState.UNDER_REVIEW, SessionState.EXPIRED) &&
                inWindow
        }

        return when (eligible.size) {
            1 -> AlertMatchResult.ExactMatch(eligible.first(), alert)
            0 -> AlertMatchResult.Unmatched(alert, "No open session matches exact amount ${formatInr(alert.amountPaise)} within time window")
            else -> AlertMatchResult.Ambiguous(eligible, alert, "${eligible.size} open sessions share the same amount — manual check required")
        }
    }

    /**
     * Strict AUTO-PAID evaluator.
     * Marks PAID automatically ONLY when:
     * 1) Sender matches the chosen bank's allowlist
     * 2) DKIM passed specifically for the chosen bank's domain
     * 3) Valid 12-digit UTR is unused
     * 4) Exact amount (including unique paise) matches EXACTLY ONE pending session
     * 5) Alert arrived inside the valid payment window
     * Otherwise routes safely to UnderReview with a clear reason.
     */
    fun evaluateAutoPayment(
        alert: ParsedBankAlert,
        bank: BankConfig,
        pendingSessions: List<PaymentSession>,
        usedUtrs: Set<String>,
        webhookSecret: String,
        windowMs: Long = 10 * 60 * 1000L, // 10-min auto-PAID window
    ): AutoPayOutcome {
        if (!alert.senderAllowed) {
            return AutoPayOutcome.UnderReview(
                null, alert, "Blocked: sender ${alert.sender} is not in ${bank.displayName} allowlist"
            )
        }
        if (!alert.dkimDomainMatched) {
            return AutoPayOutcome.UnderReview(
                null, alert, "Blocked: DKIM did not pass for ${bank.dkimDomain} (got '${alert.dkimDomain.ifBlank { "none" }}')"
            )
        }
        if (alert.amountPaise == null) {
            return AutoPayOutcome.UnderReview(null, alert, "Could not parse credited INR amount from email")
        }
        val utr = alert.utr
        if (utr == null || !isValidUtr(utr)) {
            return AutoPayOutcome.UnderReview(null, alert, "No valid 12-digit UTR found in bank alert")
        }
        if (usedUtrs.contains(utr)) {
            return AutoPayOutcome.UnderReview(
                pendingSessions.firstOrNull { it.utr == utr },
                alert,
                "Duplicate alert: UTR $utr has already been used"
            )
        }

        val amountMatches = pendingSessions.filter {
            it.parsedMode == com.example.data.PaymentMode.UPI &&
                it.parsedState in setOf(SessionState.CREATED, SessionState.ACTIVE, SessionState.PROCESSING, SessionState.UNDER_REVIEW) &&
                it.amountPaise == alert.amountPaise
        }
        if (amountMatches.isEmpty()) {
            return AutoPayOutcome.UnderReview(
                null, alert, "Amount mismatch: no pending payment for exact ${formatInr(alert.amountPaise, true)}"
            )
        }
        if (amountMatches.size > 1) {
            return AutoPayOutcome.UnderReview(
                null, alert, "Ambiguous match: ${amountMatches.size} pending payments share ${formatInr(alert.amountPaise, true)}"
            )
        }

        val candidate = amountMatches.first()
        val createdMs = candidate.createdAt?.toDate()?.time ?: (candidate.expiresAtEpochMs - 300_000L)
        val deltaMs = alert.alertTimestampMs - createdMs
        if (deltaMs < -60_000L || deltaMs > windowMs) {
            return AutoPayOutcome.UnderReview(
                candidate, alert, "Late alert: email arrived outside the allowed ${windowMs / 60_000L}-min window"
            )
        }

        val tsSec = alert.alertTimestampMs / 1000L
        val payload = """{"event":"PAID","orderId":"${candidate.orderId}","amountPaise":${candidate.amountPaise},"baseAmountPaise":${candidate.effectiveBaseAmountPaise},"utr":"$utr","dkimDomain":"${bank.dkimDomain}"}"""
        val signature = computeWebhookSignature(tsSec, payload, webhookSecret)
        return AutoPayOutcome.AutoPaid(
            session = candidate,
            alert = alert,
            utr = utr,
            dkimDomain = bank.dkimDomain,
            webhookTimestampSec = tsSec,
            webhookPayload = payload,
            webhookSignature = signature,
        )
    }

    /**
     * Parses bank statement CSV rows (`date,utr,amount,description`) and reconciles against orders.
     */
    fun parseBankStatementCsv(csvText: String): List<BankCsvRow> {
        val lines = csvText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val rows = mutableListOf<BankCsvRow>()
        for ((index, line) in lines.withIndex()) {
            if (index == 0 && (line.lowercase(Locale.US).contains("utr") || line.lowercase(Locale.US).contains("amount"))) {
                continue
            }
            val cols = line.split(",").map { it.trim().removeSurrounding("\"") }
            if (cols.size < 3) continue
            val date = cols[0]
            val utr = cols[1].filter { it.isDigit() }
            val paise = parseRupeesToPaise(cols[2]) ?: continue
            val desc = cols.getOrNull(3) ?: ""
            if (isValidUtr(utr)) {
                rows.add(BankCsvRow(date, utr, paise, desc))
            }
        }
        return rows
    }

    fun reconcileStatement(
        rows: List<BankCsvRow>,
        sessions: List<PaymentSession>,
    ): List<ReconciliationItem> {
        val results = mutableListOf<ReconciliationItem>()
        val seenBankUtrs = mutableSetOf<String>()
        val matchedSessionIds = mutableSetOf<String>()
        val byUtr = sessions.filter { it.utr.isNotBlank() }.groupBy { it.utr.trim() }

        for (row in rows) {
            if (!seenBankUtrs.add(row.utr)) {
                results.add(
                    ReconciliationItem(
                        ReconciliationStatus.DUPLICATE_UTR, "-", row.utr, null, row.amountPaise,
                        "Duplicate UTR row in bank CSV (${row.date})"
                    )
                )
                continue
            }
            val matching = byUtr[row.utr].orEmpty()
            if (matching.isEmpty()) {
                results.add(
                    ReconciliationItem(
                        ReconciliationStatus.UNMATCHED_BANK_ROW, "-", row.utr, null, row.amountPaise,
                        "Credit found in bank (${row.description.ifBlank { row.date }}) with no matching order"
                    )
                )
            } else {
                val order = matching.first()
                matchedSessionIds.add(order.id)
                if (order.amountPaise == row.amountPaise) {
                    results.add(
                        ReconciliationItem(
                            ReconciliationStatus.MATCHED, order.orderId, row.utr,
                            order.amountPaise, row.amountPaise,
                            "Exact UTR & amount match — ready to mark RECONCILED"
                        )
                    )
                } else {
                    results.add(
                        ReconciliationItem(
                            ReconciliationStatus.AMOUNT_MISMATCH, order.orderId, row.utr,
                            order.amountPaise, row.amountPaise,
                            "Order ${formatInr(order.amountPaise)} vs bank ${formatInr(row.amountPaise)}"
                        )
                    )
                }
            }
        }

        for (session in sessions) {
            if (session.parsedState in setOf(SessionState.PAID, SessionState.UNDER_REVIEW) &&
                !matchedSessionIds.contains(session.id)
            ) {
                results.add(
                    ReconciliationItem(
                        ReconciliationStatus.MISSING_IN_BANK, session.orderId, session.utr.ifBlank { "-" },
                        session.amountPaise, null, "Not found in uploaded bank CSV"
                    )
                )
            }
        }
        return results
    }

    fun exportOrdersToCsv(sessions: List<PaymentSession>): String {
        val sb = StringBuilder()
        sb.appendLine("OrderID,Product,Mode,AmountINR,State,UTR,BankAlertMatched,ReceiptNo,CreatedAt")
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        for (s in sessions) {
            val safeProd = "\"${s.productTitle.replace("\"", "\"\"")}\""
            val ts = s.createdAt?.toDate()?.let { sdf.format(it) } ?: ""
            sb.appendLine(
                "${s.orderId},$safeProd,${s.mode},${formatAmountPlain(s.amountPaise)},${s.state},${s.utr},${s.bankAlertMatched},${s.receiptNumber},$ts"
            )
        }
        return sb.toString()
    }

    fun buildEmbedIframeSnippet(linkId: String): String {
        return """<iframe src="https://paylite.app/embed/$linkId" width="360" height="520" style="border:0;border-radius:16px" allow="payment" sandbox="allow-scripts allow-top-navigation-by-user-activation allow-forms allow-same-origin" title="PayLite UPI Widget"></iframe>"""
    }

    fun buildPayJsSnippet(amountPaise: Long, orderToken: String): String {
        return """<script src="https://paylite.app/pay.js"></script>
<button data-pay-amount="$amountPaise" data-order-token="$orderToken">
  Pay ${formatInr(amountPaise)}
</button>"""
    }

    fun buildGatewayPayJsSnippet(
        businessName: String,
        apiKeyHint: String,
        amountPaise: Long,
        orderToken: String,
    ): String {
        val safeName = businessName.ifBlank { "My Store" }.replace("\"", "'")
        return """<!-- Replace host with your deployed PayLite server URL -->
<script src="https://YOUR-PAYLITE-SERVER/pay.js"
  data-key="$apiKeyHint"
  data-business="$safeName">
</script>
<button data-pay-amount="$amountPaise" data-order-token="$orderToken">
  Pay ${formatInr(amountPaise)}
</button>"""
    }

    fun buildAndroidAppSnippet(
        upiUri: String,
        businessName: String,
        apiKeyHint: String,
    ): String {
        val safeName = businessName.ifBlank { "My App" }.replace("\"", "'")
        return """// Android (Kotlin) — Direct UPI Payment for $safeName
// API Key (keep on backend server only): $apiKeyHint
val upiUri = android.net.Uri.parse("$upiUri")
val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, upiUri)
val chooser = android.content.Intent.createChooser(intent, "Pay with UPI")
try {
    context.startActivity(chooser)
} catch (e: android.content.ActivityNotFoundException) {
    // Fallback: show Copy UPI ID & QR code
}
// IMPORTANT: Never mark PAID on client button tap alone.
// Verify bank credit / signed webhook on your server."""
    }

    fun buildDynamicAndroidAppSnippet(
        upiId: String,
        businessName: String,
        apiKeyHint: String,
        samplePricesRupees: List<Int> = listOf(250, 376, 600, 449, 299),
    ): String {
        val safeName = businessName.ifBlank { "My App" }.replace("\"", "'")
        val calls = samplePricesRupees.take(5).joinToString("\n") { p ->
            """// Product ₹$p -> launchPayLiteUpi(context, ${p}00L, "ORD-$p", "Item ₹$p")"""
        }
        return """// Android (Kotlin) — Dynamic Multi-Price UPI Launcher ($safeName)
// Works for ANY product price (250, 376, 600, 449, 299, or any amount!)
// Keep API key ($apiKeyHint) on your backend server ONLY.
fun launchPayLiteUpi(
    context: android.content.Context,
    amountPaise: Long,
    orderId: String,
    note: String
) {
    val am = "%.2f".format(java.util.Locale.US, amountPaise / 100.0)
    val pn = java.net.URLEncoder.encode("$safeName", "UTF-8")
    val pa = java.net.URLEncoder.encode("${upiId.trim()}", "UTF-8")
    val tn = java.net.URLEncoder.encode("${'$'}orderId ${'$'}note".trim(), "UTF-8")
    val uri = android.net.Uri.parse("upi://pay?pa=${'$'}pa&pn=${'$'}pn&am=${'$'}am&cu=INR&tn=${'$'}tn")
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
    try {
        context.startActivity(android.content.Intent.createChooser(intent, "Pay with UPI"))
    } catch (_: android.content.ActivityNotFoundException) {
        // Fallback: show QR code & Copy UPI ID
    }
}
$calls"""
    }

    fun buildDynamicMultiPricePayJsSnippet(
        businessName: String,
        apiKeyHint: String,
        samplePricesRupees: List<Int> = listOf(250, 376, 600, 449, 299),
    ): String {
        val safeName = businessName.ifBlank { "My Website" }.replace("\"", "'")
        val buttons = samplePricesRupees.joinToString("\n") { p ->
            """<button class="paylite-btn" data-amount-paise="${p}00" data-order-id="ORD-$p">Buy ₹$p</button>"""
        }
        return """<!-- Dynamic Multi-Price Website Checkout ($safeName) -->
<!-- One script handles ANY number of product prices automatically! -->
<script src="https://YOUR-PAYLITE-SERVER/pay.js"
  data-key="$apiKeyHint"
  data-business="$safeName">
</script>

$buttons

<script>
  document.querySelectorAll('.paylite-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      // Backend should create & return the locked orderToken for security
      PayLite.open({
        amountPaise: Number(btn.dataset.amountPaise),
        orderId: btn.dataset.orderId
      });
    });
  });
</script>"""
    }

    fun buildDynamicMultiPriceIframeSnippet(
        samplePricesRupees: List<Int> = listOf(250, 376, 600, 449, 299),
    ): String {
        val first = samplePricesRupees.firstOrNull() ?: 250
        return """<!-- Replace amountPaise dynamically for each product (${samplePricesRupees.joinToString(", ") { "₹$it" }}) -->
<iframe
  src="https://YOUR-PAYLITE-SERVER/embed?amountPaise=${first}00&orderId=ORD-$first"
  width="360" height="520"
  style="border:0;border-radius:18px"
  allow="payment"
  title="PayLite Dynamic Checkout">
</iframe>"""
    }

    fun buildWebsiteApiCurlSnippet(
        amountPaise: Long,
        orderId: String,
        webhookUrl: String,
        apiKeyHint: String,
    ): String {
        val hook = webhookUrl.ifBlank { "https://your-site.com/api/paylite-webhook" }
        return """# Run on your BACKEND server only (never expose secret key in browser)
curl -X POST https://YOUR-PAYLITE-SERVER/api/v1/orders \
  -H "Authorization: Bearer $apiKeyHint" \
  -H "Content-Type: application/json" \
  -d '{
    "orderId": "$orderId",
    "amountPaise": $amountPaise,
    "webhookUrl": "$hook"
  }'"""
    }

    fun buildWebhookVerifySnippet(webhookSecretHint: String): String {
        return """// Node.js — Verify X-PayLite-Signature (HMAC-SHA256)
import crypto from "crypto";
const raw = "${'$'}{timestamp}.${'$'}{rawBody}";
const expected = crypto
  .createHmac("sha256", process.env.PAYLITE_WEBHOOK_SECRET) // $webhookSecretHint
  .update(raw)
  .digest("hex");
const valid = crypto.timingSafeEqual(
  Buffer.from(expected),
  Buffer.from(signatureHeader)
);"""
    }

    fun buildReceiptText(
        session: PaymentSession,
        appName: String,
    ): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale("en", "IN"))
        val dateStr = (session.updatedAt ?: session.createdAt)?.toDate()?.let { sdf.format(it) } ?: sdf.format(Date())
        return buildString {
            appendLine("=== $appName Receipt ===")
            appendLine("Receipt No: ${session.receiptNumber.ifBlank { generateReceiptNumber(session.orderId) }}")
            appendLine("Order ID:   ${session.orderId}")
            appendLine("Item:       ${session.productTitle}")
            appendLine("Amount:     ${formatInr(session.amountPaise)}")
            appendLine("Mode:       ${session.mode}")
            appendLine("Status:     ${session.parsedState.label}")
            if (session.utr.isNotBlank()) appendLine("UTR:        ${session.utr}")
            appendLine("Payee:      ${session.payeeName} (${session.merchantUpiId})")
            appendLine("Date:       $dateStr")
            appendLine("Note:       Confirmed by seller (not bank-verified)")
        }
    }
}
