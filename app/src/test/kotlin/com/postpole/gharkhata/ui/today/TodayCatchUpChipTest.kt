package com.postpole.gharkhata.ui.today

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TodayCatchUpChipTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 3).toEpochDay()
    private fun provider(id: Long, name: String) = ProviderEntity(
        id = id, name = name, type = ProviderType.MAID, billingMode = BillingMode.MONTHLY_FIXED, unitLabel = "day",
        scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
    )
    private val calls = mutableListOf<String>()

    private fun show(missing: List<ProviderEntity>, locale: Locale = Locale.ENGLISH, fontScale: Float = 1f) {
        org.robolectric.RuntimeEnvironment.setQualifiers("${locale.language}-w360dp-h800dp-xhdpi")
        Locale.setDefault(locale)
        compose.setContent {
            val base = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, fontScale),
            ) {
                GharKhataTheme(dynamicColor = false) {
                    TodayContent(
                        state = TodayState(
                            day, day, rows = listOf(TodayRow(provider(1, "Asha"), null, true)), activeCount = 1,
                            catchUp = missing,
                        ),
                        onSelectDate = {}, onCycle = {}, onSetQty = { _, _, _ -> }, onReset = {}, onAddExtra = {},
                        onAddProvider = {}, onPreset = {}, onOpenPro = {},
                        onDismissCatchUp = { calls += "dismiss" },
                    )
                }
            }
        }
    }

    @Test
    fun hiddenWhenNothingMissing() {
        show(emptyList())
        compose.onNodeWithText("Fix now").assertDoesNotExist()
    }

    @Test
    fun english_pluralOneAndOther() {
        show(listOf(provider(1, "Asha")))
        compose.onNodeWithText("Yesterday isn't marked for 1 provider").assertExists()
    }

    @Test
    fun english_pluralMany() {
        show(listOf(provider(1, "Asha"), provider(2, "Raju")))
        compose.onNodeWithText("Yesterday isn't marked for 2 providers").assertExists()
    }

    @Test
    fun hindi_textAndAction() {
        show(listOf(provider(1, "Asha"), provider(2, "Raju")), Locale.forLanguageTag("hi"))
        compose.onNodeWithText("कल 2 सेवा देने वालों का हिसाब दर्ज नहीं है").assertExists()
        compose.onNodeWithText("अभी ठीक करें").assertExists()
    }

    @Test
    fun fixNowOpensSheetAndDismissFires() {
        show(listOf(provider(1, "Asha")))
        compose.onNodeWithContentDescription("Dismiss until tomorrow").performClick()
        assertEquals(listOf("dismiss"), calls)
        compose.onNodeWithText("Fix now").performClick()
        // "Asha" is on the row and in the sheet header once the sheet is open.
        compose.onAllNodesWithText("Asha", substring = true).assertCountEquals(2)
    }

    @Test
    fun largeFont_stillShowsAction() {
        show(listOf(provider(1, "Asha"), provider(2, "Raju")), fontScale = 2f)
        compose.onNodeWithText("Fix now").assertExists()
    }
}
