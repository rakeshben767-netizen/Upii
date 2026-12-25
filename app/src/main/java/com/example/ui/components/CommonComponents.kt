package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.PaymentSession
import com.example.data.SessionState
import com.example.domain.PayLiteEngine
import com.example.domain.QrCodeGenerator
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberReview
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoBlueContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnInfoBlueContainer
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

@Composable
fun StatusPill(
    state: SessionState,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) = when (state) {
        SessionState.PAID, SessionState.RECONCILED -> MintContainer to OnMintContainer
        SessionState.UNDER_REVIEW, SessionState.QUEUED, SessionState.PROCESSING -> AmberContainer to OnAmberContainer
        SessionState.ACTIVE, SessionState.COD_PLACED, SessionState.CREATED -> InfoBlueContainer to OnInfoBlueContainer
        SessionState.FAILED, SessionState.EXPIRED, SessionState.CANCELLED -> ErrorContainer to OnErrorContainer
        SessionState.REFUND_NOTED -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = state.label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun InfoBanner(
    text: String,
    icon: ImageVector = Icons.Outlined.WarningAmber,
    containerColor: Color = AmberContainer,
    contentColor: Color = OnAmberContainer,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Text(text = text, style = MaterialTheme.typography.bodySmall, color = contentColor)
        }
    }
}

@Composable
fun KpiCard(
    title: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun QrCodeCard(
    upiUri: String,
    payeeName: String,
    amountPaise: Long,
    onShareQr: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 216,
) {
    val bitmap = remember(upiUri) {
        QrCodeGenerator.renderBitmap(content = upiUri, targetSizePx = 640)
    }
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "UPI QR code for $payeeName",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size((sizeDp - 12).dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = payeeName,
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFF0F172A)
            )
            Text(
                text = PayLiteEngine.formatInr(amountPaise),
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                color = Color(0xFF047857)
            )
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { onShareQr(bitmap) }) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save / Share QR")
            }
        }
    }
}

@Composable
fun LoadingStateView(message: String = "Syncing with PayLite...") {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(40.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(strokeWidth = 3.dp)
            Spacer(Modifier.height(12.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Outlined.ReceiptLong,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = CircleShape,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ErrorStateView(message: String) {
    InfoBanner(
        text = message,
        containerColor = ErrorContainer,
        contentColor = OnErrorContainer,
        modifier = Modifier.padding(16.dp)
    )
}

@Composable
fun ReceiptDialog(
    session: PaymentSession,
    appName: String,
    disclaimerLabel: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val receiptText = remember(session, appName) { PayLiteEngine.buildReceiptText(session, appName) }
    val receiptNo = session.receiptNumber.ifBlank { PayLiteEngine.generateReceiptNumber(session.orderId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (session.parsedState in setOf(SessionState.PAID, SessionState.RECONCILED)) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("$appName Receipt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = receiptNo,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                ReceiptRow("Order ID", session.orderId)
                ReceiptRow("Item", session.productTitle)
                ReceiptRow("Amount", PayLiteEngine.formatInr(session.amountPaise))
                ReceiptRow("Mode", session.mode)
                ReceiptRow("Status", session.parsedState.label)
                if (session.utr.isNotBlank()) ReceiptRow("UTR", session.utr)
                ReceiptRow("Payee", session.payeeName)
                ReceiptRow("UPI ID", session.merchantUpiId)
                HorizontalDivider()
                InfoBanner(
                    text = disclaimerLabel,
                    containerColor = AmberContainer,
                    contentColor = OnAmberContainer
                )
            }
        },
        confirmButton = {
            Button(onClick = { ShareHelper.sharePlainText(context, "$appName Receipt $receiptNo", receiptText) }) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Receipt")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

val SessionStatusAccent: Color
    @Composable get() = AmberReview
val SessionInfoAccent: Color
    @Composable get() = InfoBlue
val SessionErrorAccent: Color
    @Composable get() = ErrorCrimson
