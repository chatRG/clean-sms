package com.cleanersms.classifier

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Normal Indian bank/transactional SMS (DLT -T/-S and bare bank sender IDs, official bank
 * links, KYC/payment reminders, OTP alerts) must never be suspected spam, while the same bank
 * template carrying a lookalike/phishing link must still be flagged deterministically.
 */
class BankMessagePrecisionTest {
    private val engine get() = ClassifierTestFixtures.engine

    private fun assertLegit(body: String, sender: String) {
        val result = engine.classify(body, sender)
        assertFalse("rule flagged legitimate message: ${result.reasons} :: $body", result.ruleSpam)
        assertFalse("model flagged legitimate message: score=${result.score} :: $body", result.modelSpam)
        assertFalse("legitimate message suspected: ${result.reasons} :: $body", result.spamSuspected)
        assertTrue("unexpected reasons ${result.reasons}", result.reasons.isEmpty())
    }

    @Test
    fun normalBankMessagesAreNotSpam() {
        assertLegit(
            "Rs.5,000.00 debited from A/c XX1234 on 02-Jan-27 to VPA swiggy@hdfcbank. " +
                "Avl Bal: Rs.42,310.25. Not you? Call 18002586161. -HDFC Bank",
            "VM-HDFCBK-T",
        )
        assertLegit(
            "Dear Customer, Rs.2,500.00 debited from your HDFC Bank A/c XX4321 on 02-Jan-27. " +
                "Avl Bal: Rs.18,420.00. View statement: https://www.hdfcbank.com/personal/account-statement",
            "VM-HDFCBK-T",
        )
        assertLegit(
            "Rs.10,000.00 credited to your HDFC Bank A/c XX5678 on 02-Jan-27 by NEFT Ref 123456789. " +
                "Avl Bal: Rs.55,120.00.",
            "HDFCBK",
        )
        assertLegit(
            "Dear Customer, your ICICI Bank A/c XX1234 has been debited by Rs.1,500.00 on 02-Jan-27. " +
                "Available Balance: Rs.18,450.00. View statement at https://www.icicibank.com/account-statement",
            "AD-ICICIB-S",
        )
        assertLegit(
            "ICICI Bank Credit Card statement: total due Rs.8,900, minimum due Rs.890, due date 15-Jan-27. " +
                "Pay at https://www.icicibank.com/credit-card",
            "ICICIB",
        )
        assertLegit(
            "Dear Customer, your SBI A/c XX7890 is debited for Rs.2,000.00 on 02-Jan-27. " +
                "Avl Bal Rs.15,000.00. Visit https://onlinesbi.sbi/ for details.",
            "SBIBNK",
        )
        assertLegit(
            "Axis Bank: Rs.3,500.00 debited from A/c XX4321 on 02-Jan-27. " +
                "Available Balance: Rs.22,100.00. Know your balance at https://www.axisbank.com/balance-enquiry",
            "AXISBK",
        )
        assertLegit(
            "Axis Bank: Your A/c XX4321 statement for Dec-26 is ready. View at https://www.axisbank.com/statement",
            "VM-AXISBK-T",
        )
        assertLegit(
            "Kotak Credit Card payment of Rs.12,500 is due on 10-Jan-27. " +
                "Pay now at https://www.kotak.com/pay-credit-card",
            "KOTAKB",
        )
        assertLegit(
            "HDFC Bank credit card bill payment of Rs.8,900 is due on 15-Jan-27. " +
                "Pay at https://www.hdfcbank.com/personal/pay-credit-card",
            "VM-HDFCBK-S",
        )
    }

    @Test
    fun normalBankKycRemindersAndBillsWithOfficialLinksAreNotSpam() {
        assertLegit(
            "Dear Customer, please update your KYC at https://www.kotak.com/personal/kyc " +
                "or visit your nearest branch. -Kotak Bank",
            "AD-KOTAKB-T",
        )
        assertLegit(
            "HDFC Bank: Your KYC is due for periodic update. Complete it at " +
                "https://www.hdfcbank.com/personal/kyc-update",
            "VM-HDFCBK-T",
        )
        assertLegit(
            "Maharashtra electricity bill due: Rs.1,240 payable by 15-Jan-27. " +
                "Pay at https://www.mahadiscom.in/pay-bill",
            "AD-MAHAD-S",
        )
        assertLegit(
            "SBI: Your electricity bill payment of Rs.1,240 was received. Thank you. " +
                "View receipt at https://www.onlinesbi.sbi/",
            "VM-SBIBNK-S",
        )
        assertLegit(
            "HDFC Bank A/c XX4321 balance is Rs.18,420.00 as on 02-Jan-27. " +
                "View statement at https://netbanking.hdfcbank.com/netbanking/",
            "HDFCBK",
        )
    }

