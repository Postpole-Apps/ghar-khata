package com.postpole.gharkhata.ui.provider

import androidx.lifecycle.SavedStateHandle
import com.postpole.gharkhata.data.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderEditInputValidationTest {

    private val db = TestDb()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm() = ProviderEditViewModel(
        SavedStateHandle(mapOf("id" to NEW_PROVIDER_ID)), db.repository, FakeProStatus(true), RecordingAnalytics(),
    ) { 20_000L }.also { it.selectType(ProviderType.MILK) }

    private fun ProviderEditViewModel.set(name: String = "A", rate: String = "60", qty: String = "1", weekend: String = "") =
        update { it.copy(name = name, rate = rate, defaultQty = qty, weekendQty = weekend) }

    @Test
    fun blankNewForm_saveDisabled_withoutNaggingErrors() {
        val v = vm()
        assertFalse(v.saveEnabled.value)
        assertTrue(v.liveErrors.value.isEmpty())
    }

    @Test
    fun validForm_saveEnabled() {
        val v = vm()
        v.set()
        assertTrue(v.saveEnabled.value)
        assertTrue(v.liveErrors.value.isEmpty())
    }

    @Test
    fun invalidRate_disablesSaveAndShowsErrorImmediately() {
        listOf("-5", "0", "abc", "100000000", "99999999999999999999").forEach { bad ->
            val v = vm()
            v.set(rate = bad)
            assertFalse("rate $bad", v.saveEnabled.value)
            assertEquals("rate $bad", setOf(FormError.RATE_INVALID), v.liveErrors.value)
        }
    }

    @Test
    fun invalidQty_disablesSaveAndShowsError() {
        listOf("-1", "0", "1000", "x", "99999999999999999999").forEach { bad ->
            val v = vm()
            v.set(qty = bad)
            assertFalse("qty $bad", v.saveEnabled.value)
            assertEquals("qty $bad", setOf(FormError.QTY_INVALID), v.liveErrors.value)
        }
    }

    @Test
    fun blankRequiredFields_showErrorsAfterSaveAttempt_andBlockSave() = runTest {
        val v = vm()
        v.set(name = "A", rate = "", qty = "")
        assertFalse(v.saveEnabled.value)
        assertTrue(v.liveErrors.value.isEmpty())
        val r = v.save()
        assertEquals(SaveResult.Invalid(setOf(FormError.RATE_INVALID, FormError.QTY_INVALID)), r)
        assertEquals(setOf(FormError.RATE_INVALID, FormError.QTY_INVALID), v.liveErrors.value)
        assertTrue(db.providers.all.value.isEmpty())
    }

    @Test
    fun blankErrorClears_whenFieldFilledAfterSaveAttempt() = runTest {
        val v = vm()
        v.set(rate = "", qty = "1")
        v.save()
        assertEquals(setOf(FormError.RATE_INVALID), v.liveErrors.value)
        v.set(rate = "60")
        assertTrue(v.liveErrors.value.isEmpty())
        assertTrue(v.saveEnabled.value)
    }

    @Test
    fun invalidWeekendQty_disablesSave() {
        val v = vm()
        v.set(weekend = "-2")
        assertFalse(v.saveEnabled.value)
        assertTrue(FormError.WEEKEND_QTY_INVALID in v.liveErrors.value)
    }

    @Test
    fun invalidOpeningDue_disablesSave() {
        val v = vm()
        v.set()
        v.update { it.copy(openingDue = "-10") }
        assertFalse(v.saveEnabled.value)
        v.update { it.copy(openingDue = "99999999999999999999") }
        assertFalse(v.saveEnabled.value)
        v.update { it.copy(openingDue = "") }
        assertTrue(v.saveEnabled.value)
    }

    @Test
    fun commaDecimals_areValidAndSaved() = runTest {
        val v = vm()
        v.set(rate = "52,5", qty = "1,5")
        assertTrue(v.saveEnabled.value)
        assertEquals(SaveResult.Saved, v.save())
        assertEquals(1.5, db.providers.all.value.single().defaultQty, 0.0)
        assertEquals(5250L, db.rates.all.value.single().amountPaise)
    }

    @Test
    fun save_withInvalidInput_isRejectedWithoutThrowing() = runTest {
        val v = vm()
        v.set(rate = "99999999999999999999", qty = "-1")
        val r = v.save()
        assertTrue(r is SaveResult.Invalid)
        assertTrue(db.providers.all.value.isEmpty())
    }
}
