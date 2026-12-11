package com.postpole.gharkhata.ui.month

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.MonthSummary
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.domain.YearSummary
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class YearSummaryAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
    )

    private fun show() {
        Locale.setDefault(Locale.ENGLISH)
        val months = listOf(
            MonthSummary(202601, 90000, 30, 1, 90000),
            MonthSummary(202602, 80000, 27, 1, null),
        )
        compose.setContent {
            GharKhataTheme(dynamicColor = false) {
                YearSummaryContent(
                    state = YearState(
                        2026, loaded = true, provider = raju, summary = YearSummary(2026, months, 80000),
                        canGoPrevious = true, canGoNext = true,
                    ),
                    onBack = {}, onPrev = {}, onNext = {}, onShare = {},
                )
            }
        }
    }

    @Test fun iconOnlyButtons_haveDescriptionsClickActionsAnd48dpTargets() {
        show()
        listOf("Back", "Share Raju's 2026 summary", "Previous year", "Next year").forEach {
            val node = compose.onNodeWithContentDescription(it)
            node.assertHasClickAction()
            val bounds = node.fetchSemanticsNode().touchBoundsInRoot
            val min = with(compose.density) { 48.dp.toPx() }
            assertTrue("$it width ${bounds.width}", bounds.width >= min)
            assertTrue("$it height ${bounds.height}", bounds.height >= min)
        }
    }

    @Test fun chart_isOneDescribedElement() {
        show()
        compose.onNodeWithContentDescription("Bar chart of Raju's monthly bills in 2026").assertExists()
    }
}
