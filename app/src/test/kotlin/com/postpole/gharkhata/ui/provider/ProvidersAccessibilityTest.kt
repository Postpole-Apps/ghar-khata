package com.postpole.gharkhata.ui.provider

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ProvidersAccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 12)
    private val raju = ProviderEntity(
        id = 1, name = "Raju doodhwala", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0,
    )
    private val old = ProviderEntity(
        id = 2, name = "Old paperwala", type = ProviderType.NEWSPAPER, billingMode = BillingMode.PER_VISIT, unitLabel = "copy",
        scheduleMask = Schedule.ALL_DAYS, startEpochDay = 0, createdAt = 0, archived = true,
        archivedOnEpochDay = today.toEpochDay() - 3,
    )

    private fun show(tag: String, fontScale: Float) {
        val state = ProviderListState(
            active = listOf(
                ProviderRow(raju, 75_000, 6_000, emptyList(), previousBalancePaise = 12_000),
                ProviderRow(raju.copy(id = 3, name = "Sunita didi"), 300_000, 300_000, emptyList(), isCurrentMonthSettled = true),
            ),
            archived = listOf(old),
            loaded = true,
        )
        compose.setContent {
            WithLocaleAndFontScale(tag, fontScale) {
                GharKhataTheme(dynamicColor = false) {
                    ProviderListContent(state, onOpenProvider = {}, onAddProvider = {}, onSeePro = {}, today = today)
                }
            }
        }
    }

    @Test fun english_iconOnlyAndSmallControls_haveDescriptionsAnd48dpTargets() {
        show("en", 1.0f)
        compose.onNodeWithContentDescription("More options").also {
            it.assertHasClickAction()
            compose.assertMinTouchTarget("More options", it)
        }
        compose.assertMinTouchTarget("Add", compose.onNodeWithText("Add"))
        compose.assertMinTouchTarget("Restore", compose.onNodeWithContentDescription("Restore Old paperwala to active providers"))
    }

    @Test fun english_statusPills_areAnnouncedWithContext() {
        show("en", 1.0f)
        compose.onNodeWithContentDescription("Status: Settled").assertExists()
    }

    @Test fun hindi_iconOnlyButtons_haveDescriptions() {
        show("hi", 1.0f)
        compose.onNodeWithContentDescription("और विकल्प").assertHasClickAction()
        compose.onNodeWithContentDescription("स्थिति: हिसाब पूरा").assertExists()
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
