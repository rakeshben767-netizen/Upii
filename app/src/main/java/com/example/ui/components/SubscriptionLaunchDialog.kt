package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MerchantSettings
import com.example.data.TRIAL_MAX_LINKS
import com.example.data.UserProfile
import com.example.data.YEARLY_PLAN_PAISE
import com.example.domain.PayLiteEngine
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoft
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnGoldSoft
import com.example.ui.theme.OnMintContainer
import com.example.util.ShareHelper

/**
 * Radiant, high-impact subscription modal shown once on app launch for non-active users,
 * just like popular commercial apps, with a clean free-continue option.
 */
@Composable
fun SubscriptionLaunchDialog(
    profile: UserProfile?,
    settings: MerchantSettings,
    onDismiss: () -> Unit,
    onSubmitUtr: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var showUtrStep by remember { mutableStateOf(false) }
    var utr by remember { mutableStateOf("") }
    val usedCount = (profile?.trialLinksUsed ?: 0L).coerceAtLeast(0L)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp,
            border = BorderStroke(1.5.dp, GoldBright.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("subscription_launch_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Glossy Radiant Emerald-Gold Hero Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(DeepEmerald, EmeraldPrimary, Color(0xFF065F46))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("sub_dialog_close_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close subscription offer",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(GoldBright, GoldPrimary))
                                )
                        ) {
                            Icon(
                                Icons.Rounded.WorkspacePremium,
                                contentDescription = "PayLite PRO",
                                tint = DeepEmerald,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = GoldSoft,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(14.dp))
                                Text(
                                    "PAYLITE PRO • 0% COMMISSION",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = OnGoldSoft
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "₹499",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 44.sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "Poora Saal (365 Days) • Zero Transaction Fee",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = EmeraldBright,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Body Benefits & CTA
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProBenefitRow("Unlimited Payment Links & Store QRs (Random + Fixed)")
                    ProBenefitRow("Dynamic Multi-Price Website & App Code (₹250, ₹376, ₹600...)")
                    ProBenefitRow("Direct-to-UPI settlement — PayLite never holds your funds")
                    ProBenefitRow("DKIM-verified bank alert matching & 13 Indian languages")

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = {
                            val uri = PayLiteEngine.buildUpiDeepLink(
                                settings.upiId,
                                settings.payeeName,
                                YEARLY_PLAN_PAISE,
                                "PAYLITE499"
                            )
                            val launched = ShareHelper.launchUpiApp(context, uri)
                            if (!launched) {
                                onToast("Pay ₹499 to ${settings.upiId} in your UPI app")
                            }
                            showUtrStep = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("sub_dialog_pay_btn")
                    ) {
                        Text(
                            "Activate Pro • ₹499 / Year",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    }

                    AnimatedVisibility(visible = showUtrStep) {
                        Surface(
                            color = MintContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Paid ₹499 to ${settings.upiId}? Enter 12-digit UTR to activate:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnMintContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedTextField(
                                    value = utr,
                                    onValueChange = { utr = it.filter(Char::isDigit).take(12) },
                                    label = { Text("12-digit UTR") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth().testTag("sub_dialog_utr_input")
                                )
                                Button(
                                    onClick = {
                                        onSubmitUtr(utr)
                                        utr = ""
                                        onDismiss()
                                    },
                                    enabled = PayLiteEngine.isValidUtr(utr),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepEmerald),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("Submit UTR for Activation", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showUtrStep = !showUtrStep }) {
                            Text(
                                if (showUtrStep) "Hide UTR box" else "Already paid? Enter UTR",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldPrimary
                            )
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp).testTag("sub_dialog_skip_btn")
                        ) {
                            Text("Free ($usedCount/$TRIAL_MAX_LINKS)", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Text(
                        "Hum payment gateway nahi hain. Payment apne bank mein zaroor check karein.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ProBenefitRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = EmeraldPrimary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
