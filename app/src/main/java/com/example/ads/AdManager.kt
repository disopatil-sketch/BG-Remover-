package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AdManager {
    private const val TAG = "AdManager"

    // Official Google AdMob sample/test unit IDs
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var initRequested = false
    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null

    fun initialize(context: Context) {
        if (initRequested) return
        initRequested = true
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                MobileAds.initialize(appContext) {
                    _isInitialized.value = true
                    Log.d(TAG, "MobileAds initialized")
                    scope.launch(Dispatchers.Main) {
                        loadInterstitial(appContext)
                        loadRewarded(appContext)
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "MobileAds init error", e)
            }
        }
    }

    fun loadInterstitial(context: Context) {
        if (!_isInitialized.value) return
        runCatching {
            val request = AdRequest.Builder().build()
            InterstitialAd.load(
                context,
                INTERSTITIAL_AD_UNIT_ID,
                request,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialAd = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w(TAG, "Interstitial failed to load: ${error.message}")
                        interstitialAd = null
                    }
                }
            )
        }.onFailure { e ->
            Log.w(TAG, "Interstitial load error", e)
        }
    }

    fun showInterstitialIfReady(
        activity: Activity?,
        isPremium: Boolean,
        onComplete: () -> Unit
    ) {
        if (isPremium || activity == null) {
            onComplete()
            return
        }
        val ad = interstitialAd
        if (ad == null) {
            loadInterstitial(activity.applicationContext)
            onComplete()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                loadInterstitial(activity.applicationContext)
                onComplete()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                onComplete()
            }
        }
        ad.show(activity)
    }

    fun loadRewarded(context: Context) {
        if (!_isInitialized.value) return
        runCatching {
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                context,
                REWARDED_AD_UNIT_ID,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w(TAG, "Rewarded failed to load: ${error.message}")
                        rewardedAd = null
                    }
                }
            )
        }.onFailure { e ->
            Log.w(TAG, "Rewarded load error", e)
        }
    }

    fun showRewardedAd(
        activity: Activity?,
        onRewardEarned: () -> Unit,
        onUnavailableOrClosed: (String?) -> Unit
    ) {
        if (activity == null) {
            onUnavailableOrClosed("Activity unavailable")
            return
        }
        val ad = rewardedAd
        if (ad == null) {
            loadRewarded(activity.applicationContext)
            onUnavailableOrClosed("Rewarded ad is loading. Try again in a moment.")
            return
        }
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                loadRewarded(activity.applicationContext)
                if (!earned) onUnavailableOrClosed(null)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                onUnavailableOrClosed(adError.message)
            }
        }
        ad.show(activity) {
            earned = true
            onRewardEarned()
        }
    }
}

@Composable
fun AdBannerBar(
    isPremium: Boolean,
    modifier: Modifier = Modifier
) {
    if (isPremium) return
    val adsReady by AdManager.isInitialized.collectAsState()
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val adWidthDp = ((context.resources.displayMetrics.widthPixels / density).toInt()).coerceAtLeast(320)

    val adView = remember(context, adsReady) {
        if (!adsReady) {
            null
        } else {
            runCatching {
                AdView(context).apply {
                    adUnitId = AdManager.BANNER_AD_UNIT_ID
                    setAdSize(AdSize.getLargeAnchoredAdaptiveBannerAdSize(context, adWidthDp))
                    loadAd(AdRequest.Builder().build())
                }
            }.getOrNull()
        }
    }

    DisposableEffect(adView) {
        onDispose { adView?.destroy() }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Ad",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(4.dp)
        )
        if (adView != null) {
            AndroidView(
                factory = { adView },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