    @Test
    fun otpAlertsFromBanksAreNotSpam() {
        assertLegit(
            "123456 is your OTP for HDFC Bank NetBanking transaction. Do not share it with anyone. -HDFC Bank",
            "VM-HDFCBK-T",
        )
        assertLegit(
            "Your one time password is 482913 for ICICI Bank login. Do not share this OTP with anyone.",
            "ICICIB",
        )
        assertLegit(
            "Use 731204 as OTP for Axis Bank UPI transaction. Never share it with anyone.",
            "AXISBK",
        )
    }

    @Test
    fun bankTemplateWithPhishingLinkStillFlags() {
        val axis = engine.classify(
            "Dear Customer, Rs.25,000.00 debited from A/c XX1234 on 19-May-26. Verify now: http://axisbank-verify.in/login",
            "VM-AXISBK-T",
        )
        assertTrue(axis.ruleSpam)
        assertTrue(axis.spamSuspected)
        assertTrue(axis.reasons.contains("high_risk_url"))
        assertTrue(axis.reasons.contains("risky_url_with_context"))
        assertFalse(axis.modelSpam)

        val hdfc = engine.classify(
            "HDFC Bank: Unusual login detected on your account. Verify your identity: http://hdfcbank-secure.xyz",
            "VM-HDFCBK-T",
        )
        assertTrue(hdfc.ruleSpam)
        assertTrue(hdfc.spamSuspected)
        assertTrue(hdfc.reasons.contains("high_risk_url"))
        assertFalse(hdfc.modelSpam)

        val kyc = engine.classify(
            "Dear customer, your KYC will expire today. Update now http://sbi-kyc-update.in or account blocked.",
            "AD-SBIBNK-T",
        )
        assertTrue(kyc.ruleSpam)
        assertTrue(kyc.spamSuspected)
        assertTrue(kyc.reasons.contains("kyc_link_scam"))

        val short = engine.classify(
            "Rs.4,500.00 debited from A/c XX1234. Avl Bal: Rs.27,840.50. -HDFC Bank click here - tinyurl.cc/scam",
            "VM-HDFCBK-T",
        )
        assertTrue(short.ruleSpam)
        assertTrue(short.spamSuspected)
        assertTrue(short.reasons.contains("risky_url_with_context"))
    }

    @Test
    fun nonBankScamsStillFlagWhileRiskyBankLinksStayRuleOnly() {
        assertSpam(
            "Dear Customer, your OTP 482913 is required to complete KYC. " +
                "Please share it with our executive on 9876543210 or you will lose access.",
            "VM-HDFCBK-T",
            "otp_share_request",
        )
        assertSpam(
            "Complete KYC update or account will be blocked: http://sbi-kyc-update.in",
            "AD-SBI-S",
            "kyc_link_scam",
        )
        assertSpam(
            "Instant loan of Rs.5,00,000 approved without documents. Click http://quick-loan-apply.xyz and pay Rs.999 processing fee.",
            "AD-LOAN-P",
            "loan_scam",
        )
        assertSpam(
            "India Post: Your parcel is held at customs due to unpaid fee of Rs.25. Pay now: http://indiapost-redelivery.xyz/pay",
            "AD-IPOSIN-S",
            "delivery_scam",
        )
        assertSpam(
            "Flipkart: Your refund is on hold. Verify your account: http://flipkart-refund.top/verify",
            "AD-FLPKRT-S",
            "refund_scam",
        )
        assertSpam(
            "FREE entry to win £1000! Text WIN to 87121 to receive entry",
            "",
            "prize_scam",
        )
    }

    private fun assertSpam(body: String, sender: String, expectedReason: String) {
        val result = engine.classify(body, sender)
        assertTrue("expected rule spam for: $body", result.ruleSpam)
        assertTrue("expected $expectedReason in ${result.reasons} for: $body", result.reasons.contains(expectedReason))
        assertTrue("expected suspected spam for: $body", result.spamSuspected)
        assertFalse("rule-flagged message must not also be model-flagged", result.modelSpam)
    }
}
