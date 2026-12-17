package com.example

import com.example.monetization.InterstitialDecision
import com.example.monetization.MonetizationCatalog
import com.example.monetization.MonetizationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonetizationPolicyTest {

    @Test
    fun bannerAds_hiddenForProSubscriber_shownForFreeUser() {
        assertTrue(MonetizationPolicy.shouldShowBannerAds(isProSubscriber = false))
        assertFalse(MonetizationPolicy.shouldShowBannerAds(isProSubscriber = true))
    }

    @Test
    fun postExportInterstitial_respectsProRewardPassesAndCooldown() {
        assertEquals(
            InterstitialDecision.SKIP_PRO,
            MonetizationPolicy.evaluatePostExportInterstitial(
                isProSubscriber = true,
                rewardedPasses = 0,
                completedExportsInSession = 1,
                nowMs = 100_000L,
                lastInterstitialShownMs = 0L
            )
        )

        assertEquals(
            InterstitialDecision.CONSUME_REWARD_PASS,
            MonetizationPolicy.evaluatePostExportInterstitial(
                isProSubscriber = false,
                rewardedPasses = 2,
                completedExportsInSession = 1,
                nowMs = 100_000L,
                lastInterstitialShownMs = 0L
            )
        )

        assertEquals(
            InterstitialDecision.SHOW_AD,
            MonetizationPolicy.evaluatePostExportInterstitial(
                isProSubscriber = false,
                rewardedPasses = 0,
                completedExportsInSession = 1,
                nowMs = 100_000L,
                lastInterstitialShownMs = 0L
            )
        )

        assertEquals(
            InterstitialDecision.COOLDOWN_ACTIVE,
            MonetizationPolicy.evaluatePostExportInterstitial(
                isProSubscriber = false,
                rewardedPasses = 0,
                completedExportsInSession = 2,
                nowMs = 120_000L,
                lastInterstitialShownMs = 100_000L
            )
        )

        assertEquals(
            InterstitialDecision.SHOW_AD,
            MonetizationPolicy.evaluatePostExportInterstitial(
                isProSubscriber = false,
                rewardedPasses = 0,
                completedExportsInSession = 2,
                nowMs = 170_000L,
                lastInterstitialShownMs = 100_000L
            )
        )
    }

    @Test
    fun sampleTestAdDetector_identifiesGoogleSampleVsLiveIds() {
        assertTrue(MonetizationPolicy.isUsingGoogleSampleTestIds("ca-app-pub-3940256099942544~3347511713"))
        assertFalse(MonetizationPolicy.isUsingGoogleSampleTestIds("ca-app-pub-1234567890123456~9876543210"))
        assertTrue(MonetizationCatalog.allSubscriptionProductIds.contains(MonetizationCatalog.SUB_PRO_MONTHLY))
    }
}
