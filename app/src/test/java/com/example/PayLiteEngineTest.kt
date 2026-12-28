package com.example

import com.example.data.BankConfig
import com.example.data.PaymentMode
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.domain.AlertMatchResult
import com.example.domain.AppStrings
import com.example.domain.AutoPayOutcome
import com.example.domain.PayLiteEngine
import com.example.domain.QrCodeGenerator
import com.example.domain.ReconciliationStatus
import com.example.domain.SUPPORTED_LANGUAGES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PayLiteEngineTest {

    @Test
    fun `paise parsing and formatting are exact`() {
        assertEquals(59900L, PayLiteEngine.parseRupeesToPaise("599"))
        assertEquals(49950L, PayLiteEngine.parseRupeesToPaise("₹499.50"))
        assertEquals(10000000L, PayLiteEngine.parseRupeesToPaise("1,00,000.00"))
        assertEquals(100_000_000_000L, PayLiteEngine.parseRupeesToPaise("1000000000"))
        assertEquals(100_000_000_000L, PayLiteEngine.parseRupeesToPaise("₹1,00,00,00,000.00"))
        assertNull(PayLiteEngine.parseRupeesToPaise("1000000000.01"))
        assertNull(PayLiteEngine.parseRupeesToPaise("99999999999999"))
        assertNull(PayLiteEngine.parseRupeesToPaise("0"))
        assertNull(PayLiteEngine.parseRupeesToPaise("-50"))
        assertEquals("499.50", PayLiteEngine.formatAmountPlain(49950L))
    }

    @Test
    fun `upi and utr validation`() {
        assertTrue(PayLiteEngine.isValidUpiId("merchant.shop@okicici"))
        assertFalse(PayLiteEngine.isValidUpiId("not-a-upi"))
        assertTrue(PayLiteEngine.isValidUtr("412345678901"))
        assertFalse(PayLiteEngine.isValidUtr("41234"))
        assertFalse(PayLiteEngine.isValidUtr("41234567890a"))
    }

    @Test
    fun `state machine blocks buyer self-approval and allows expired UTR recovery`() {
        assertFalse(PayLiteEngine.canTransition(SessionState.ACTIVE, SessionState.PAID, isAdmin = false))
        assertFalse(PayLiteEngine.canTransition(SessionState.UNDER_REVIEW, SessionState.PAID, isAdmin = false))
        assertFalse(PayLiteEngine.canTransition(SessionState.PAID, SessionState.RECONCILED, isAdmin = false))
        assertTrue(PayLiteEngine.canTransition(SessionState.ACTIVE, SessionState.UNDER_REVIEW, isAdmin = false))
        assertTrue(PayLiteEngine.canTransition(SessionState.EXPIRED, SessionState.UNDER_REVIEW, isAdmin = false))
        assertTrue(PayLiteEngine.canTransition(SessionState.UNDER_REVIEW, SessionState.PAID, isAdmin = true))
        assertTrue(PayLiteEngine.canTransition(SessionState.PAID, SessionState.RECONCILED, isAdmin = true))
    }

    @Test
    fun `webhook hmac sha256 verification detects tampering`() {
        val ts = 1735000000L
        val body = """{"event":"PAID","orderId":"ORD-1","amountPaise":49900}"""
        val sig = PayLiteEngine.computeWebhookSignature(ts, body, "secret_key_123")
        assertTrue(PayLiteEngine.verifyWebhookSignature(ts, body, "secret_key_123", sig))
        assertFalse(PayLiteEngine.verifyWebhookSignature(ts, body, "wrong_secret", sig))
        assertFalse(PayLiteEngine.verifyWebhookSignature(ts + 1, body, "secret_key_123", sig))
    }

    @Test
    fun `bank alert parser matches single session and rejects spoofed or duplicate UTR`() {
        val now = System.currentTimeMillis()
        val s1 = PaymentSession(
            id = "s1", orderId = "ORD-1", amountPaise = 49900L,
            mode = PaymentMode.UPI.name, state = SessionState.ACTIVE.name,
            expiresAtEpochMs = now + 240_000L
        )
        val alert = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@hdfcbank.net",
            body = "Rs. 499.00 credited via UPI. Ref No: 412345678901.",
            authHeader = "spf=pass dkim=pass",
            allowedSendersCsv = "alerts@hdfcbank.net",
            alertTimestampMs = now
        )
        val exact = PayLiteEngine.matchBankAlertToSessions(alert, listOf(s1), usedUtrs = emptySet())
        assertTrue(exact is AlertMatchResult.ExactMatch)

        val dup = PayLiteEngine.matchBankAlertToSessions(alert, listOf(s1), usedUtrs = setOf("412345678901"))
        assertTrue(dup is AlertMatchResult.Unmatched)

        val spoof = alert.copy(spfDkimPassed = false)
        assertTrue(PayLiteEngine.matchBankAlertToSessions(spoof, listOf(s1), emptySet()) is AlertMatchResult.Unmatched)

        val s2 = s1.copy(id = "s2", orderId = "ORD-2")
        val amb = PayLiteEngine.matchBankAlertToSessions(alert, listOf(s1, s2), emptySet())
        assertTrue(amb is AlertMatchResult.Ambiguous)
    }

    @Test
    fun `bank csv reconciliation classifies matches mismatches and duplicates`() {
        val sessions = listOf(
            PaymentSession(id = "s1", orderId = "ORD-1", amountPaise = 49900L, state = SessionState.UNDER_REVIEW.name, utr = "111111111111"),
            PaymentSession(id = "s2", orderId = "ORD-2", amountPaise = 129900L, state = SessionState.PAID.name, utr = "222222222222"),
            PaymentSession(id = "s3", orderId = "ORD-3", amountPaise = 249900L, state = SessionState.PAID.name, utr = "333333333333"),
        )
        val csv = """
            date,utr,amount,description
            2026-12-25,111111111111,499.00,UPI CR
            2026-12-25,222222222222,1200.00,SHORT CR
            2026-12-25,111111111111,499.00,DUP ROW
            2026-12-25,999999999999,150.00,UNKNOWN
        """.trimIndent()
        val rows = PayLiteEngine.parseBankStatementCsv(csv)
        val report = PayLiteEngine.reconcileStatement(rows, sessions)
        assertTrue(report.any { it.orderId == "ORD-1" && it.status == ReconciliationStatus.MATCHED })
        assertTrue(report.any { it.orderId == "ORD-2" && it.status == ReconciliationStatus.AMOUNT_MISMATCH })
        assertTrue(report.any { it.utr == "111111111111" && it.status == ReconciliationStatus.DUPLICATE_UTR })
        assertTrue(report.any { it.utr == "999999999999" && it.status == ReconciliationStatus.UNMATCHED_BANK_ROW })
        assertTrue(report.any { it.orderId == "ORD-3" && it.status == ReconciliationStatus.MISSING_IN_BANK })
    }

    @Test
    fun `qr matrix encodes valid upi uri with finder patterns`() {
        val uri = PayLiteEngine.buildUpiDeepLink("merchant@okicici", "PayLite Store", 49900L, "ORD-1001")
        val matrix = QrCodeGenerator.encodeToMatrix(uri)
        assertTrue(matrix.size >= 29)
        assertTrue(matrix[0][0]) // top-left finder corner
        assertTrue(matrix[0][matrix.size - 1]) // top-right finder corner
        assertTrue(matrix[matrix.size - 1][0]) // bottom-left finder corner
    }

    @Test
    fun `supports 13 languages with urdu rtl`() {
        assertEquals(13, SUPPORTED_LANGUAGES.size)
        assertTrue(AppStrings.isRtl("ur"))
        assertFalse(AppStrings.isRtl("en"))
        assertFalse(AppStrings.isRtl("hi"))
    }

    @Test
    fun `auto paid rejects fake email sender and wrong DKIM domain`() {
        val now = System.currentTimeMillis()
        val bank = BankConfig.HDFC
        val s1 = PaymentSession(
            id = "s1", orderId = "ORD-101", baseAmountPaise = 49900L, uniquePaiseOffset = 1L, amountPaise = 49901L,
            mode = PaymentMode.UPI.name, state = SessionState.ACTIVE.name, expiresAtEpochMs = now + 240_000L
        )
        val spoofSender = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@evil-phish.com",
            body = "Rs. 499.01 credited via UPI. Ref No: 412345678901.",
            authHeader = "Authentication-Results: spf=pass dkim=pass header.d=hdfcbank.net",
            allowedSendersCsv = "",
            alertTimestampMs = now,
            expectedBank = bank
        )
        val r1 = PayLiteEngine.evaluateAutoPayment(spoofSender, bank, listOf(s1), emptySet(), "whsec_test")
        assertTrue(r1 is AutoPayOutcome.UnderReview)
        assertTrue((r1 as AutoPayOutcome.UnderReview).reason.contains("allowlist", ignoreCase = true))

        val wrongDkim = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@hdfcbank.net",
            body = "Rs. 499.01 credited via UPI. Ref No: 412345678901.",
            authHeader = "Authentication-Results: spf=pass dkim=pass header.d=spoofdomain.org",
            allowedSendersCsv = "",
            alertTimestampMs = now,
            expectedBank = bank
        )
        val r2 = PayLiteEngine.evaluateAutoPayment(wrongDkim, bank, listOf(s1), emptySet(), "whsec_test")
        assertTrue(r2 is AutoPayOutcome.UnderReview)
        assertTrue((r2 as AutoPayOutcome.UnderReview).reason.contains("DKIM", ignoreCase = true))
    }

    @Test
    fun `auto paid sends wrong amount to under review`() {
        val now = System.currentTimeMillis()
        val bank = BankConfig.HDFC
        val s1 = PaymentSession(
            id = "s1", orderId = "ORD-102", baseAmountPaise = 49900L, uniquePaiseOffset = 1L, amountPaise = 49901L,
            mode = PaymentMode.UPI.name, state = SessionState.ACTIVE.name, expiresAtEpochMs = now + 240_000L
        )
        val wrongAmt = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@hdfcbank.net",
            body = "Rs. 499.00 credited via UPI. Ref No: 412345678902.",
            authHeader = "Authentication-Results: spf=pass dkim=pass header.d=hdfcbank.net",
            allowedSendersCsv = "",
            alertTimestampMs = now,
            expectedBank = bank
        )
        val outcome = PayLiteEngine.evaluateAutoPayment(wrongAmt, bank, listOf(s1), emptySet(), "whsec_test")
        assertTrue(outcome is AutoPayOutcome.UnderReview)
        assertTrue((outcome as AutoPayOutcome.UnderReview).reason.contains("mismatch", ignoreCase = true))
    }

    @Test
    fun `auto paid blocks duplicate alert UTR`() {
        val now = System.currentTimeMillis()
        val bank = BankConfig.ICICI
        val s1 = PaymentSession(
            id = "s1", orderId = "ORD-103", baseAmountPaise = 50000L, uniquePaiseOffset = 2L, amountPaise = 50002L,
            mode = PaymentMode.UPI.name, state = SessionState.ACTIVE.name, expiresAtEpochMs = now + 240_000L
        )
        val alert = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@icicibank.com",
            body = "INR 500.02 credited. UPI Ref 555666777888.",
            authHeader = "dkim=pass header.d=icicibank.com",
            allowedSendersCsv = "",
            alertTimestampMs = now,
            expectedBank = bank
        )
        val dup = PayLiteEngine.evaluateAutoPayment(alert, bank, listOf(s1), usedUtrs = setOf("555666777888"), "whsec_test")
        assertTrue(dup is AutoPayOutcome.UnderReview)
        assertTrue((dup as AutoPayOutcome.UnderReview).reason.contains("Duplicate", ignoreCase = true))
    }

    @Test
    fun `auto paid flags late alert outside time window as under review`() {
        val now = System.currentTimeMillis()
        val bank = BankConfig.AXIS
        val s1 = PaymentSession(
            id = "s1", orderId = "ORD-104", baseAmountPaise = 100000L, uniquePaiseOffset = 3L, amountPaise = 100003L,
            mode = PaymentMode.UPI.name, state = SessionState.ACTIVE.name, expiresAtEpochMs = now + 300_000L
        )
        val lateAlert = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@axisbank.com",
            body = "Rs.1000.03 credited via UPI. Ref: 777888999000.",
            authHeader = "dkim=pass header.d=axisbank.com",
            allowedSendersCsv = "",
            alertTimestampMs = now + 30 * 60 * 1000L, // 30 minutes later (> 10 min window)
            expectedBank = bank
        )
        val outcome = PayLiteEngine.evaluateAutoPayment(lateAlert, bank, listOf(s1), emptySet(), "whsec_test")
        assertTrue(outcome is AutoPayOutcome.UnderReview)
        assertTrue((outcome as AutoPayOutcome.UnderReview).reason.contains("Late", ignoreCase = true))
    }

    @Test
    fun `two buyers with same base price get unique paise and auto paid matches only right buyer`() {
        val now = System.currentTimeMillis()
        val bank = BankConfig.HDFC
        val (amt1, off1) = PayLiteEngine.allocateUniqueAmountPaise(49900L, emptySet())
        val (amt2, off2) = PayLiteEngine.allocateUniqueAmountPaise(49900L, setOf(amt1))
        assertEquals(49901L, amt1)
        assertEquals(1L, off1)
        assertEquals(49902L, amt2)
        assertEquals(2L, off2)

        val buyer1 = PaymentSession(
            id = "b1", orderId = "ORD-B1", baseAmountPaise = 49900L, uniquePaiseOffset = off1, amountPaise = amt1,
            mode = PaymentMode.UPI.name, state = SessionState.ACTIVE.name, expiresAtEpochMs = now + 240_000L
        )
        val buyer2 = PaymentSession(
            id = "b2", orderId = "ORD-B2", baseAmountPaise = 49900L, uniquePaiseOffset = off2, amountPaise = amt2,
            mode = PaymentMode.UPI.name, state = SessionState.ACTIVE.name, expiresAtEpochMs = now + 240_000L
        )

        val alertForBuyer2 = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@hdfcbank.net",
            body = "Rs. 499.02 credited via UPI. Ref No: 912345678902.",
            authHeader = "Authentication-Results: spf=pass dkim=pass header.d=hdfcbank.net",
            allowedSendersCsv = "",
            alertTimestampMs = now,
            expectedBank = bank
        )
        val outcome = PayLiteEngine.evaluateAutoPayment(alertForBuyer2, bank, listOf(buyer1, buyer2), emptySet(), "whsec_real")
        assertTrue(outcome is AutoPayOutcome.AutoPaid)
        val autoPaid = outcome as AutoPayOutcome.AutoPaid
        assertEquals("ORD-B2", autoPaid.session.orderId)
        assertEquals("hdfcbank.net", autoPaid.dkimDomain)
        assertTrue(PayLiteEngine.verifyWebhookSignature(autoPaid.webhookTimestampSec, autoPaid.webhookPayload, "whsec_real", autoPaid.webhookSignature))

        // If two un-offset sessions share identical amount, must NOT auto-PAID -> UnderReview
        val dup1 = buyer1.copy(id = "d1", orderId = "DUP-1", amountPaise = 49900L)
        val dup2 = buyer2.copy(id = "d2", orderId = "DUP-2", amountPaise = 49900L)
        val ambAlert = PayLiteEngine.parseBankCreditAlert(
            sender = "alerts@hdfcbank.net",
            body = "Rs. 499.00 credited via UPI. Ref No: 912345678999.",
            authHeader = "dkim=pass header.d=hdfcbank.net",
            allowedSendersCsv = "",
            alertTimestampMs = now,
            expectedBank = bank
        )
        val ambOutcome = PayLiteEngine.evaluateAutoPayment(ambAlert, bank, listOf(dup1, dup2), emptySet(), "whsec_real")
        assertTrue(ambOutcome is AutoPayOutcome.UnderReview)
        assertTrue((ambOutcome as AutoPayOutcome.UnderReview).reason.contains("Ambiguous", ignoreCase = true))
    }

    @Test
    fun `enforces one active payment per upi id and exact amount and forbids test senders`() {
        val now = System.currentTimeMillis()
        val active = PaymentSession(
            id = "a1",
            orderId = "PL-001",
            merchantUpiId = "shop@okaxis",
            amountPaise = 26700L,
            mode = PaymentMode.UPI.name,
            state = SessionState.ACTIVE.name,
            expiresAtEpochMs = now + 240_000L
        )
        assertTrue(PayLiteEngine.hasActiveExactAmountConflict("shop@okaxis", 26700L, listOf(active), now))
        assertFalse(PayLiteEngine.hasActiveExactAmountConflict("shop@okaxis", 26800L, listOf(active), now))
        assertFalse(PayLiteEngine.hasActiveExactAmountConflict("other@okaxis", 26700L, listOf(active), now))
        assertFalse(PayLiteEngine.hasActiveExactAmountConflict("shop@okaxis", 26700L, listOf(active), now + 300_000L))

        val paidSession = active.copy(state = SessionState.PAID.name)
        assertFalse(PayLiteEngine.hasActiveExactAmountConflict("shop@okaxis", 26700L, listOf(paidSession), now))

        // Production BankConfig must never include test/example/fake sender domains
        BankConfig.entries.forEach { bank ->
            bank.senderAddresses.forEach { addr ->
                val lower = addr.lowercase()
                assertFalse("Test sender leaked in ${bank.code}: $addr", lower.contains("test") || lower.contains("fake") || lower.contains("example"))
            }
        }
    }

    @Test
    fun `open store QR omits am param and dynamic multi-price snippets include all prices`() {
        val openUri = PayLiteEngine.buildOpenUpiQrLink("shop@okicici", "My Shop", "Counter")
        assertTrue(openUri.startsWith("upi://pay?pa="))
        assertFalse("Open QR must omit am= parameter", openUri.contains("&am="))
        assertTrue(openUri.contains("cu=INR"))

        val prices = listOf(250L, 473L, 600L, 449L, 299L)
        val payJs = PayLiteEngine.buildDynamicMultiPricePayJsSnippet("Shop", "pl_live_key", prices)
        val kotlinCode = PayLiteEngine.buildDynamicAndroidAppSnippet("shop@okicici", "Shop", "pl_live_key", prices)
        prices.forEach { p ->
            assertTrue("Missing ₹$p in pay.js", payJs.contains("${p * 100L}"))
            assertTrue("Missing ₹$p in Kotlin", kotlinCode.contains("${p * 100L}L"))
        }

        val zeroApi = PayLiteEngine.buildZeroApiRazorpayWebsiteSnippet(
            upiId = "shop@okaxis",
            businessName = "Watch Rewards PDF Store",
            brandColorHex = "#009B5A",
            samplePricesRupees = prices
        )
        assertFalse("Zero-API popup must never reference placeholder server", zeroApi.contains("YOUR-PAYLITE-SERVER"))
        assertTrue(zeroApi.contains("shop@okaxis"))
        assertTrue(zeroApi.contains("Watch Rewards PDF Store"))
        assertTrue(zeroApi.contains("window.PayLite"))
        assertTrue(zeroApi.contains("upi://pay?pa="))
        assertTrue(zeroApi.contains("GPay"))
        assertTrue(zeroApi.contains("PhonePe"))
        assertTrue(zeroApi.contains("Paytm"))
        assertTrue(zeroApi.contains("1000000000"))
        assertTrue(zeroApi.contains("100% SECURE"))
        assertTrue(zeroApi.contains("Scan with any UPI app"))
        assertTrue(zeroApi.contains("PAY USING UPI"))
        assertTrue(zeroApi.contains("Pay instantly via any UPI app"))
        assertTrue(zeroApi.contains("Securely"))
        assertFalse("Must not show Verified Merchant", zeroApi.contains("Verified Merchant", ignoreCase = true))
        assertFalse("Must not show Inclusive of all taxes", zeroApi.contains("Inclusive of all taxes", ignoreCase = true))
        assertFalse("Must not show UPI ID right below QR", zeroApi.contains("Scan with any UPI app •"))
        assertFalse("Must not show Copy UPI ID bar", zeroApi.contains("Copy UPI ID"))
        assertFalse("Must not mention Razorpay", zeroApi.contains("Razorpay", ignoreCase = true))
        assertTrue("Missing aurora waves SVG", zeroApi.contains("plW1"))
        assertTrue("Missing QR corner brackets", zeroApi.contains("QR_CORNERS"))
        assertTrue("Missing waiting banner", zeroApi.contains("Waiting for payment"))
        assertTrue("Missing optional 12-digit ref input", zeroApi.contains("Optional 12-digit ref"))
        assertTrue("Missing I paid button", zeroApi.contains("I paid"))
        assertTrue("Missing PayLite Direct UPI footer", zeroApi.contains("PayLite Direct UPI"))
        assertTrue("App snippet missing cosmic sheet", kotlinCode.contains("PayLiteCosmicCheckoutSheet"))
        assertTrue("App snippet missing 100% SECURE", kotlinCode.contains("100% SECURE"))
        assertTrue("App snippet missing Scan with any UPI app", kotlinCode.contains("Scan with any UPI app"))

        assertEquals("Settings", AppStrings.forCode("en").navMore)
        assertEquals("सेटिंग्स", AppStrings.forCode("hi").navMore)
    }
}
