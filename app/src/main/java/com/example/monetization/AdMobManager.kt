package com.example.monetization

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Log
import com.example.R
import com.example.data.preferences.SettingsRepository
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import com.google.android.libraries.ads.mobile.sdk.rewarded.OnUserEarnedRewardListener
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardItem
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAd
import com.google.android.libraries.ads.mobile.sdk.rewarded.RewardedAdEventCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class AdMobStatus(
    val isInitialized: Boolean = false,
    val isUsingSampleTestAds: Boolean = true,
    val bannerUnitId: String = "",
    val interstitialUnitId: String = "",
    val rewardedUnitId: String = "",
    val appId: String = "",
    val impressionsThisSession: Int = 0,
    val lastAdError: String? = null
)

class AdMobManager(
    context: Context,
    private val settingsRepository: SettingsRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val initialized = AtomicBoolean(false)

    private val appId: String = appContext.getString(R.string.admob_app_id)
    val bannerUnitId: String = appContext.getString(R.string.admob_banner_unit_id)
    val interstitialUnitId: String = appContext.getString(R.string.admob_interstitial_unit_id)
    val rewardedUnitId: String = appContext.getString(R.string.admob_rewarded_unit_id)

    private val _status = MutableStateFlow(
        AdMobStatus(
            isInitialized = false,
            isUsingSampleTestAds = MonetizationPolicy.isUsingGoogleSampleTestIds(appId),
            bannerUnitId = bannerUnitId,
            interstitialUnitId = interstitialUnitId,
            rewardedUnitId = rewardedUnitId,
            appId = appId
        )
    )
    val status: StateFlow<AdMobStatus> = _status.asStateFlow()

    private var cachedInterstitialAd: InterstitialAd? = null
    private var isInterstitialLoading = false
    private var isRewardedLoading = false
    private var completedExportsInSession = 0
    private var lastInterstitialShownMs = 0L

    fun initializeIfNeeded(isProSubscriber: Boolean) {
        if (isProSubscriber || isEmulatorEnvironment()) {
            cachedInterstitialAd = null
            return
        }
        if (initialized.getAndSet(true)) {
            return
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    MobileAds.initialize(
                        appContext,
                        InitializationConfig.Builder(appId).build()
                    ) {
                        scope.launch {
                            _status.update { it.copy(isInitialized = true, lastAdError = null) }
                        }
                    }
                }
            }.onFailure { error ->
                Log.w(TAG, "MobileAds initialization deferred/failed: ${error.message}")
                _status.update { it.copy(lastAdError = error.localizedMessage) }
            }
        }
    }

    fun onSubscriptionStatusChanged(isProSubscriber: Boolean) {
        if (isProSubscriber) {
            cachedInterstitialAd = null
        }
    }

    fun warmInterstitialIfNeeded(isProSubscriber: Boolean) {
        if (isProSubscriber || !_status.value.isInitialized || cachedInterstitialAd != null || isInterstitialLoading) {
            return
        }
        isInterstitialLoading = true
        InterstitialAd.load(
            AdRequest.Builder(interstitialUnitId).build(),
            object : AdLoadCallback<InterstitialAd> {
                override fun onAdLoaded(ad: InterstitialAd) {
                    isInterstitialLoading = false
                    cachedInterstitialAd = ad
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    isInterstitialLoading = false
                    cachedInterstitialAd = null
                    _status.update { it.copy(lastAdError = adError.message) }
                }
            }
        )
    }

    fun recordBannerImpression() {
        _status.update { it.copy(impressionsThisSession = it.impressionsThisSession + 1) }
    }

    fun recordBannerError(message: String) {
        _status.update { it.copy(lastAdError = message) }
    }

    fun onExportCompleted(
        activity: Activity?,
        isProSubscriber: Boolean,
        rewardedPasses: Int,
        onPassConsumed: () -> Unit = {}
    ) {
        completedExportsInSession += 1
        val now = System.currentTimeMillis()
        val decision = MonetizationPolicy.evaluatePostExportInterstitial(
            isProSubscriber = isProSubscriber,
            rewardedPasses = rewardedPasses,
            completedExportsInSession = completedExportsInSession,
            nowMs = now,
            lastInterstitialShownMs = lastInterstitialShownMs
        )
        when (decision) {
            InterstitialDecision.SKIP_PRO,
            InterstitialDecision.COOLDOWN_ACTIVE -> Unit
            InterstitialDecision.CONSUME_REWARD_PASS -> {
                scope.launch {
                    if (settingsRepository.consumeRewardedPass()) {
                        onPassConsumed()
                    }
                }
            }
            InterstitialDecision.SHOW_AD -> {
                if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                    showInterstitial(activity)
                }
            }
        }
    }

    private fun showInterstitial(activity: Activity) {
        val ready = cachedInterstitialAd
        if (ready != null) {
            cachedInterstitialAd = null
            presentInterstitial(activity, ready)
            return
        }
        if (!_status.value.isInitialized || isInterstitialLoading) return
        isInterstitialLoading = true
        InterstitialAd.load(
            AdRequest.Builder(interstitialUnitId).build(),
            object : AdLoadCallback<InterstitialAd> {
                override fun onAdLoaded(ad: InterstitialAd) {
                    isInterstitialLoading = false
                    scope.launch {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            presentInterstitial(activity, ad)
                        } else {
                            cachedInterstitialAd = ad
                        }
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    isInterstitialLoading = false
                    _status.update { it.copy(lastAdError = adError.message) }
                }
            }
        )
    }

    private fun presentInterstitial(activity: Activity, ad: InterstitialAd) {
        ad.adEventCallback = object : InterstitialAdEventCallback {
            override fun onAdImpression() {
                lastInterstitialShownMs = System.currentTimeMillis()
                _status.update { it.copy(impressionsThisSession = it.impressionsThisSession + 1) }
            }

            override fun onAdDismissedFullScreenContent() {
                warmInterstitialIfNeeded(isProSubscriber = false)
            }

            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                _status.update { it.copy(lastAdError = fullScreenContentError.message) }
            }
        }
        ad.show(activity)
    }

    fun showRewardedAdForPass(
        activity: Activity?,
        onRewardEarned: (Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onStatusMessage("Open from active screen to watch a rewarded ad.")
            return
        }
        if (isEmulatorEnvironment()) {
            onStatusMessage("Rewarded video ads run on Google Play devices; use Pro Plan or emulator tools for testing.")
            return
        }
        if (!_status.value.isInitialized) {
            onStatusMessage("Ad SDK is initializing. Please try again in a moment.")
            return
        }
        if (isRewardedLoading) {
            onStatusMessage("Loading rewarded ad...")
            return
        }
        isRewardedLoading = true
        onStatusMessage("Loading rewarded ad...")
        RewardedAd.load(
            AdRequest.Builder(rewardedUnitId).build(),
            object : AdLoadCallback<RewardedAd> {
                override fun onAdLoaded(ad: RewardedAd) {
                    isRewardedLoading = false
                    scope.launch {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            presentRewardedAd(activity, ad, onRewardEarned, onStatusMessage)
                        }
                    }
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    isRewardedLoading = false
                    _status.update { it.copy(lastAdError = adError.message) }
                    onStatusMessage("Rewarded ad unavailable: ${adError.message}")
                }
            }
        )
    }

    private fun presentRewardedAd(
        activity: Activity,
        ad: RewardedAd,
        onRewardEarned: (Int) -> Unit,
        onStatusMessage: (String) -> Unit
    ) {
        ad.adEventCallback = object : RewardedAdEventCallback {
            override fun onAdImpression() {
                _status.update { it.copy(impressionsThisSession = it.impressionsThisSession + 1) }
            }

            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                onStatusMessage("Could not display rewarded ad: ${fullScreenContentError.message}")
            }
        }
        ad.show(
            activity,
            OnUserEarnedRewardListener { _: RewardItem ->
                val passes = MonetizationCatalog.REWARD_PASSES_PER_AD
                scope.launch {
                    settingsRepository.addRewardedPasses(passes)
                    onRewardEarned(passes)
                }
            }
        )
    }

    companion object {
        private const val TAG = "AdMobManager"

        fun isEmulatorEnvironment(): Boolean {
            val fingerprint = Build.FINGERPRINT.orEmpty()
            val model = Build.MODEL.orEmpty()
            val manufacturer = Build.MANUFACTURER.orEmpty()
            val brand = Build.BRAND.orEmpty()
            val device = Build.DEVICE.orEmpty()
            val product = Build.PRODUCT.orEmpty()
            val hardware = Build.HARDWARE.orEmpty()
            return fingerprint.startsWith("generic", ignoreCase = true) ||
                fingerprint.startsWith("unknown", ignoreCase = true) ||
                fingerprint.contains("emulator", ignoreCase = true) ||
                fingerprint.equals("robolectric", ignoreCase = true) ||
                model.contains("google_sdk", ignoreCase = true) ||
                model.contains("Emulator", ignoreCase = true) ||
                model.contains("Android SDK built for", ignoreCase = true) ||
                manufacturer.contains("Genymotion", ignoreCase = true) ||
                hardware.contains("goldfish", ignoreCase = true) ||
                hardware.contains("ranchu", ignoreCase = true) ||
                (brand.startsWith("generic", ignoreCase = true) && device.startsWith("generic", ignoreCase = true)) ||
                product.contains("sdk", ignoreCase = true) ||
                product.contains("emulator", ignoreCase = true)
        }
    }
}
