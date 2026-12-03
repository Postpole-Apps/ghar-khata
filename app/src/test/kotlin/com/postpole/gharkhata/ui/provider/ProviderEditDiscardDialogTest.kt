package com.postpole.gharkhata.ui.provider

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.R
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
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
class ProviderEditDiscardDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private fun str(id: Int, vararg args: Any) = RuntimeEnvironment.getApplication().getString(id, *args)

    private var kept = 0
    private var discarded = 0

    private fun show(name: String, fontScale: Float = 1f) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                GharKhataTheme(darkTheme = false) {
                    DiscardChangesDialog(name = name, onKeepEditing = { kept++ }, onDiscard = { discarded++ })
                }
            }
        }
    }

    @Test
    fun discardDialog_namedBody_andKeepEditingOnlyDismisses() {
        show("Raju")
        compose.onNodeWithText(str(R.string.provider_discard_title)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.provider_discard_message, "Raju")).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.provider_keep_editing)).performClick()
        assertEquals(1, kept)
        assertEquals(0, discarded)
    }

    @Test
    fun discardDialog_unnamedBody_andDiscardInvokesCallback() {
        show("")
        compose.onNodeWithText(str(R.string.provider_discard_message_unnamed)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.provider_discard_action)).performClick()
        assertEquals(1, discarded)
        assertEquals(0, kept)
    }

    @Test
    fun fontScale2_discardDialogButtonsVisible() {
        show("Raju", fontScale = 2f)
        listOf(R.string.provider_discard_action, R.string.provider_keep_editing).forEach { res ->
            compose.onNodeWithText(str(res)).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
    }
}
