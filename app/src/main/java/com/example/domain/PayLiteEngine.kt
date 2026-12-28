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

    const val MAX_AMOUNT_RUPEES = 1_000_000_000L
    const val MAX_AMOUNT_PAISE = 100_000_000_000L
    const val UPI_BANK_LIMIT_PAISE = 10_000_000L // Typical NPCI/bank single UPI transfer cap (₹1,00,000)

    private val UPI_REGEX = Regex("^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z]{2,64}$")
    private val UTR_REGEX = Regex("^[0-9]{12}$")
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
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
        if (rupees > MAX_AMOUNT_RUPEES) return null
        val decStr = match.groupValues[2].padEnd(2, '0')
        val paisePart = decStr.toLongOrNull() ?: 0L
        if (rupees == MAX_AMOUNT_RUPEES && paisePart > 0L) return null
        val total = rupees * 100L + paisePart
        return if (total in 100L..MAX_AMOUNT_PAISE) total else null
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

    private fun escapeJsString(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("'", "\\'")
            .replace("\n", " ")
            .replace("\r", " ")
            .replace("<", "\\u003c")
            .replace(">", "\\u003e")

    /**
     * Generates a 100% standalone, Zero-API, cosmic neon PayLite HTML/JS checkout modal snippet.
     * - NO API key, NO external server URL, NO backend required (fixes "Payment system load nahi hua").
     * - Accepts ANY dynamic price from ₹1 to ₹1,00,00,00,000 (1 Billion).
     * - Auto-binds buttons with data-paylite-amount / data-amount-paise / data-price / .paylite-btn
     *   AND buttons labeled "Buy ₹473" / "Pay ₹694" so multi-product stores (Netlify/HTML/WordPress)
     *   work instantly with a single paste before </body>.
     * - Renders a crisp pure-JS QR code inline (zero external QR API calls!) with NO UPI ID shown
     *   under the QR, plus GPay/PhonePe/Paytm, Any UPI App, 5-min timer, and "I Have Paid".
     */
    fun buildZeroApiRazorpayWebsiteSnippet(
        upiId: String,
        businessName: String,
        brandColorHex: String = "#3B82F6",
        samplePricesRupees: List<Long> = listOf(250L, 473L, 600L, 449L, 299L),
    ): String {
        val safeUpi = escapeJsString(upiId.trim().ifBlank { "yourstore@okaxis" })
        val safeName = escapeJsString(businessName.trim().ifBlank { "My Store" })
        val safeColor = brandColorHex.trim().takeIf { HEX_COLOR_REGEX.matches(it) } ?: "#3B82F6"
        val sampleBtns = samplePricesRupees.take(5).joinToString(" • ") { "₹$it" }
        return """<!-- PayLite Cosmic Neon UPI Checkout (Zero API • Zero Server Needed) -->
<!-- Paste ONCE before </body> on Netlify, HTML, WordPress, Shopify, or React. -->
<!-- Works for ANY price ₹1 to ₹1,00,00,00,000 ($sampleBtns, etc.) automatically! -->
<script>
(function () {
  var CFG = {
    upiId: "$safeUpi",
    name: "$safeName",
    color: "$safeColor",
    maxRupees: 1000000000
  };
  var timerId = null;

  function fmtInrParts(n) {
    var whole = Math.floor(n);
    var dec = Math.round((n - whole) * 100);
    if (dec === 100) { whole += 1; dec = 0; }
    return {
      whole: "₹" + whole.toLocaleString("en-IN"),
      dec: "." + String(dec).padStart(2, "0")
    };
  }
  function fmtInr(n) {
    var hasDec = Math.round(n * 100) % 100 !== 0;
    return "₹" + n.toLocaleString("en-IN", { minimumFractionDigits: hasDec ? 2 : 0, maximumFractionDigits: 2 });
  }
  function parseAmt(v) {
    if (v === undefined || v === null) return null;
    var s = String(v).replace(/[₹,\s]/g, "");
    var m = s.match(/([0-9]+(?:\.[0-9]{1,2})?)/);
    if (!m) return null;
    var num = parseFloat(m[1]);
    if (!isFinite(num) || num < 1 || num > CFG.maxRupees) return null;
    return Math.round(num * 100) / 100;
  }
  function esc(s) {
    return String(s || "").replace(/[&<>"']/g, function (c) {
      return ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c];
    });
  }
  function buildUpi(amt, note) {
    var am = amt.toFixed(2);
    return "upi://pay?pa=" + encodeURIComponent(CFG.upiId) +
      "&pn=" + encodeURIComponent(CFG.name.slice(0, 60)) +
      "&am=" + encodeURIComponent(am) +
      "&cu=INR&tn=" + encodeURIComponent(String(note || "Order").slice(0, 50)).replace(/'/g, "%27");
  }

  // Compact pure-JS QR SVG generator (Byte mode, EC Level L, Versions 1-10, Zero API calls)
  var GF_EXP = new Array(512), GF_LOG = new Array(256);
  (function () {
    var x = 1;
    for (var i = 0; i < 255; i++) { GF_EXP[i] = x; GF_LOG[x] = i; x <<= 1; if (x & 256) x ^= 0x11d; }
    for (var j = 255; j < 512; j++) GF_EXP[j] = GF_EXP[j - 255];
  })();
  function gfMul(a, b) { return (a && b) ? GF_EXP[GF_LOG[a] + GF_LOG[b]] : 0; }
  function rsGen(deg) {
    var g = [1];
    for (var i = 0; i < deg; i++) {
      var n = new Array(g.length + 1).fill(0);
      for (var j = 0; j < g.length; j++) { n[j] ^= g[j]; n[j + 1] ^= gfMul(g[j], GF_EXP[i]); }
      g = n;
    }
    return g;
  }
  function rsEc(data, ecLen) {
    var g = rsGen(ecLen), r = new Array(ecLen).fill(0);
    for (var i = 0; i < data.length; i++) {
      var f = data[i] ^ r.shift(); r.push(0);
      if (f) for (var j = 0; j < ecLen; j++) r[j] ^= gfMul(g[j + 1], f);
    }
    return r;
  }
  var QSPEC = [
    [1,19,7,1,19,0,0,[],0],[2,34,10,1,34,0,0,[6,18],0],[3,55,15,1,55,0,0,[6,22],0],
    [4,80,20,1,80,0,0,[6,26],0],[5,108,26,1,108,0,0,[6,30],0],
    [6,136,18,2,68,0,0,[6,34],0],[7,156,20,2,78,0,0,[6,22,38],0x07C94],
    [8,194,24,2,97,0,0,[6,24,42],0x085BC],[9,232,30,2,116,0,0,[6,26,46],0x09A99],
    [10,274,18,2,68,2,69,[6,28,50],0x0A4D3]
  ];
  function makeQrSvg(text, fg) {
    try {
      var bytes = unescape(encodeURIComponent(text)).split("").map(function (c) { return c.charCodeAt(0); });
      var sp = null;
      for (var s = 0; s < QSPEC.length; s++) {
        var hdr = QSPEC[s][0] >= 10 ? 16 : 8;
        if ((4 + hdr + bytes.length * 8) <= QSPEC[s][1] * 8) { sp = QSPEC[s]; break; }
      }
      if (!sp) return "";
      var v = sp[0], sz = 17 + v * 4, bits = [];
      function pushBits(val, len) { for (var i = len - 1; i >= 0; i--) bits.push((val >> i) & 1); }
      pushBits(4, 4); pushBits(bytes.length, v >= 10 ? 16 : 8);
      bytes.forEach(function (b) { pushBits(b, 8); });
      var maxBits = sp[1] * 8;
      pushBits(0, Math.min(4, maxBits - bits.length));
      while (bits.length % 8) bits.push(0);
      var data = [];
      for (var i = 0; i < bits.length; i += 8) {
        var by = 0; for (var k = 0; k < 8; k++) by = (by << 1) | bits[i + k]; data.push(by);
      }
      var pad = [0xEC, 0x11], pi = 0;
      while (data.length < sp[1]) { data.push(pad[pi++ % 2]); }
      var blocks = [], ecs = [], off = 0;
      for (var b1 = 0; b1 < sp[3]; b1++) { var bl = data.slice(off, off + sp[4]); off += sp[4]; blocks.push(bl); ecs.push(rsEc(bl, sp[2])); }
      for (var b2 = 0; b2 < sp[5]; b2++) { var bl2 = data.slice(off, off + sp[6]); off += sp[6]; blocks.push(bl2); ecs.push(rsEc(bl2, sp[2])); }
      var stream = [];
      var maxBl = Math.max(sp[4], sp[6]);
      for (var ci = 0; ci < maxBl; ci++) blocks.forEach(function (bl) { if (ci < bl.length) stream.push(bl[ci]); });
      for (var ei = 0; ei < sp[2]; ei++) ecs.forEach(function (ec) { stream.push(ec[ei]); });
      var m = [], rs = [];
      for (var r = 0; r < sz; r++) { m.push(new Array(sz).fill(0)); rs.push(new Array(sz).fill(false)); }
      function setF(r, c, val) { if (r >= 0 && r < sz && c >= 0 && c < sz) { m[r][c] = val ? 1 : 0; rs[r][c] = true; } }
      function finder(tr, tc) {
        for (var dr = -1; dr <= 7; dr++) for (var dc = -1; dc <= 7; dc++) {
          var on = (dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6) && (dr === 0 || dr === 6 || dc === 0 || dc === 6 || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
          setF(tr + dr, tc + dc, on);
        }
      }
      finder(0, 0); finder(0, sz - 7); finder(sz - 7, 0);
      for (var t = 8; t < sz - 8; t++) { setF(6, t, t % 2 === 0); setF(t, 6, t % 2 === 0); }
      var ac = sp[7];
      for (var a = 0; a < ac.length; a++) for (var b = 0; b < ac.length; b++) {
        var ar = ac[a], acp = ac[b];
        if (rs[ar][acp]) continue;
        for (var dr = -2; dr <= 2; dr++) for (var dc = -2; dc <= 2; dc++) {
          setF(ar + dr, acp + dc, Math.max(Math.abs(dr), Math.abs(dc)) !== 1);
        }
      }
      setF(sz - 8, 8, 1);
      for (var fi = 0; fi < 9; fi++) { if (fi !== 6) { rs[8][fi] = true; rs[fi][8] = true; } }
      for (var fj = 0; fj < 8; fj++) { rs[8][sz - 1 - fj] = true; if (fj < 7) rs[sz - 1 - fj][8] = true; }
      if (sp[8]) {
        for (var vi = 0; vi < 18; vi++) {
          var vb = (sp[8] >> vi) & 1, vr = Math.floor(vi / 3), vc = vi % 3;
          setF(vr, sz - 11 + vc, vb); setF(sz - 11 + vc, vr, vb);
        }
      }
      var sBits = [];
      stream.forEach(function (by) { for (var k = 7; k >= 0; k--) sBits.push((by >> k) & 1); });
      var bi = 0, up = true;
      for (var col = sz - 1; col > 0; col -= 2) {
        if (col === 6) col--;
        for (var step = 0; step < sz; step++) {
          var row = up ? (sz - 1 - step) : step;
          for (var dx = 0; dx < 2; dx++) {
            var cc = col - dx;
            if (!rs[row][cc]) {
              var bit = bi < sBits.length ? sBits[bi++] : 0;
              m[row][cc] = ((row + cc) % 2 === 0) ? (bit ^ 1) : bit;
            }
          }
        }
        up = !up;
      }
      var fmt = 0x77C4;
      for (var k2 = 0; k2 < 15; k2++) {
        var fb = (fmt >> k2) & 1;
        if (k2 < 6) m[k2][8] = fb; else if (k2 < 8) m[k2 + 1][8] = fb; else m[sz - 15 + k2][8] = fb;
        if (k2 < 8) m[8][sz - k2 - 1] = fb; else if (k2 < 9) m[8][15 - k2] = fb; else m[8][14 - k2] = fb;
      }
      var q = 2, vbSz = sz + q * 2, d = "";
      for (var rr = 0; rr < sz; rr++) for (var cc2 = 0; cc2 < sz; cc2++) {
        if (m[rr][cc2]) d += "M" + (cc2 + q) + "," + (rr + q) + "h1v1h-1z";
      }
      return '<svg viewBox="0 0 ' + vbSz + ' ' + vbSz + '" width="196" height="196" shape-rendering="crispEdges"><rect width="' + vbSz + '" height="' + vbSz + '" fill="#fff"/><path d="' + d + '" fill="' + esc(fg) + '"/></svg>';
    } catch (_) { return ""; }
  }

  function close() {
    if (timerId) { clearInterval(timerId); timerId = null; }
    var el = document.getElementById("paylite-cosmic-overlay");
    if (el) el.remove();
  }

  var ICO_BOLT = '<svg width="15" height="15" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M13 2L4 14h6l-1 8 9-12h-6l1-8z"/></svg>';
  var ICO_SHIELD = '<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" aria-hidden="true"><path d="M12 3l7 3v5c0 4.5-3 8.2-7 10-4-1.8-7-5.5-7-10V6l7-3z"/></svg>';
  var ICO_CLOCK = '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2" stroke-linecap="round"/></svg>';
  var ICO_COPY = '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15H4a2 2 0 01-2-2V4a2 2 0 012-2h9a2 2 0 012 2v1"/></svg>';
  var ICO_LOCK = '<svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M17 10h-1V7a4 4 0 00-8 0v3H7a2 2 0 00-2 2v8a2 2 0 002 2h10a2 2 0 002-2v-8a2 2 0 00-2-2zm-7-3a2 2 0 014 0v3h-4V7z"/></svg>';
  var ICO_LOCK_OUT = '<svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V7a4 4 0 018 0v4"/></svg>';
  var ICO_HEART = '<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M20.8 4.6a5.5 5.5 0 00-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 00-7.8 7.8l1 1.1L12 21l7.8-7.5 1-1.1a5.5 5.5 0 000-7.8z"/></svg>';
  var ICO_BOLT_OUT = '<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" aria-hidden="true"><path d="M13 2L4 14h6l-1 8 9-12h-6l1-8z"/></svg>';
  var ICO_LEFT = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M15 18l-6-6 6-6"/></svg>';
  var ICO_RIGHT = '<svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 18l6-6-6-6"/></svg>';
  var ICO_ARROW = '<svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12h14M13 6l6 6-6 6"/></svg>';

  var AURORA_SVG =
    '<svg viewBox="0 0 400 860" preserveAspectRatio="none" style="position:absolute;inset:0;width:100%;height:100%;pointer-events:none;z-index:0;">' +
      '<defs>' +
        '<linearGradient id="plW1" x1="0" y1="0" x2="1" y2="0"><stop offset="0%" stop-color="#22D3EE" stop-opacity="0.22"/><stop offset="50%" stop-color="#8B5CF6" stop-opacity="0.44"/><stop offset="100%" stop-color="#C026D3" stop-opacity="0.18"/></linearGradient>' +
        '<linearGradient id="plW1s" x1="0" y1="0" x2="1" y2="0"><stop offset="0%" stop-color="#22D3EE" stop-opacity="0.52"/><stop offset="50%" stop-color="#FFFFFF" stop-opacity="0.28"/><stop offset="100%" stop-color="#8B5CF6" stop-opacity="0.52"/></linearGradient>' +
        '<linearGradient id="plW2" x1="0" y1="0" x2="1" y2="0"><stop offset="0%" stop-color="#3B82F6" stop-opacity="0.18"/><stop offset="50%" stop-color="#22D3EE" stop-opacity="0.32"/><stop offset="100%" stop-color="#8B5CF6" stop-opacity="0.22"/></linearGradient>' +
      '</defs>' +
      '<path d="M0 165 C128 70,260 240,400 146" fill="none" stroke="url(#plW1)" stroke-width="22" stroke-linecap="round"/>' +
      '<path d="M0 165 C128 70,260 240,400 146" fill="none" stroke="url(#plW1s)" stroke-width="2.2" stroke-linecap="round"/>' +
      '<path d="M0 480 C100 405,288 566,400 448" fill="none" stroke="url(#plW2)" stroke-width="18" stroke-linecap="round"/>' +
      '<circle cx="32" cy="78" r="1.4" fill="#fff" opacity="0.5"/><circle cx="364" cy="68" r="1.2" fill="#fff" opacity="0.45"/>' +
      '<circle cx="56" cy="268" r="1.1" fill="#fff" opacity="0.45"/><circle cx="356" cy="300" r="1.5" fill="#fff" opacity="0.5"/>' +
      '<circle cx="24" cy="446" r="1.2" fill="#fff" opacity="0.42"/><circle cx="376" cy="500" r="1.3" fill="#fff" opacity="0.45"/>' +
      '<circle cx="48" cy="654" r="1.3" fill="#fff" opacity="0.4"/><circle cx="344" cy="765" r="1.1" fill="#fff" opacity="0.4"/>' +
    '</svg>';

  var QR_CORNERS =
    '<svg viewBox="0 0 218 218" style="position:absolute;inset:-9px;width:calc(100% + 18px);height:calc(100% + 18px);pointer-events:none;">' +
      '<path d="M2 20V12A10 10 0 0112 2h8" fill="none" stroke="#22D3EE" stroke-width="3.2" stroke-linecap="round"/>' +
      '<path d="M198 2h8a10 10 0 0110 10v8" fill="none" stroke="#3B82F6" stroke-width="3.2" stroke-linecap="round"/>' +
      '<path d="M2 198v8a10 10 0 0010 10h8" fill="none" stroke="#3B82F6" stroke-width="3.2" stroke-linecap="round"/>' +
      '<path d="M216 198v8a10 10 0 01-10 10h-8" fill="none" stroke="#8B5CF6" stroke-width="3.2" stroke-linecap="round"/>' +
    '</svg>';

  function open(opts) {
    opts = opts || {};
    var amt = opts.amountPaise ? parseAmt(Number(opts.amountPaise) / 100) : parseAmt(opts.amount);
    if (!amt) { alert("Enter a valid amount between ₹1 and ₹1,00,00,00,000."); return; }
    close();
    var title = String(opts.title || opts.description || "BILL PAYMENT").slice(0, 60);
    var orderId = String(opts.orderId || ("PL-" + Date.now().toString().slice(-6)));
    var upiUri = buildUpi(amt, orderId + " " + title);
    var qrSvg = makeQrSvg(upiUri, "#0A0F2E");
    var parts = fmtInrParts(amt);
    var initials = CFG.name.split(/\s+/).filter(Boolean).slice(0, 2).map(function (w) { return w[0].toUpperCase(); }).join("") || "PL";
    var highNote = amt > 100000 ? '<div style="background:rgba(120,53,15,.45);border:1px solid rgba(253,230,138,.4);color:#FDE68A;font-size:11px;padding:7px 10px;border-radius:10px;margin-top:8px;text-align:center;">Note: Bank/NPCI UPI apps usually limit a single transfer to ₹1,00,000.</div>' : "";

    var overlay = document.createElement("div");
    overlay.id = "paylite-cosmic-overlay";
    overlay.style.cssText = "position:fixed;inset:0;z-index:2147483647;background:rgba(2,4,14,.86);backdrop-filter:blur(8px);display:flex;align-items:center;justify-content:center;padding:8px;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;";
    overlay.innerHTML =
      '<div style="position:relative;overflow:hidden;width:100%;max-width:410px;max-height:96vh;border-radius:28px;border:1px solid rgba(165,180,252,.28);box-shadow:0 24px 70px rgba(0,0,0,.72),0 0 42px rgba(59,130,246,.22),0 0 64px rgba(168,85,247,.16);color:#fff;background:radial-gradient(circle at 22% 14%,rgba(34,211,238,.32),transparent 46%),radial-gradient(circle at 86% 24%,rgba(168,85,247,.38),transparent 48%),radial-gradient(circle at 50% 48%,rgba(37,99,235,.28),transparent 54%),radial-gradient(circle at 82% 84%,rgba(192,38,211,.26),transparent 48%),linear-gradient(180deg,#040615 0%,#0A0F2E 40%,#17144A 74%,#040615 100%);">' +
        AURORA_SVG +
        '<div style="position:relative;z-index:1;max-height:96vh;overflow-y:auto;padding:12px 18px 24px;">' +
          '<div style="width:42px;height:4px;border-radius:99px;background:rgba(255,255,255,.26);margin:0 auto 12px;"></div>' +

          '<div style="display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:14px;">' +
            '<button id="pl-close" type="button" aria-label="Close checkout" style="width:38px;height:38px;border-radius:99px;border:1px solid rgba(255,255,255,.22);background:rgba(255,255,255,.08);color:#fff;display:inline-flex;align-items:center;justify-content:center;cursor:pointer;flex-shrink:0;padding:0;">' + ICO_LEFT + '</button>' +
            '<div style="display:flex;align-items:center;gap:6px;">' +
              '<span style="width:24px;height:24px;border-radius:7px;background:linear-gradient(135deg,#22D3EE,#3B82F6);display:inline-flex;align-items:center;justify-content:center;color:#fff;">' + ICO_BOLT + '</span>' +
              '<span style="font-size:21px;font-weight:800;font-style:italic;letter-spacing:-0.4px;">PayLite</span>' +
            '</div>' +
            '<div style="display:inline-flex;align-items:center;gap:4px;font-size:9.5px;font-weight:700;letter-spacing:.45px;padding:5px 9px;border-radius:99px;background:rgba(7,26,47,.75);border:1px solid rgba(52,211,153,.78);color:#fff;white-space:nowrap;">' + ICO_SHIELD + '<span>100% SECURE</span></div>' +
          '</div>' +

          '<div style="display:flex;align-items:center;gap:12px;margin-bottom:14px;">' +
            '<div style="width:46px;height:46px;border-radius:12px;background:#101322;border:1.3px solid rgba(217,178,95,.88);display:flex;align-items:center;justify-content:center;font-weight:700;font-size:16px;letter-spacing:.5px;color:#F3DCA0;flex-shrink:0;">' + esc(initials) + '</div>' +
            '<div style="flex:1;min-width:0;">' +
              '<div style="font-weight:600;font-size:16px;letter-spacing:1.2px;color:rgba(255,255,255,.96);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">' + esc(CFG.name.toUpperCase()) + '</div>' +
              '<div style="font-size:10px;letter-spacing:1.4px;color:rgba(243,220,160,.72);margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">' + esc(title.toUpperCase()) + '</div>' +
            '</div>' +
          '</div>' +

          '<div id="pl-body">' +
            '<div style="display:flex;align-items:flex-end;justify-content:space-between;gap:10px;margin-bottom:14px;">' +
              '<div style="min-width:0;flex:1;">' +
                '<div style="font-size:12px;color:rgba(165,180,252,.85);margin-bottom:2px;">Paying to</div>' +
                '<div style="font-size:14px;font-weight:700;letter-spacing:.6px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">' + esc(CFG.name.toUpperCase()) + '</div>' +
                '<button id="pl-copy-ord" type="button" style="background:none;border:0;padding:4px 0 2px;color:#94A3B8;font-size:11px;font-family:ui-monospace,SFMono-Regular,monospace;cursor:pointer;display:inline-flex;align-items:center;gap:6px;"><span>Order #' + esc(orderId) + '</span><span style="color:#A5B4FC;display:inline-flex;">' + ICO_COPY + '</span></button>' +
                '<div style="margin-top:2px;font-weight:800;font-family:ui-monospace,SFMono-Regular,monospace;font-variant-numeric:tabular-nums;line-height:1.05;white-space:nowrap;"><span style="font-size:35px;">' + parts.whole + '</span><span style="font-size:21px;opacity:.9;">' + parts.dec + '</span></div>' +
              '</div>' +
              '<div style="background:rgba(11,18,51,.72);border:1px solid rgba(34,211,238,.52);border-radius:14px;padding:10px 14px;text-align:center;flex-shrink:0;">' +
                '<div style="display:inline-flex;align-items:center;gap:4px;font-size:11px;color:rgba(255,255,255,.82);white-space:nowrap;">' + ICO_CLOCK + '<span>Expires in</span></div>' +
                '<div id="pl-timer" style="font-weight:800;font-size:17px;color:#22D3EE;font-family:ui-monospace,SFMono-Regular,monospace;font-variant-numeric:tabular-nums;letter-spacing:.8px;margin-top:3px;">05:00</div>' +
              '</div>' +
            '</div>' + highNote +

            '<div style="text-align:center;margin:14px 0 13px;">' +
              (qrSvg ?
                '<div style="display:inline-block;padding:7px;border-radius:28px;background:linear-gradient(135deg,#22D3EE,#3B82F6,#8B5CF6,#C026D3);box-shadow:0 0 32px rgba(34,211,238,.3),0 0 46px rgba(139,92,246,.32);">' +
                  '<div style="background:#fff;border-radius:22px;padding:16px 16px 13px;">' +
                    '<div style="position:relative;display:inline-block;line-height:0;margin:4px;">' + qrSvg + QR_CORNERS + '</div>' +
                    '<div style="font-size:12px;font-weight:500;color:#1E293B;margin-top:10px;">Scan with any UPI app</div>' +
                  '</div>' +
                '</div>' : '') +
            '</div>' +

            '<div style="display:flex;align-items:center;gap:10px;margin:13px 0 11px;">' +
              '<div style="flex:1;height:1px;background:rgba(34,211,238,.28);"></div>' +
              '<div style="font-size:10px;font-weight:700;letter-spacing:1.6px;color:rgba(165,180,252,.82);">PAY USING UPI</div>' +
              '<div style="flex:1;height:1px;background:rgba(139,92,246,.28);"></div>' +
            '</div>' +

            '<a href="' + esc(upiUri) + '" style="display:flex;align-items:center;gap:14px;text-decoration:none;color:#fff;background:rgba(12,20,56,.78);border:1.2px solid rgba(59,130,246,.62);border-radius:18px;padding:14px 16px;margin-bottom:12px;">' +
              '<div style="display:inline-flex;align-items:center;gap:2px;font-weight:900;font-style:italic;font-size:18px;letter-spacing:-0.5px;">UPI<span style="display:inline-block;width:4px;height:13px;background:#F97316;border-radius:1px;margin-left:2px;"></span><span style="display:inline-block;width:0;height:0;border-top:6px solid transparent;border-bottom:6px solid transparent;border-left:7px solid #22C55E;"></span></div>' +
              '<div style="width:1px;height:32px;background:rgba(255,255,255,.18);"></div>' +
              '<div style="flex:1;min-width:0;">' +
                '<div style="font-weight:800;font-size:15px;">UPI</div>' +
                '<div style="font-size:12px;color:rgba(165,180,252,.8);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">Pay instantly via any UPI app</div>' +
              '</div>' +
              '<span style="color:rgba(255,255,255,.9);display:inline-flex;">' + ICO_RIGHT + '</span>' +
            '</a>' +

            '<div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-bottom:13px;">' +
              '<a href="' + esc(upiUri.replace(/^upi:/, "tez:")) + '" style="display:flex;align-items:center;justify-content:center;gap:6px;text-decoration:none;background:rgba(13,21,56,.74);border:1px solid rgba(66,133,244,.62);color:#fff;height:48px;border-radius:14px;font-weight:700;font-size:13px;"><span style="width:8px;height:8px;border-radius:99px;background:#4285F4;"></span>GPay</a>' +
              '<a href="' + esc(upiUri.replace(/^upi:/, "phonepe:")) + '" style="display:flex;align-items:center;justify-content:center;gap:6px;text-decoration:none;background:rgba(13,21,56,.74);border:1px solid rgba(139,92,246,.62);color:#fff;height:48px;border-radius:14px;font-weight:700;font-size:13px;"><span style="width:8px;height:8px;border-radius:99px;background:#8B5CF6;"></span>PhonePe</a>' +
              '<a href="' + esc(upiUri.replace(/^upi:/, "paytmmp:")) + '" style="display:flex;align-items:center;justify-content:center;gap:6px;text-decoration:none;background:rgba(13,21,56,.74);border:1px solid rgba(6,182,212,.62);color:#fff;height:48px;border-radius:14px;font-weight:700;font-size:13px;"><span style="width:8px;height:8px;border-radius:99px;background:#06B6D4;"></span>Paytm</a>' +
            '</div>' +

            '<a href="' + esc(upiUri) + '" style="display:flex;align-items:center;justify-content:center;gap:10px;text-decoration:none;background:linear-gradient(90deg,#3B82F6 0%,#6366F1 38%,#8B5CF6 70%,#C026D3 100%);border:1px solid rgba(255,255,255,.45);box-shadow:0 8px 26px rgba(99,102,241,.42);color:#fff;height:54px;padding:0 18px;border-radius:16px;font-weight:800;font-size:15px;margin-bottom:12px;">' +
              '<span style="width:28px;height:28px;border-radius:99px;background:rgba(255,255,255,.18);display:inline-flex;align-items:center;justify-content:center;">' + ICO_LOCK + '</span>' +
              '<span>Pay ' + fmtInr(amt) + ' Securely</span>' +
              '<span style="display:inline-flex;opacity:.92;">' + ICO_ARROW + '</span>' +
            '</a>' +

            '<div style="display:flex;align-items:center;justify-content:space-evenly;font-size:10px;color:rgba(255,255,255,.78);margin-bottom:12px;">' +
              '<span style="display:inline-flex;align-items:center;gap:4px;">' + ICO_SHIELD + '<span>256-bit Encrypted</span></span>' +
              '<span style="width:1px;height:12px;background:rgba(255,255,255,.18);"></span>' +
              '<span style="display:inline-flex;align-items:center;gap:4px;">' + ICO_BOLT_OUT + '<span>Direct UPI</span></span>' +
              '<span style="width:1px;height:12px;background:rgba(255,255,255,.18);"></span>' +
              '<span style="display:inline-flex;align-items:center;gap:4px;">' + ICO_HEART + '<span>Made for India</span></span>' +
            '</div>' +

            '<div style="display:flex;align-items:center;gap:9px;background:rgba(11,19,51,.58);border:1px solid rgba(255,255,255,.12);border-radius:14px;padding:10px 12px;margin-bottom:12px;">' +
              '<span style="color:#22D3EE;display:inline-flex;flex-shrink:0;">' + ICO_CLOCK + '</span>' +
              '<span style="font-size:11px;line-height:1.4;color:rgba(165,180,252,.86);">Waiting for payment • Window expires in <span id="pl-wait-timer">05:00</span>. Verify credit in your bank app before delivering.</span>' +
            '</div>' +

            '<div style="display:flex;align-items:center;gap:8px;margin-bottom:4px;">' +
              '<input id="pl-utr" type="text" inputmode="numeric" maxlength="12" placeholder="Optional 12-digit ref" style="flex:1;min-width:0;height:52px;padding:0 14px;border-radius:14px;border:1px solid rgba(255,255,255,.22);background:rgba(11,19,51,.52);color:#fff;font-size:13px;outline:none;box-sizing:border-box;"/>' +
              '<button id="pl-paid" type="button" style="height:52px;padding:0 20px;border-radius:14px;border:1px solid rgba(217,178,95,.58);background:#1E2952;color:#F3DCA0;font-weight:800;font-size:14px;cursor:pointer;flex-shrink:0;">I paid</button>' +
            '</div>' +
          '</div>' +

          '<div style="text-align:center;margin-top:14px;">' +
            '<div style="font-size:11px;color:#94A3B8;">Powered by</div>' +
            '<div style="display:inline-flex;align-items:center;gap:4px;font-size:15px;font-weight:800;font-style:italic;color:#fff;margin-top:3px;"><span style="color:#22D3EE;display:inline-flex;">' + ICO_BOLT + '</span><span>PayLite</span></div>' +
            '<div style="margin:8px auto 0;display:inline-block;padding:8px 18px;border-radius:12px;background:rgba(10,18,46,.45);border:1px solid rgba(255,255,255,.12);">' +
              '<div style="display:inline-flex;align-items:center;gap:5px;font-size:10px;color:#94A3B8;">' + ICO_LOCK_OUT + '<span>PayLite Direct UPI • Never holds funds</span></div>' +
              '<div style="font-size:9px;color:rgba(148,163,184,.72);margin-top:2px;">A button tap never marks PAID. Verify bank credit first.</div>' +
            '</div>' +
          '</div>' +
        '</div>' +
      '</div>';
    document.body.appendChild(overlay);
    overlay.addEventListener("click", function (e) { if (e.target === overlay) close(); });
    document.getElementById("pl-close").onclick = close;
    document.getElementById("pl-copy-ord").onclick = function () {
      if (navigator.clipboard) navigator.clipboard.writeText(orderId);
      this.innerHTML = '<span>Order #' + esc(orderId) + '</span><span style="color:#34D399;">✓</span>';
    };
    var utrEl = document.getElementById("pl-utr");
    if (utrEl) {
      utrEl.addEventListener("input", function () { this.value = this.value.replace(/\D/g, "").slice(0, 12); });
    }
    document.getElementById("pl-paid").onclick = function () {
      var refVal = utrEl ? utrEl.value.replace(/\D/g, "").slice(0, 12) : "";
      var refLine = refVal ? '<br/>Ref / UTR: <b style="color:#22D3EE;">' + esc(refVal) + '</b>' : "";
      document.getElementById("pl-body").innerHTML =
        '<div style="text-align:center;padding:22px 14px;background:rgba(11,18,51,.72);border:1.5px solid rgba(34,211,238,.55);border-radius:22px;">' +
          '<div style="width:62px;height:62px;border-radius:99px;background:linear-gradient(135deg,#34D399,#22D3EE);color:#040615;font-size:32px;font-weight:900;display:flex;align-items:center;justify-content:center;margin:0 auto 12px;">✓</div>' +
          '<div style="font-size:19px;font-weight:800;color:#fff;">Payment Marked Pending</div>' +
          '<div style="font-size:13px;color:#A5B4FC;margin:8px 0 18px;line-height:1.55;">Amount: <b style="color:#fff;">' + fmtInr(amt) + '</b><br/>Order: #' + esc(orderId) + refLine + '<br/>Please wait — ' + esc(CFG.name) + ' will verify credit in their bank app before delivering.</div>' +
          '<button id="pl-done" type="button" style="width:100%;height:50px;border:0;background:linear-gradient(90deg,#3B82F6,#8B5CF6,#C026D3);color:#fff;border-radius:999px;font-weight:800;font-size:14px;cursor:pointer;">Done</button>' +
        '</div>';
      document.getElementById("pl-done").onclick = close;
      if (typeof opts.onPaid === "function") opts.onPaid({ amount: amt, orderId: orderId, title: title, utr: refVal });
    };
    var left = 300;
    timerId = setInterval(function () {
      left = Math.max(0, left - 1);
      var txt = String(Math.floor(left / 60)).padStart(2, "0") + ":" + String(left % 60).padStart(2, "0");
      var t = document.getElementById("pl-timer");
      var wt = document.getElementById("pl-wait-timer");
      if (!t) { clearInterval(timerId); timerId = null; return; }
      t.textContent = txt;
      if (wt) wt.textContent = txt;
    }, 1000);
  }

  window.PayLite = { open: open, close: close };
  window.payWithPayLite = open;

  // Auto-intercept any Buy/Pay ₹... button or data-paylite-amount element on the page
  // NOTE: Remove any old custom payment modal script from index.html so only PayLite opens!
  document.addEventListener("click", function (e) {
    var btn = e.target && e.target.closest ? e.target.closest("button, a, [data-paylite-amount], .paylite-btn") : null;
    if (!btn || btn.closest("#paylite-cosmic-overlay") || btn.hasAttribute("data-paylite-ignore")) return;
    var attrAmt = btn.getAttribute("data-paylite-amount") || btn.getAttribute("data-price") || btn.getAttribute("data-amount");
    var attrPaise = btn.getAttribute("data-amount-paise");
    var amt = attrPaise ? parseAmt(Number(attrPaise) / 100) : parseAmt(attrAmt);
    if (!amt) {
      var txt = (btn.innerText || btn.textContent || "").trim();
      var m = txt.match(/(?:buy|pay)\s*₹\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)/i);
      if (m) amt = parseAmt(m[1]);
    }
    if (!amt) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    var card = btn.closest("article, section, .card, .product, div");
    var h = card ? card.querySelector("h1, h2, h3, h4, .title") : null;
    open({
      amount: amt,
      title: btn.getAttribute("data-title") || (h ? h.textContent.trim() : "BILL PAYMENT"),
      orderId: btn.getAttribute("data-order-id") || ("PL-" + Date.now().toString().slice(-6))
    });
  }, true);
})();
</script>"""
    }

    fun buildDynamicAndroidAppSnippet(
        upiId: String,
        businessName: String,
        apiKeyHint: String,
        samplePricesRupees: List<Long> = listOf(250L, 473L, 600L, 449L, 299L),
    ): String {
        val safeName = businessName.ifBlank { "My App" }.replace("\"", "'")
        val safeUpi = upiId.trim().ifBlank { "yourstore@okaxis" }.replace("\"", "'")
        val calls = samplePricesRupees.take(5).joinToString("\n") { p ->
            """// Product ₹$p -> openPayLite(amountPaise = ${p * 100L}L, orderId = "PL-$p", title = "Item ₹$p")"""
        }
        return """// Android (Kotlin + Jetpack Compose) — Same-to-Same PayLite Cosmic Checkout ($safeName)
// Works for ANY product price from ₹1 to ₹1,00,00,00,000 (no backend API needed!)
// Add <queries><intent><action android:name="android.intent.action.VIEW"/><data android:scheme="upi"/></intent></queries> in AndroidManifest.xml
// Optional backend API key ($apiKeyHint) is only for automated bank-email webhooks.
$calls

fun launchPayLiteUpi(
    context: android.content.Context,
    amountPaise: Long,
    orderId: String,
    note: String,
    packageName: String? = null
): Boolean {
    require(amountPaise in 100L..100_000_000_000L) { "Amount must be ₹1 to ₹1,00,00,00,000" }
    val am = "%.2f".format(java.util.Locale.US, amountPaise / 100.0)
    val pn = java.net.URLEncoder.encode("$safeName", "UTF-8")
    val pa = java.net.URLEncoder.encode("$safeUpi", "UTF-8")
    val tn = java.net.URLEncoder.encode("${'$'}orderId ${'$'}note".trim(), "UTF-8")
    val uri = android.net.Uri.parse("upi://pay?pa=${'$'}pa&pn=${'$'}pn&am=${'$'}am&cu=INR&tn=${'$'}tn")
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
        if (!packageName.isNullOrBlank()) setPackage(packageName)
    }
    return try {
        context.startActivity(android.content.Intent.createChooser(intent, "Pay with UPI"))
        true
    } catch (_: android.content.ActivityNotFoundException) {
        false
    }
}

// Render this exact same cosmic neon sheet in your app (pass qrBitmap generated from upi://pay):
// Colors: Abyss #040615, Navy #0A0F2E, Indigo #17144A, Cyan #22D3EE, Blue #3B82F6, Violet #8B5CF6, Magenta #C026D3
@androidx.compose.material3.ExperimentalMaterial3Api
@androidx.compose.runtime.Composable
fun PayLiteCosmicCheckoutSheet(
    amountPaise: Long,
    orderId: String,
    title: String = "BILL PAYMENT",
    qrBitmap: android.graphics.Bitmap?,
    remainingText: String = "05:00",
    onDismiss: () -> Unit,
    onPaid: (String) -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val rs = "%.2f".format(java.util.Locale.US, amountPaise / 100.0)
    val whole = "₹" + rs.substringBefore(".")
    val dec = "." + rs.substringAfter(".")
    var ref by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = androidx.compose.ui.graphics.Color(0xFF040615),
        dragHandle = null
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(
                    androidx.compose.ui.graphics.Color(0xFF040615),
                    androidx.compose.ui.graphics.Color(0xFF0A0F2E),
                    androidx.compose.ui.graphics.Color(0xFF17144A),
                    androidx.compose.ui.graphics.Color(0xFF040615)
                )))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
        ) {
            // Header: Back | PayLite | 100% SECURE
            androidx.compose.foundation.layout.Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                androidx.compose.material3.TextButton(onClick = onDismiss) { androidx.compose.material3.Text("‹", color = androidx.compose.ui.graphics.Color.White) }
                androidx.compose.material3.Text("⚡ PayLite", color = androidx.compose.ui.graphics.Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                androidx.compose.material3.Text("100% SECURE", color = androidx.compose.ui.graphics.Color(0xFF34D399))
            }
            // Merchant & Paying to + Expires in
            androidx.compose.foundation.layout.Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
            ) {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text("Paying to", color = androidx.compose.ui.graphics.Color(0xFFA5B4FC))
                    androidx.compose.material3.Text("$safeName", color = androidx.compose.ui.graphics.Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    androidx.compose.material3.Text("Order #${'$'}orderId", color = androidx.compose.ui.graphics.Color(0xFF94A3B8))
                    androidx.compose.material3.Text("${'$'}whole${'$'}dec", color = androidx.compose.ui.graphics.Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                }
                androidx.compose.material3.Text("Expires in\n${'$'}remainingText", color = androidx.compose.ui.graphics.Color(0xFF22D3EE))
            }
            // Neon QR card (NO UPI ID below QR)
            if (qrBitmap != null) {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                ) {
                    androidx.compose.foundation.Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = "Scan with any UPI app")
                    androidx.compose.material3.Text("Scan with any UPI app", color = androidx.compose.ui.graphics.Color.White)
                }
            }
            androidx.compose.material3.Text("— PAY USING UPI —", color = androidx.compose.ui.graphics.Color(0xFFA5B4FC))
            // UPI app chooser card + GPay / PhonePe / Paytm quick buttons
            androidx.compose.material3.Button(
                onClick = { launchPayLiteUpi(ctx, amountPaise, orderId, title) },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text("UPI • Pay instantly via any UPI app ›") }
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = { launchPayLiteUpi(ctx, amountPaise, orderId, title, "com.google.android.apps.nbu.paisa.user") }) { androidx.compose.material3.Text("GPay") }
                androidx.compose.material3.OutlinedButton(onClick = { launchPayLiteUpi(ctx, amountPaise, orderId, title, "com.phonepe.app") }) { androidx.compose.material3.Text("PhonePe") }
                androidx.compose.material3.OutlinedButton(onClick = { launchPayLiteUpi(ctx, amountPaise, orderId, title, "net.one97.paytm") }) { androidx.compose.material3.Text("Paytm") }
            }
            // Primary Gradient CTA
            androidx.compose.material3.Button(
                onClick = { launchPayLiteUpi(ctx, amountPaise, orderId, title) },
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) { androidx.compose.material3.Text("Pay ${'$'}whole Securely →") }
            // Optional 12-digit ref + I paid (never auto-marks PAID)
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(value = ref, onValueChange = { ref = it.filter(Char::isDigit).take(12) }, label = { androidx.compose.material3.Text("Optional 12-digit ref") }, modifier = androidx.compose.ui.Modifier.weight(1f))
                androidx.compose.material3.Button(onClick = { onPaid(ref) }) { androidx.compose.material3.Text("I paid") }
            }
            androidx.compose.material3.Text("Powered by PayLite • PayLite Direct UPI", color = androidx.compose.ui.graphics.Color(0xFF94A3B8))
        }
    }
}"""
    }

    fun buildDynamicMultiPricePayJsSnippet(
        businessName: String,
        apiKeyHint: String,
        samplePricesRupees: List<Long> = listOf(250L, 473L, 600L, 449L, 299L),
    ): String {
        val safeName = businessName.ifBlank { "My Website" }.replace("\"", "'")
        val buttons = samplePricesRupees.joinToString("\n") { p ->
            """<button class="paylite-btn" data-amount-paise="${p * 100L}" data-order-id="ORD-$p">Buy ₹$p</button>"""
        }
        return """<!-- OPTIONAL Server Mode (only if you deploy your own backend later) -->
<script src="https://YOUR-PAYLITE-SERVER/pay.js"
  data-key="$apiKeyHint"
  data-business="$safeName">
</script>

$buttons

<script>
  document.querySelectorAll('.paylite-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      PayLite.open({
        amountPaise: Number(btn.dataset.amountPaise),
        orderId: btn.dataset.orderId
      });
    });
  });
</script>"""
    }

    fun buildDynamicMultiPriceIframeSnippet(
        samplePricesRupees: List<Long> = listOf(250L, 473L, 600L, 449L, 299L),
    ): String {
        val first = samplePricesRupees.firstOrNull() ?: 250L
        return """<!-- OPTIONAL Server Mode: Replace YOUR-PAYLITE-SERVER if you host a backend -->
<iframe
  src="https://YOUR-PAYLITE-SERVER/embed?amountPaise=${first * 100L}&orderId=ORD-$first"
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
