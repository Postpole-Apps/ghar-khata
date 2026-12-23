package com.postpole.gharkhata.ui.provider

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.postpole.gharkhata.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MarkLastMonthPaidStringsTest {
    private fun body(count: Int): String =
        ApplicationProvider.getApplicationContext<Context>().resources
            .getQuantityString(R.plurals.providers_mark_last_month_paid_body, count, count, "₹100")

    @Test
    fun english_plural() {
        RuntimeEnvironment.setQualifiers("+en")
        assertEquals("1 provider's bill for last month will be marked paid in full, ₹100 in total.", body(1))
        assertEquals("3 providers' bills for last month will be marked paid in full, ₹100 in total.", body(3))
    }

    @Test
    fun hindi_plural() {
        RuntimeEnvironment.setQualifiers("+hi")
        assertEquals("पिछले महीने का 1 सेवा देने वाले का बिल पूरा चुकाया मार्क होगा, कुल ₹100।", body(1))
        assertEquals("पिछले महीने के 3 सेवा देने वालों के बिल पूरे चुकाए मार्क होंगे, कुल ₹100।", body(3))
    }
}
