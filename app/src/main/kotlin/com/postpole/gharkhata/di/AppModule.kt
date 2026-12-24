package com.postpole.gharkhata.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.postpole.gharkhata.ads.AdsManager
import com.postpole.gharkhata.ads.AdsSettingsSource
import com.postpole.gharkhata.ads.ConsentManager
import com.postpole.gharkhata.ads.RemoteConfigAdsSettings
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.analytics.createAnalytics
import com.postpole.gharkhata.analytics.reportNonFatal
import com.postpole.gharkhata.data.createSettingsDataStore
import com.postpole.gharkhata.pro.ProPromptController
import com.postpole.gharkhata.pro.ProPromptSettingsSource
import com.postpole.gharkhata.pro.ProPrompts
import com.postpole.gharkhata.pro.RemoteConfigProPromptSettings
import com.postpole.gharkhata.review.ReviewPolicy
import com.postpole.gharkhata.review.ReviewPrompter
import com.postpole.gharkhata.billing.BillingGateway
import com.postpole.gharkhata.billing.BillingRepository
import com.postpole.gharkhata.ui.provider.ProStatus
import com.postpole.gharkhata.billing.PlayBillingGateway
import com.postpole.gharkhata.data.AppDatabase
import com.postpole.gharkhata.data.DayMarkDao
import com.postpole.gharkhata.data.MIGRATION_1_2
import com.postpole.gharkhata.data.MIGRATION_2_3
import com.postpole.gharkhata.data.MIGRATION_3_4
import com.postpole.gharkhata.data.MIGRATION_4_5
import com.postpole.gharkhata.data.ProviderInactivePeriodDao
import com.postpole.gharkhata.data.MonthAdjustmentDao
import com.postpole.gharkhata.data.MonthSettlementDao
import com.postpole.gharkhata.data.ProviderDao
import com.postpole.gharkhata.data.RateChangeDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "app.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()

    @Provides
    fun provideProviderDao(db: AppDatabase): ProviderDao = db.providerDao()

    @Provides
    fun provideRateChangeDao(db: AppDatabase): RateChangeDao = db.rateChangeDao()

    @Provides
    fun provideDayMarkDao(db: AppDatabase): DayMarkDao = db.dayMarkDao()

    @Provides
    fun provideMonthSettlementDao(db: AppDatabase): MonthSettlementDao = db.monthSettlementDao()

    @Provides
    fun provideMonthAdjustmentDao(db: AppDatabase): MonthAdjustmentDao = db.monthAdjustmentDao()

    @Provides
    fun provideProviderInactivePeriodDao(db: AppDatabase): ProviderInactivePeriodDao = db.providerInactivePeriodDao()

    @Provides
    @Singleton
    fun provideBillingGateway(@ApplicationContext context: Context): BillingGateway =
        PlayBillingGateway(context)

    @Provides
    @Singleton
    fun provideBillingRepository(
        gateway: BillingGateway,
        dataStore: DataStore<Preferences>,
        analytics: Analytics,
    ): BillingRepository = BillingRepository(
        gateway = gateway,
        dataStore = dataStore,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        analytics = analytics,
    )

    @Provides
    @Singleton
    fun provideAdsSettings(@ApplicationContext context: Context): AdsSettingsSource =
        RemoteConfigAdsSettings(context)

    @Provides
    @Singleton
    fun provideAdsManager(
        @ApplicationContext context: Context,
        config: AdsSettingsSource,
        billing: BillingRepository,
        dataStore: DataStore<Preferences>,
    ): AdsManager = AdsManager(
        context = context,
        consent = ConsentManager(context),
        config = config,
        billing = billing,
        dataStore = dataStore,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    @Provides
    @Singleton
    fun provideProPromptSettings(@ApplicationContext context: Context): ProPromptSettingsSource =
        RemoteConfigProPromptSettings(context)

    @Provides
    fun provideProPrompts(controller: ProPromptController): ProPrompts = controller

    @Provides
    @Singleton
    fun provideProStatus(billing: BillingRepository): ProStatus = object : ProStatus {
        override val isPro = billing.isPro
    }

    @Provides
    @Singleton
    fun provideAnalytics(@ApplicationContext context: Context): Analytics = createAnalytics(context)

    @Provides
    fun provideReviewPrompter(policy: ReviewPolicy): ReviewPrompter = policy

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context, analytics: Analytics): DataStore<Preferences> =
        createSettingsDataStore(
            onCorruption = { reportNonFatal("SettingsDataStore", analytics, it) },
        ) { context.preferencesDataStoreFile("settings") }
}
