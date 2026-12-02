package com.postpole.gharkhata.ui.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.Locale

/** The "Next bills" chip must wrap, not ellipsise the date, at 360 dp with large font scales. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TodayNextBillsChipLargeFontTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 3).toEpochDay()
    private val milk = ProviderEntity(
        id = 7, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
    )

    private fun assertDateReadable(locale: Locale, text: String, fontScale: Float) {
        RuntimeEnvironment.setQualifiers("${locale.language}-w360dp-h800dp-xhdpi")
        Locale.setDefault(locale)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    TodayContent(
                        state = TodayState(day, day, rows = listOf(TodayRow(milk, null, true)), activeCount = 1),
                        onSelectDate = {}, onCycle = {}, onSetQty = { _, _, _ -> }, onReset = {}, onAddExtra = {},
                        onAddProvider = {}, onPreset = {}, onOpenPro = {}, onOpenBills = {},
                        onOpenProviderMonth = { _, _ -> },
                    )
                }
            }
        }
        val node = compose.onNode(hasText(text, substring = true))
        node.assertExists()
        val results = mutableListOf<TextLayoutResult>()
        node.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!(results)
        assertFalse("ellipsised at fontScale $fontScale: lines=${results.single().lineCount} size=${results.single().size} text=${results.single().layoutInput.text}", (0 until results.single().lineCount).any { results.single().isLineEllipsized(it) })
        assertTrue(results.single().lineCount <= 2)
    }

    @Test fun english_fontScale1_3() = assertDateReadable(Locale.ENGLISH, "Next bills", 1.3f)
    @Test fun english_fontScale1_5() = assertDateReadable(Locale.ENGLISH, "Next bills", 1.5f)
    @Test fun hindi_fontScale1_3() = assertDateReadable(Locale.forLanguageTag("hi"), "अगले बिल", 1.3f)
    @Test fun hindi_fontScale1_5() = assertDateReadable(Locale.forLanguageTag("hi"), "अगले बिल", 1.5f)
}
