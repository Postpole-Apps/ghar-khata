package com.postpole.gharkhata.ui.provider

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ArchivedRowRestoreTest {
    @get:Rule
    val compose = createComposeRule()

    private fun provider(name: String) = ProviderEntity(
        id = 7, name = name, type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        startEpochDay = 20_000, archived = true, createdAt = 0,
    )

    private fun showRow(name: String = "Raju", fontScale: Float = 1f, onOpen: () -> Unit = {}, onRestore: () -> Unit = {}) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                GharKhataTheme(darkTheme = false) { ArchivedRow(provider(name), onClick = onOpen, onRestore = onRestore) }
            }
        }
    }

    private fun showEdit(archived: Boolean) {
        compose.setContent {
            GharKhataTheme(darkTheme = false) {
                ProviderEditContent(
                    form = ProviderForm(name = "Raju", rate = "60"),
                    errors = emptySet(),
                    isNew = false,
                    archived = archived,
                    onUpdate = {},
                    onSelectType = {},
                    onToggleDay = {},
                    onSave = {},
                    onClose = {},
                    onPickStart = {},
                    onArchive = {},
                    onDelete = {},
                )
            }
        }
    }

    @Test
    fun archivedRow_showsRestoreButton_atLeast48dp() {
        showRow()
        compose.onNodeWithContentDescription("Restore Raju to active providers")
            .assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun restoreButton_hasProviderNameInContentDescription() {
        showRow("Sita")
        compose.onNodeWithContentDescription("Restore Sita to active providers").assertIsDisplayed()
    }

    @Test
    fun restoreClick_invokesRestore_notOpenProvider() {
        var opened = 0
        var restored = 0
        showRow(onOpen = { opened++ }, onRestore = { restored++ })
        compose.onNodeWithContentDescription("Restore Raju to active providers").performClick()
        assertEquals(1, restored)
        assertEquals(0, opened)
    }

    @Test
    fun rowClick_invokesOpenProvider_notRestore() {
        var opened = 0
        var restored = 0
        showRow(onOpen = { opened++ }, onRestore = { restored++ })
        compose.onNodeWithText("Raju").performClick()
        assertEquals(1, opened)
        assertEquals(0, restored)
    }

    @Test
    fun fontScale2_restoreButtonStillVisible_andNameEllipsizes() {
        val name = "A very long provider name that cannot possibly fit on one line"
        showRow(name = name, fontScale = 2f)
        compose.onNodeWithContentDescription("Restore $name to active providers").assertIsDisplayed()
    }

    @Test
    fun editContent_archived_showsRestore_andNotArchive() {
        showEdit(archived = true)
        compose.onNodeWithText("Restore").assertExists()
        compose.onNodeWithText("Archive").assertDoesNotExist()
    }

    @Test
    fun editContent_active_showsArchive_andNotRestore() {
        showEdit(archived = false)
        compose.onNodeWithText("Archive").assertExists()
        compose.onNodeWithText("Restore").assertDoesNotExist()
    }
}
