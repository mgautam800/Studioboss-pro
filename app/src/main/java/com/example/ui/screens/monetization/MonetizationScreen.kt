package com.example.ui.screens.monetization

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.StudioSettings
import com.example.monetization.AdMobManager
import com.example.monetization.BillingConnectionStatus
import com.example.monetization.BillingManager
import com.example.monetization.MonthlyPlanUiItem
import com.example.ui.components.StudioGradientButton
import com.example.ui.components.StudioTopBar
import com.example.ui.components.findActivity
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioViolet
import kotlinx.coroutines.launch

@Composable
fun MonetizationScreen(
    billingManager: BillingManager,
    adMobManager: AdMobManager,
    settings: StudioSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val billingState by billingManager.uiState.collectAsStateWithLifecycle()
    val adStatus by adMobManager.status.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isProActive = settings.isProSubscriber || billingState.isProActive

    LaunchedEffect(Unit) {
        billingManager.connectAndSync()
    }

    LaunchedEffect(billingState.statusMessage) {
        val msg = billingState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            billingManager.clearStatusMessage()
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopBar(
                title = "Pro Plans & Monetization",
                subtitle = "Monthly Subscriptions • Google AdMob",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Current Entitlement Summary
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(
                    1.dp,
                    if (isProActive) StudioEmerald.copy(alpha = 0.7f) else StudioViolet.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isProActive) Icons.Default.Verified else Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                tint = if (isProActive) StudioEmerald else StudioAmber,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isProActive) "StudioBoss Pro Active" else "Free Ad-Supported Tier",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isProActive) {
                                        "Active SKU: ${settings.activeSubscriptionProductId.ifBlank { billingState.activeProductId }}"
                                    } else {
                                        "Ad-Free Export Passes: ${settings.rewardedAdFreePasses}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = (if (isProActive) StudioEmerald else StudioCyan).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (isProActive) "AD-FREE" else "ADS ON",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isProActive) StudioEmerald else StudioCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { billingManager.restorePurchases() },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("billing_restore_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore Plan")
                        }
                        OutlinedButton(
                            onClick = { billingManager.openPlayStoreSubscriptionCenter(context) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("billing_manage_play_btn")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Manage Play")
                        }
                    }
                }
            }

            // Monthly Subscription Plans
            Text(
                text = "Monthly Subscription Plans",
                style = MaterialTheme.typography.titleLarge
            )

            billingState.plans.forEach { plan ->
                MonthlyPlanCard(
                    plan = plan,
                    isBusy = billingState.isBusy,
                    onSubscribeClick = {
                        billingManager.launchSubscriptionCheckout(activity, plan.spec.productId)
                    }
                )
            }

            if (!billingState.diagnosticNote.isNullOrBlank()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, StudioAmber.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(
                            text = "Google Play Billing Status (${billingState.connectionStatus.name})",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioAmber
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = billingState.diagnosticNote.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Rewarded Ad Pass Option for Free Users
            if (!isProActive) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = null,
                                tint = StudioCyan,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Earn Free Ad-Free Export Passes", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Watch one short Rewarded Ad to unlock +2 post-export ad-free passes.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                adMobManager.showRewardedAdForPass(
                                    activity = activity,
                                    onRewardEarned = { gained ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Earned +$gained ad-free export passes!")
                                        }
                                    },
                                    onStatusMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioCyan,
                                contentColor = androidx.compose.ui.graphics.Color(0xFF06131C)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("watch_rewarded_ad_btn")
                        ) {
                            Icon(Icons.Default.AdsClick, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Watch Rewarded Ad (+2 Passes)")
                        }
                    }
                }
            }

            // Publisher AdMob Revenue Diagnostics Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.MonetizationOn,
                            contentDescription = null,
                            tint = StudioEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("AdMob Revenue Engine (Android AdSense)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Android apps monetize through Google AdMob (connected to your AdSense/AdMob payout account). Banner, post-export Interstitial, and Rewarded video units are wired.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Mode: ${if (adStatus.isUsingSampleTestAds) "Google Sample Test Ads (Safe for Dev)" else "Live Publisher Ad Units"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (adStatus.isUsingSampleTestAds) StudioAmber else StudioEmerald
                    )
                    Text(
                        text = "SDK Ready: ${adStatus.isInitialized} • Session Impressions: ${adStatus.impressionsThisSession}",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioCyan
                    )
                    Text(
                        text = "App ID: ${adStatus.appId}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Play Billing: ${
                            when (billingState.connectionStatus) {
                                BillingConnectionStatus.CONNECTED -> "Connected"
                                BillingConnectionStatus.CONNECTING -> "Connecting..."
                                BillingConnectionStatus.UNAVAILABLE -> "Play Store Unavailable"
                                BillingConnectionStatus.DISCONNECTED -> "Disconnected"
                            }
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MonthlyPlanCard(
    plan: MonthlyPlanUiItem,
    isBusy: Boolean,
    onSubscribeClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.5.dp,
            if (plan.isCurrentActivePlan) StudioEmerald else StudioViolet.copy(alpha = 0.65f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(plan.spec.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        plan.spec.tagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val badgeText = when {
                    plan.isCurrentActivePlan -> "ACTIVE"
                    plan.spec.badge != null -> plan.spec.badge
                    else -> plan.billingPeriodText.uppercase()
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = (if (plan.isCurrentActivePlan) StudioEmerald else StudioViolet).copy(alpha = 0.2f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (plan.isCurrentActivePlan) StudioEmerald else StudioViolet,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = if (!plan.formattedPrice.isNullOrBlank()) {
                    "${plan.formattedPrice} / ${plan.billingPeriodText}"
                } else {
                    "Play Store Monthly Plan • SKU: ${plan.spec.productId}"
                },
                style = MaterialTheme.typography.titleLarge,
                color = StudioCyan
            )

            Spacer(Modifier.height(10.dp))

            plan.spec.benefits.forEach { benefit ->
                Row(
                    modifier = Modifier.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = StudioEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(benefit, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(14.dp))

            StudioGradientButton(
                text = when {
                    plan.isCurrentActivePlan -> "Subscribed (Active)"
                    plan.isPlayStoreSkuReady -> "Subscribe ${plan.formattedPrice ?: "Monthly"}"
                    else -> "Subscribe via Google Play"
                },
                icon = Icons.Default.WorkspacePremium,
                enabled = !isBusy && !plan.isCurrentActivePlan,
                testTag = "subscribe_${plan.spec.productId}",
                onClick = onSubscribeClick
            )
        }
    }
}
