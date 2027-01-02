package com.cleanersms.ui.spam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import com.cleanersms.classifier.SpamWarning
import com.cleanersms.ui.theme.Spacing
import com.cleanersms.ui.theme.SpamDangerContainer
import com.cleanersms.ui.theme.SpamDangerContent
import com.cleanersms.ui.theme.SpamDangerOutline

/**
 * Compact, non-destructive warning shown at the top of a conversation when the local hybrid
 * classifier suspects its latest received message. Text only (no links), with a local
 * "Looks fine" action that remembers the dismissal for this sender + message.
 */
@Composable
fun SuspectedSpamBanner(
    warning: SpamWarning,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissModifier: Modifier = Modifier,
) {
    Surface(
        color = SpamDangerContainer,
        contentColor = SpamDangerContent,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, SpamDangerOutline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = Spacing.Md, top = Spacing.Sm, end = Spacing.Xs, bottom = Spacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = SpamDangerContent,
                modifier = Modifier.size(18.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Spacing.Sm),
            ) {
                Text(
                    stringResource(R.string.spam_suspected),
                    style = MaterialTheme.typography.labelLarge,
                    color = SpamDangerContent,
                )
                Text(
                    spamReasonText(warning.reasons),
                    style = MaterialTheme.typography.bodySmall,
                    color = SpamDangerContent,
                )
            }
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = SpamDangerContent),
                modifier = dismissModifier,
            ) {
                Text(stringResource(R.string.spam_looks_fine))
            }
        }
    }
}

/** Subtle pill on an inbox row whose latest received message is suspected spam. */
@Composable
fun SuspectedSpamBadge(modifier: Modifier = Modifier) {
    Surface(
        color = SpamDangerContainer,
        contentColor = SpamDangerContent,
        shape = MaterialTheme.shapes.extraSmall,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.Xs, vertical = Spacing.Xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = SpamDangerContent,
                modifier = Modifier.size(10.dp),
            )
            Text(
                stringResource(R.string.spam_suspected),
                style = MaterialTheme.typography.labelSmall,
                color = SpamDangerContent,
                modifier = Modifier.padding(start = Spacing.Xxs),
            )
        }
    }
}

@Composable
fun spamReasonText(reasons: List<String>): String {
    val reason = reasons.firstOrNull() ?: "model_spam"
    val res = when (reason) {
        "high_risk_url", "risky_url_with_context" -> R.string.spam_reason_suspicious_link
        "kyc_link_scam" -> R.string.spam_reason_kyc_link
        "utility_link_scam" -> R.string.spam_reason_utility_link
        "delivery_scam" -> R.string.spam_reason_delivery
        "refund_scam" -> R.string.spam_reason_refund
        "loan_scam" -> R.string.spam_reason_loan
        "prize_scam" -> R.string.spam_reason_prize
        "otp_share_request" -> R.string.spam_reason_otp_share
        "upi_pin_request" -> R.string.spam_reason_upi_pin
        "digital_arrest" -> R.string.spam_reason_digital_arrest
        "work_from_home_scam" -> R.string.spam_reason_work_from_home
        "sender_spam_marker" -> R.string.spam_reason_spam_marker
        "model_spam" -> R.string.spam_reason_model
        else -> R.string.spam_reason_generic
    }
    return stringResource(res)
}
