package com.postpole.gharkhata.ui.provider

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Money
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class HouseholdTotalCardTest {
    @get:Rule
    val compose = createComposeRule()

    private fun row(id: Long, totalPaise: Long): ProviderRow {
        val p = ProviderEntity(id = id, name = "P$id", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L", startEpochDay = 20_000, createdAt = 0)
        return ProviderRow(p, totalPaise, 6_000, emptyList())
    }

    private val state = ProviderListState(
        active = listOf(row(1, 150_000), row(2, 50_000)),
        lastMonthUnpaid = listOf(UnpaidBill(1, 25_000)),
        isPro = true,
        loaded = true,
    )

    private fun show(s: ProviderListState = state) {
        compose.setContent { GharKhataTheme(darkTheme = false) { HouseholdTotalCard(s) } }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    fun english_textAndMergedDescription() {
        show()
        val total = Money.format(200_000)
        compose.onNodeWithText("This month so far").assertIsDisplayed()
        compose.onNodeWithText("2 providers").assertIsDisplayed()
        compose.onNodeWithText("Last month unpaid: ${Money.format(25_000)}").assertIsDisplayed()
        compose.onNodeWithContentDescription("This month so far, $total across 2 providers").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "hi-w360dp-h800dp-xhdpi")
    fun hindi_textAndMergedDescription() {
        show()
        val total = Money.format(200_000)
        compose.onNodeWithText("इस महीने अब तक").assertIsDisplayed()
        compose.onNodeWithText("2 सेवा देने वाले").assertIsDisplayed()
        compose.onNodeWithText("पिछले महीने का बकाया: ${Money.format(25_000)}").assertIsDisplayed()
        compose.onNodeWithContentDescription("इस महीने अब तक, $total, 2 सेवा देने वालों के").assertIsDisplayed()
    }

    @Test
    fun hiddenWhenTotalZero_orNoProviders() {
        assert(!ProviderListState(active = listOf(row(1, 0))).showHouseholdTotal)
        assert(!ProviderListState().showHouseholdTotal)
        assert(state.showHouseholdTotal)
    }
}
