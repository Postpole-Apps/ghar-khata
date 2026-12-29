package com.postpole.gharkhata.ui.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProBenefitTest {
    @Test fun listsHouseholdPackAndPersonalBill() {
        val list = ProBenefit.forSheet(showNoAds = false)
        assertTrue(ProBenefit.HOUSEHOLD_PACK in list)
        assertTrue(ProBenefit.PERSONAL_BILL in list)
    }

    @Test fun noAdsOnlyWhenRequested() {
        assertFalse(ProBenefit.NO_ADS in ProBenefit.forSheet(false))
        assertTrue(ProBenefit.NO_ADS in ProBenefit.forSheet(true))
    }

    @Test fun eachBenefitListedOnce() {
        val list = ProBenefit.forSheet(true)
        assertEquals(list.size, list.toSet().size)
    }
}
