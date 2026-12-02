package com.postpole.gharkhata.ui.provider

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ProviderWeekendQtyFieldTest {
    @get:Rule
    val compose = createComposeRule()

    private val milkForm = ProviderForm(
        type = ProviderType.MILK, name = "Raju", billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = "1", weekendQty = "1.5", rate = "60", scheduleMask = Schedule.ALL_DAYS, startEpochDay = 20_000,
    )

    private fun str(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    private fun show(form: ProviderForm, fontScale: Float = 1f) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                GharKhataTheme(darkTheme = false) {
                    ProviderEditContent(
                        form = form, errors = emptySet(), isNew = true, archived = false,
                        onUpdate = {}, onSelectType = {}, onToggleDay = {}, onSave = {}, onClose = {},
                        onPickStart = {}, onArchive = {}, onDelete = {},
                    )
                }
            }
        }
    }

    @Test
    fun weekendField_visibleOnlyForPerUnit() {
        show(milkForm)
        compose.onNodeWithContentDescription(str(R.string.provider_weekend_qty)).assertExists()
    }

    @Test
    fun weekendField_hiddenForPerVisitAndMonthly() {
        show(milkForm.copy(billingMode = BillingMode.MONTHLY_FIXED))
        compose.onAllNodesWithContentDescription(str(R.string.provider_weekend_qty)).assertCountEquals(0)
    }

    @Test
    fun weekendStepper_has48dpTargets() {
        show(milkForm)
        // Index 0 is the weekday usual stepper, index 1 the weekend one.
        listOf(R.string.provider_qty_decrease, R.string.provider_qty_increase).forEach { res ->
            val nodes = compose.onAllNodes(hasClickAction() and hasContentDescription(str(res)))
            nodes.assertCountEquals(2)
            nodes[1].assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        }
    }

    @Test
    fun fontScale2_fieldAndStepperVisible() {
        show(milkForm, fontScale = 2f)
        compose.onNodeWithContentDescription(str(R.string.provider_weekend_qty)).assertExists()
        compose.onAllNodesWithContentDescription(str(R.string.provider_qty_increase))[1].assertExists()
    }
}
