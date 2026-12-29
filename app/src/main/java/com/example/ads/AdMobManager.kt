package com.example.ads

import android.app.Activity
import android.content.Context
import com.example.data.model.AuraWallsConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Manages AdMob initialization and Interstitial ad preloading.
 * Strictly NO App Open Ads and NO Exit Ads.
 */
object AdMobManager {
    @Volatile
    private var isInitialized = false

    @Volatile
    private var isLoading = false

    private var interstitialAd: InterstitialAd? = null

    fun initialize(context: Context) {
        if (isInitialized) return
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            MobileAds.initialize(appContext) {
                isInitialized = true
                CoroutineScope(Dispatchers.Main).launch {
                    preloadInterstitial(appContext)
                }
            }
        }
    }

    fun preloadInterstitial(context: Context) {
        if (isLoading || interstitialAd != null) return
        isLoading = true
        val appContext = context.applicationContext
        val request = AdRequest.Builder().build()

        InterstitialAd.load(
            appContext,
            AuraWallsConfig.ADMOB_INTERSTITIAL_UNIT_ID,
            request,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isLoading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    isLoading = false
                }
            }
        )
    }

    fun showInterstitialIfReady(
        activity: Activity?,
        context: Context,
        onComplete: () -> Unit = {}
    ) {
        val ad = interstitialAd
        if (activity == null || activity.isFinishing || activity.isDestroyed || ad == null) {
            preloadInterstitial(context)
            onComplete()
            return
        }

        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(context)
                onComplete()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                preloadInterstitial(context)
                onComplete()
            }
        }
        ad.show(activity)
    }
}
