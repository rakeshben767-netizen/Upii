package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.UserProfile
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnErrorContainer
import com.example.ui.theme.OnMintContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyDisclosureSheet(
    profile: UserProfile?,
    onDisconnectGmail: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }
    val bank = profile?.parsedBank
    val connected = (profile?.gmailConnectionState ?: "DISCONNECTED") != "DISCONNECTED"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Privacy & Gmail Access", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("privacy_close_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close privacy page")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Surface(
                        color = MintContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = OnMintContainer, modifier = Modifier.size(32.dp))
                            Column {
                                Text("Minimal Read-Only Access", style = MaterialTheme.typography.titleMedium, color = OnMintContainer, fontWeight = FontWeight.Bold)
                                Text("Scope: gmail.readonly • Zero send/delete permissions", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), color = OnMintContainer)
                            }
                        }
                    }
                }

                item {
                    PrivacyItemCard(
                        icon = Icons.Outlined.MarkEmailRead,
                        title = "What we read",
                        body = if (bank != null) {
                            "Only new bank credit alert emails sent from ${bank.displayName}'s allowlisted sender address(es): ${bank.senderAddresses.joinToString(", ")}, and only while a payment is pending."
                        } else {
                            "Only new bank credit alert emails from your selected bank's official sender addresses while a payment is pending."
                        }
                    )
                }

                item {
                    PrivacyItemCard(
                        icon = Icons.Outlined.CheckCircle,
                        title = "Data extracted",
                        body = "1) Exact credited INR amount\n2) 12-digit UTR / UPI reference number\n3) Email arrival timestamp\n4) DKIM authentication header matching your bank's domain (${bank?.dkimDomain ?: "bank domain"})."
                    )
                }

                item {
                    PrivacyItemCard(
                        icon = Icons.Outlined.Block,
                        title = "What we NEVER do",
                        body = "• We never read personal, OTP, family, or promotional emails.\n• We never send, edit, archive, or delete emails.\n• We never store full email bodies or sell data.\n• We never request Android READ_SMS or broad storage permissions."
                    )
                }

                item {
                    PrivacyItemCard(
                        icon = Icons.Outlined.Lock,
                        title = "Token storage & security",
                        body = "Gmail OAuth refresh tokens belong strictly on your backend server encrypted with AES-256 / Cloud KMS (never inside the Android APK). Every Firestore user record is strictly isolated so each seller sees only their own data."
                    )
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = if (connected) ErrorContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (connected) "Gmail Connected: ${profile?.gmailConnectedEmail}" else "Gmail Status: Disconnected",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (connected) OnErrorContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "You can disconnect Gmail anytime. Disconnecting clears your email link in Firestore immediately; also revoke the app at myaccount.google.com/permissions for full OAuth revocation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (connected) {
                                OutlinedButton(
                                    onClick = onDisconnectGmail,
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("privacy_disconnect_gmail_btn")
                                ) {
                                    Icon(Icons.Outlined.LinkOff, contentDescription = null, tint = ErrorCrimson)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Disconnect Gmail", color = ErrorCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyItemCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
