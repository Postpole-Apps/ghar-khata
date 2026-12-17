package com.postpole.gharkhata.reminder

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.postpole.gharkhata.analytics.Analytics
import com.postpole.gharkhata.billing.BillingGateway
import com.postpole.gharkhata.billing.BillingRepository
import com.postpole.gharkhata.billing.OwnedPurchase
import com.postpole.gharkhata.billing.Product
import com.postpole.gharkhata.billing.ProductResult
import com.postpole.gharkhata.billing.PurchaseUpdate
import com.postpole.gharkhata.data.ProviderDao
import com.postpole.gharkhata.data.ProviderRepository
import com.postpole.gharkhata.data.ProviderWithRates
import com.postpole.gharkhata.data.SettingsRepository
import com.postpole.gharkhata.ui.provider.TestDb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

private class QuietGateway : BillingGateway {
    override val updates: Flow<PurchaseUpdate> = emptyFlow()
    override val disconnects: Flow<Unit> = emptyFlow()
    override suspend fun connect() = true
    override suspend fun queryProducts() = emptyMap<Product, ProductResult>()
    override suspend fun queryPurchases(): List<OwnedPurchase>? = emptyList()
    override fun launchPurchase(activity: Activity, product: Product) = false
    override suspend fun acknowledge(token: String) = true
}

private class RecordingAnalytics : Analytics {
    val nonFatals = mutableListOf<Throwable>()
    override fun logEvent(name: String, params: Map<String, Any>) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun logScreenView(screenName: String) = Unit
    override fun recordNonFatal(throwable: Throwable) {
        nonFatals += throwable
    }
}

@RunWith(RobolectricTestRunner::class)
class ReminderWorkerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scope = CoroutineScope(Job() + Dispatchers.IO)
    private val analytics = RecordingAnalytics()

    @Before
    fun grantNotifications() {
        // Without this the worker returns early on API 33+ and never reaches the repository.
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() = scope.cancel()

    /** A worker whose active-providers read fails with [error]; Pro is on so it gets that far. */
    private fun worker(error: Throwable): ReminderWorker {
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "w.preferences_pb") }
        val billing = BillingRepository(QuietGateway(), dataStore, scope, log = {})
        runBlocking {
            dataStore.edit { it[booleanPreferencesKey("is_pro")] = true }
            billing.isPro.first { it }
        }
        val db = TestDb()
        val throwingDao = object : ProviderDao by db.providers {
            override fun observeActiveWithRates(): Flow<List<ProviderWithRates>> = flow { throw error }
        }
        val providers = ProviderRepository(throwingDao, db.rates, db.marks, db.settlements, db.adjustments, db.periods)
        val settings = SettingsRepository(dataStore)
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = ReminderWorker(appContext, workerParameters, billing, providers, settings, analytics)
        }
        return TestListenableWorkerBuilder<ReminderWorker>(context).setWorkerFactory(factory).build()
    }

    @Test
    fun throwingRepositoryReturnsSuccessAndRecordsNonFatal() = runBlocking {
        val boom = IllegalStateException("db exploded")
        assertEquals(ListenableWorker.Result.success(), worker(boom).doWork())
        assertSame(boom, analytics.nonFatals.single())
    }

    @Test
    fun cancellationIsRethrownAndNotRecorded() = runBlocking {
        try {
            worker(CancellationException("cancelled")).doWork()
            fail("expected CancellationException")
        } catch (_: CancellationException) {
        }
        assertEquals(0, analytics.nonFatals.size)
    }
}
