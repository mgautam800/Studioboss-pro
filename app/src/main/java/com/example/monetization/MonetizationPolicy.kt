package com.example.monetization

enum class InterstitialDecision {
    SHOW_AD,
    CONSUME_REWARD_PASS,
    SKIP_PRO,
    COOLDOWN_ACTIVE
}

data class SubscriptionPlanSpec(
    val productId: String,
    val title: String,
    val tagline: String,
    val billingCycleLabel: String,
    val badge: String?,
    val benefits: List<String>
)

object MonetizationCatalog {
    const val SAMPLE_TEST_PUBLISHER_PREFIX = "ca-app-pub-3940256099942544"

    const val SUB_PRO_MONTHLY = "studioboss_pro_monthly"
    const val SUB_CREATOR_MONTHLY = "studioboss_creator_monthly"

    const val REWARD_PASSES_PER_AD = 2
    const val INTERSTITIAL_MIN_COOLDOWN_MS = 60_000L

    val monthlyPlans: List<SubscriptionPlanSpec> = listOf(
        SubscriptionPlanSpec(
            productId = SUB_PRO_MONTHLY,
            title = "StudioBoss Pro Monthly",
            tagline = "100% Ad-Free Creative Workspace",
            billingCycleLabel = "Monthly Auto-Renew",
            badge = "POPULAR",
            benefits = listOf(
                "Removes all Banner & Interstitial ads",
                "Priority 4K UHD & lossless WAV/PNG export presets",
                "Unlimited local project saves & export history",
                "Cancel anytime via Google Play Subscriptions"
            )
        ),
        SubscriptionPlanSpec(
            productId = SUB_CREATOR_MONTHLY,
            title = "Creator Plus Monthly",
            tagline = "Full Pro Suite + Commercial Studio Tier",
            billingCycleLabel = "Monthly Auto-Renew",
            badge = "ALL ACCESS",
            benefits = listOf(
                "Everything in StudioBoss Pro Monthly",
                "Full ad-free AI Photo, Video & Music Studio workflow",
                "Priority support & future cloud preset packs",
                "Cancel anytime via Google Play Subscriptions"
            )
        )
    )

    val allSubscriptionProductIds: List<String> = monthlyPlans.map { it.productId }
}

object MonetizationPolicy {

    fun shouldShowBannerAds(isProSubscriber: Boolean): Boolean = !isProSubscriber

    fun evaluatePostExportInterstitial(
        isProSubscriber: Boolean,
        rewardedPasses: Int,
        completedExportsInSession: Int,
        nowMs: Long,
        lastInterstitialShownMs: Long,
        minCooldownMs: Long = MonetizationCatalog.INTERSTITIAL_MIN_COOLDOWN_MS
    ): InterstitialDecision {
        if (isProSubscriber) return InterstitialDecision.SKIP_PRO
        if (rewardedPasses > 0) return InterstitialDecision.CONSUME_REWARD_PASS
        if (completedExportsInSession <= 0) return InterstitialDecision.COOLDOWN_ACTIVE
        val elapsed = nowMs - lastInterstitialShownMs
        val isFirstOrCadenceHit = completedExportsInSession == 1 || completedExportsInSession % 2 == 0
        return if (isFirstOrCadenceHit && (lastInterstitialShownMs == 0L || elapsed >= minCooldownMs)) {
            InterstitialDecision.SHOW_AD
        } else {
            InterstitialDecision.COOLDOWN_ACTIVE
        }
    }

    fun isUsingGoogleSampleTestIds(appId: String): Boolean {
        return appId.startsWith(MonetizationCatalog.SAMPLE_TEST_PUBLISHER_PREFIX)
    }
}
