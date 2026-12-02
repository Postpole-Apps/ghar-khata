package com.postpole.gharkhata.ui.pro

import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreResultTest {
    @Test fun playUnreachable_isError() = assertEquals(RestoreResult.ERROR, restoreResult(queried = false, ownsAnything = false))
    @Test fun ownsPurchase_isRestored() = assertEquals(RestoreResult.RESTORED, restoreResult(queried = true, ownsAnything = true))
    @Test fun ownsNothing_isNothingToRestore() =
        assertEquals(RestoreResult.NOTHING_TO_RESTORE, restoreResult(queried = true, ownsAnything = false))
}
