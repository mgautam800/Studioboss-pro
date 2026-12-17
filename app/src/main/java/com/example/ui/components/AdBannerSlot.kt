package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.monetization.AdMobManager
import com.example.monetization.MonetizationPolicy
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioViolet
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize
import com.google.android.libraries.ads.mobile.sdk.banner.AdView
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AdBannerSlot(
    adMobManager: AdMobManager,
    isProSubscriber: Boolean,
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!MonetizationPolicy.shouldShowBannerAds(isProSubscriber)) {
        return
    }

    val context = LocalContext.current
    val isPreviewMode = LocalInspectionMode.current
    val adStatus by adMobManager.status.collectAsStateWithLifecycle()
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.coerceIn(300, 460)
    val adView = remember(adStatus.isInitialized) {
        if (adStatus.isInitialized && !isPreviewMode) AdView(context) else null
    }

    DisposableEffect(adView) {
        onDispose {
            val view = adView ?: return@onDispose
            val parent = view.parent
            if (parent is ViewGroup) {
                parent.removeView(view)
            }
            runCatching { view.destroy() }
        }
    }

    LaunchedEffect(adView, screenWidthDp, adMobManager.bannerUnitId, adStatus.isInitialized) {
        val view = adView ?: return@LaunchedEffect
        if (!isPreviewMode && adStatus.isInitialized) {
            runCatching {
                val adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                    context,
                    screenWidthDp - 24
                )
                val adRequest = BannerAdRequest.Builder(adMobManager.bannerUnitId, adSize).build()
                view.loadAd(
                    adRequest,
                    object : AdLoadCallback<BannerAd> {
                        override fun onAdLoaded(ad: BannerAd) {
                            ad.adEventCallback = object : BannerAdEventCallback {
                                override fun onAdImpression() {
                                    adMobManager.recordBannerImpression()
                                }
                            }
                        }

                        override fun onAdFailedToLoad(adError: LoadAdError) {
                            adMobManager.recordBannerError(adError.message)
                        }
                    }
                )
            }.onFailure {
                adMobManager.recordBannerError(it.localizedMessage ?: "Banner load skipped")
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admob_banner_slot"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SPONSORED AD",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onUpgradeClick)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("banner_go_ad_free_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.WorkspacePremium,
                        contentDescription = null,
                        tint = StudioViolet,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Remove Ads • Pro Plan",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (adView != null) {
                    AndroidView(
                        modifier = Modifier.wrapContentSize(),
                        factory = { adView }
                    )
                } else {
                    Text(
                        text = if (isPreviewMode) "Ad Preview" else "StudioBoss Free Tier • Go Ad-Free with Pro",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}
