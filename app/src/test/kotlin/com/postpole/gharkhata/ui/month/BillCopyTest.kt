package com.postpole.gharkhata.ui.month

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.R
import com.postpole.gharkhata.data.BillingMode
import com.postpole.gharkhata.data.ProviderEntity
import com.postpole.gharkhata.data.ProviderType
import com.postpole.gharkhata.domain.BillLine
import com.postpole.gharkhata.domain.BillLineKind
import com.postpole.gharkhata.domain.MonthBill
import com.postpole.gharkhata.domain.Schedule
import com.postpole.gharkhata.ui.theme.GharKhataTheme
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h800dp-xhdpi")
class BillCopyTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 11, 12).toEpochDay()
    private val raju = ProviderEntity(
        id = 1, name = "Raju", type = ProviderType.MILK, billingMode = BillingMode.PER_UNIT, unitLabel = "L",
        defaultQty = 1.0, scheduleMask = Schedule.ALL_DAYS, startEpochDay = today - 40, createdAt = 0,
        phone = "+91 98765-43210",
    )
    private val billed = MonthBill(
        202611,
        listOf(BillLine(BillLineKind.RATE_SEGMENT, today - 11, today, 5000, 12.0, 60_000)),
        60_000, 0, 60_000,
    )
    private val empty = MonthBill(202611, emptyList(), 0, 0, 0)

    private fun state(bill: MonthBill) = MonthState(202611, today, loaded = true, provider = raju, bill = bill)

    private fun show(bill: MonthBill = billed, fontScale: Float = 1f, onCopy: () -> Unit = {}) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    BillPreviewContent(
                        state = state(bill), isPro = false, onBack = {}, onShareImage = {}, onSharePdf = {},
                        onShareText = {}, onShareWhatsApp = {}, onMarkPaid = {}, onCopy = onCopy,
                    )
                }
            }
        }
    }

    @Test fun copyButton_writesFormatterTextToClipboard() {
        val text = "Bill for Raju: 600"
        val label = context.getString(R.string.bill_copy_clip_label)
        assertTrue(copyToClipboard(context, label, text))
        val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip!!
        assertEquals(text, clip.getItemAt(0).text.toString())
        assertEquals("Ghar Khata bill", clip.description.label)
    }

    @Test fun copyButton_showsBillCopiedSnackbar() {
        val host = SnackbarHostState()
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val scope = rememberCoroutineScope()
            GharKhataTheme(dynamicColor = false) {
                BillPreviewContent(
                    state = state(billed), isPro = false, onBack = {}, onShareImage = {}, onSharePdf = {},
                    onShareText = {}, onShareWhatsApp = {}, onMarkPaid = {},
                    onCopy = { scope.launch { host.showSnackbar(context.getString(R.string.bill_copied)) } },
                    snackbarHostState = host,
                )
            }
        }
        compose.onNodeWithContentDescription("Copy bill text").performScrollTo().performClick()
        compose.onNodeWithText("Bill copied.").assertIsDisplayed()
    }

    @Test fun copyButton_hiddenWhenNothingToBill() {
        show(bill = empty)
        compose.onNodeWithText("Text").assertExists()
        compose.onNodeWithContentDescription("Copy bill text").assertDoesNotExist()
    }

    private val zeroSegment = MonthBill(
        202611,
        listOf(BillLine(BillLineKind.RATE_SEGMENT, today - 11, today, 5000, 0.0, 0)),
        0, 0, 0,
    )

    @Test fun copyButton_touchTargetAtLeast48dp() {
        show()
        compose.onNodeWithContentDescription("Copy bill text").performScrollTo()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test fun fontScale2_narrowScreen_shareRowDoesNotClip() {
        show(fontScale = 2f)
        compose.onNodeWithContentDescription("Copy bill text").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Text").performScrollTo().assertIsDisplayed()
    }

    private fun clipText() =
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip!!.getItemAt(0).text.toString()

    private fun billDue(duePaise: Long) = MonthBill(
        202611,
        listOf(BillLine(BillLineKind.RATE_SEGMENT, today - 11, today, 5000, 12.0, duePaise)),
        duePaise, 0, duePaise,
    )

    private fun showDue(bill: MonthBill, fontScale: Float = 1f, host: SnackbarHostState = SnackbarHostState(), ctx: Context = context, onCopied: () -> Unit = {}) {
        Locale.setDefault(Locale.ENGLISH)
        compose.setContent {
            val scope = rememberCoroutineScope()
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                GharKhataTheme(dynamicColor = false) {
                    BillPreviewContent(
                        state = state(bill), isPro = false, onBack = {}, onShareImage = {}, onSharePdf = {},
                        onShareText = {}, onShareWhatsApp = {}, onMarkPaid = {},
                        onCopyDue = {
                            if (copyDueToClipboard(ctx, context.getString(R.string.bill_copy_due_clip_label), bill.duePaise)) {
                                onCopied()
                                scope.launch { host.showSnackbar(context.getString(R.string.bill_due_copied)) }
                            }
                        },
                        snackbarHostState = host,
                    )
                }
            }
        }
    }

    @Test fun copyDueButton_writesFormatterMoneyToClipboard() {
        val bill = billDue(87_050)
        showDue(bill)
        compose.onNodeWithContentDescription("Copy due amount").performClick()
        assertEquals(BillTextFormatter.money(87_050), clipText())
        assertEquals("Due amount", (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip!!.description.label)
    }

    @Test fun copyDueButton_creditIncludesMinus() {
        showDue(billDue(-5_000))
        compose.onNodeWithContentDescription("Copy due amount").performClick()
        assertEquals(BillTextFormatter.money(-5_000), clipText())
        assertTrue(clipText().startsWith("-"))
    }

    @Test fun copyDueButton_showsDueCopiedSnackbar() {
        showDue(billed)
        compose.onNodeWithContentDescription("Copy due amount").performClick()
        compose.onNodeWithText("Due amount copied.").assertIsDisplayed()
        compose.onNodeWithText("Bill copied.").assertDoesNotExist()
    }

    @Test fun copyDueButton_invokesOnCopied() {
        var n = 0
        showDue(billed, onCopied = { n++ })
        compose.onNodeWithContentDescription("Copy due amount").performClick()
        assertEquals(1, n)
    }

    @Test fun copyDueButton_failedWriteDoesNotInvokeOnCopied() {
        var n = 0
        val broken = object : android.content.ContextWrapper(context) {
            override fun getSystemService(name: String): Any? = null
        }
        showDue(billed, ctx = broken, onCopied = { n++ })
        compose.onNodeWithContentDescription("Copy due amount").performClick()
        assertEquals(0, n)
        compose.onNodeWithText("Due amount copied.").assertDoesNotExist()
    }

    @Test fun copyDueButton_visibleWhenDueIsZero() {
        show(bill = zeroSegment)
        compose.onNodeWithContentDescription("Copy due amount").assertIsDisplayed()
    }

    @Test fun copyDueButton_touchTargetAtLeast48dp() {
        show()
        compose.onNodeWithContentDescription("Copy due amount").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test fun fontScale2_narrowScreen_copyDueDoesNotOverlapDonut() {
        show(fontScale = 2f)
        val icon = compose.onNodeWithContentDescription("Copy due amount")
        icon.assertIsDisplayed()
        val i = icon.getBoundsInRoot()
        val d = compose.onNodeWithTag("bill_donut").getBoundsInRoot()
        assertTrue("icon overlaps donut", i.right <= d.left || i.bottom <= d.top || i.top >= d.bottom)
        assertTrue("icon off screen", i.right <= 320.dp && i.left >= 0.dp)
    }

    @Test fun copyButton_invokesOnCopy() {
        var n = 0
        show(onCopy = { n++ })
        compose.onNodeWithContentDescription("Copy bill text").performScrollTo().performClick()
        assertEquals(1, n)
    }
}
