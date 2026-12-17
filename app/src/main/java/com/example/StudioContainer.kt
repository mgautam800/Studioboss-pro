package com.example

import android.content.Context
import com.example.data.local.StudioDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.AiStudioRepository
import com.example.data.repository.ProjectRepository
import com.example.firebase.CloudStudioRepository
import com.example.monetization.AdMobManager
import com.example.monetization.BillingManager

class StudioContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: StudioDatabase by lazy {
        StudioDatabase.getInstance(appContext)
    }

    val projectRepository: ProjectRepository by lazy {
        ProjectRepository(appContext, database.studioDao())
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }

    val aiRepository: AiStudioRepository by lazy {
        AiStudioRepository()
    }

    val cloudRepository: CloudStudioRepository by lazy {
        CloudStudioRepository(appContext)
    }

    val adMobManager: AdMobManager by lazy {
        AdMobManager(appContext, settingsRepository)
    }

    val billingManager: BillingManager by lazy {
        BillingManager(
            context = appContext,
            settingsRepository = settingsRepository,
            onProEntitlementChanged = { isPro ->
                adMobManager.onSubscriptionStatusChanged(isPro)
            }
        )
    }
}
