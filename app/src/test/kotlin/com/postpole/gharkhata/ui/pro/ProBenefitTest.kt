package com.postpole.gharkhata.ui.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProBenefitTest {
    @Test fun listsHouseholdPackAndPersonalBill() {
        val list = ProBenefit.forSheet(showNoAds = false)
        assertEquals(1, list.count { it == ProBenefit.HOUSEHOLD_PACK })
        assertEquals(1, list.count { it == ProBenefit.PERSONAL_BILL })
    }

    @Test fun noAdsOnlyWhenRequested() {
        assertFalse(ProBenefit.NO_ADS in ProBenefit.forSheet(false))
        assertTrue(ProBenefit.NO_ADS in ProBenefit.forSheet(true))
    }

    @Test fun everyBenefitHasItsOwnTitleString() {
        val ids = ProBenefit.entries.map { it.titleRes }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun withoutAdsTheListIsEveryBenefitButNoAds() {
        assertEquals(ProBenefit.entries - ProBenefit.NO_ADS, ProBenefit.forSheet(false))
        assertEquals(ProBenefit.entries, ProBenefit.forSheet(true))
    }
}
