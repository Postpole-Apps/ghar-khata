package com.postpole.gharkhata.ui.provider

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.RateHistoryRow
import com.postpole.gharkhata.domain.RateStatus
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.WithLocaleAndFontScale
import com.postpole.gharkhata.ui.assertMinTouchTarget
import com.postpole.gharkhata.ui.assertNoClippedText
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ProviderEditAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val form = ProviderForm(
        type = ProviderType.MILK, name = "Raju doodhwala", billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = "1", weekendQty = "2", rate = "60", scheduleMask = Schedule.ALL_DAYS and Schedule.SUN.inv(),
        startEpochDay = LocalDate.of(2026, 11, 1).toEpochDay(),
    )
    private val history = listOf(
        RateHistoryRow(1, LocalDate.of(2026, 1, 1).toEpochDay(), 5_000, RateStatus.PAST, false, null, false),
        RateHistoryRow(2, LocalDate.of(2026, 6, 1).toEpochDay(), 6_000, RateStatus.CURRENT, true, 5_000, false),
    )

    private fun show(tag: String, fontScale: Float) {
        compose.setContent {
            WithLocaleAndFontScale(tag, fontScale) {
                GharKhataTheme(dynamicColor = false) {
                    ProviderEditContent(
                        form = form, errors = emptySet(), isNew = false, archived = false,
                        onUpdate = {}, onSelectType = {}, onToggleDay = {}, onSave = {}, onClose = {},
                        onPickStart = {}, onArchive = {}, onDelete = {}, rateHistory = history,
                    )
                }
            }
        }
    }

    @Test fun english_iconOnlyButtons_haveDescriptionsClickActionsAnd48dpTargets() {
        show("en", 1.0f)
        listOf("Close", "Decrease quantity", "Increase quantity").forEach {
            // The quantity steppers appear more than once; the first of each is enough.
            val node = compose.onAllNodesWithContentDescription(it)[0]
            node.assertHasClickAction()
            compose.assertMinTouchTarget(it, node)
        }
        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(LocalDate.of(2026, 6, 1))
        val remove = compose.onNodeWithContentDescription("Remove the rate from $date")
        remove.assertHasClickAction()
        compose.assertMinTouchTarget("Remove rate", remove)
    }

    @Test fun english_dayChips_areToggleableWithDayNameAnd48dpTargets() {
        show("en", 1.0f)
        val monday = compose.onNodeWithContentDescription("Monday")
        monday.performScrollTo()
        monday.assertIsToggleable()
        compose.assertMinTouchTarget("Monday", monday)
        compose.onNodeWithContentDescription("Sunday").assertIsToggleable()
    }

    @Test fun english_ratePills_areAnnouncedWithContext() {
        show("en", 1.0f)
        compose.onNodeWithContentDescription("Status: Current").assertExists()
    }

    @Test fun hindi_iconOnlyButtons_haveDescriptions() {
        show("hi", 1.0f)
        compose.onNodeWithContentDescription("बंद करें").assertHasClickAction()
        compose.onNodeWithContentDescription("सोमवार").assertIsToggleable()
    }

    @Test fun english_fontScale2_rendersWithoutClippedText() {
        show("en", 2.0f)
        compose.assertNoClippedText()
    }

    @Test fun hindi_fontScale2_rendersWithoutClippedText() {
        show("hi", 2.0f)
        compose.assertNoClippedText()
    }
}
