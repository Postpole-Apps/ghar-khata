package com.postpole.gharkhata.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AnalyticsPrivacyTest {
    private fun constants(holder: Any): Map<String, String> =
        holder.javaClass.declaredFields
            .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == String::class.java }
            .onEach { it.isAccessible = true }
            .associate { it.name to it.get(null) as String }

    private val events get() = constants(AnalyticsEvents)
    private val params get() = constants(AnalyticsParams)

    @Test
    fun constantsAreDiscovered() {
        assertTrue(events.size >= 30)
        assertTrue(params.size >= 10)
    }

    @Test
    fun names_areLowercaseSnakeCase() {
        (events + params).forEach { (field, value) ->
            assertTrue("$field = '$value' is not lowercase snake_case", AnalyticsPrivacy.SNAKE_CASE.matches(value))
        }
    }

    @Test
    fun names_areAtMostFortyCharacters() {
        (events + params).forEach { (field, value) ->
            assertTrue("$field = '$value' is over ${AnalyticsPrivacy.MAX_NAME_LENGTH} chars", value.length <= AnalyticsPrivacy.MAX_NAME_LENGTH)
        }
    }

    @Test
    fun names_containNoBannedWord() {
        (events + params).forEach { (field, value) ->
            val hit = AnalyticsPrivacy.bannedWordIn(value)
            assertNull("$field = '$value' contains banned word '$hit'", hit)
        }
    }

    @Test
    fun names_areUnique() {
        val all = events.values + params.values
        assertEquals(all.toSet().size, all.size)
    }

    @Test
    fun exceptions_areStillNeededAndExist() {
        val all = (events.values + params.values).toSet()
        AnalyticsPrivacy.BANNED_WORD_EXCEPTIONS.forEach {
            assertTrue("Exception '$it' no longer exists; remove it", it in all)
            assertTrue("Exception '$it' has no banned word; remove it", AnalyticsPrivacy.BANNED_WORDS.any { w -> it.contains(w) })
        }
    }

    // The rules themselves must reject bad input, or the tests above prove nothing.

    @Test
    fun rules_rejectBadExamples() {
        assertTrue(!AnalyticsPrivacy.SNAKE_CASE.matches("DayMarked"))
        assertTrue(!AnalyticsPrivacy.SNAKE_CASE.matches("day-marked"))
        assertTrue(!AnalyticsPrivacy.SNAKE_CASE.matches("day__marked"))
        assertTrue(AnalyticsPrivacy.SNAKE_CASE.matches("day_marked"))
        assertEquals("phone", AnalyticsPrivacy.bannedWordIn("provider_phone_tapped"))
        assertEquals("amount", AnalyticsPrivacy.bannedWordIn("paid_amount"))
        assertEquals("contact", AnalyticsPrivacy.bannedWordIn("contact_added"))
        assertEquals("email", AnalyticsPrivacy.bannedWordIn("email_sent"))
        assertTrue("x".repeat(41).length > AnalyticsPrivacy.MAX_NAME_LENGTH)
    }

    @Test
    fun values_rejectFreeTextNumbersOk() {
        AnalyticsPrivacy.assertPrivate("e", mapOf(AnalyticsParams.ITEM_COUNT to 3, "flag" to true, AnalyticsParams.VALUE to 4.5))
        AnalyticsPrivacy.assertPrivate("e", mapOf(AnalyticsParams.STATUS to "PRESENT"))
        assertFails { AnalyticsPrivacy.assertPrivate("e", mapOf(AnalyticsParams.STATUS to "Raju paid 500")) }
        assertFails { AnalyticsPrivacy.assertPrivate("e", mapOf("unlisted_key" to "x")) }
        assertFails { AnalyticsPrivacy.assertPrivate("e", mapOf(AnalyticsParams.FORMAT to listOf("a"))) }
    }

    @Test
    fun retentionEvents_callSitesArePrivate() {
        AnalyticsPrivacy.assertPrivate(AnalyticsEvents.CATCH_UP_MARKED, mapOf(AnalyticsParams.ITEM_COUNT to 1))
        AnalyticsPrivacy.assertPrivate(AnalyticsEvents.CATCH_UP_DISMISSED, emptyMap())
        AnalyticsPrivacy.assertPrivate(AnalyticsEvents.REMINDER_TOGGLED, mapOf(AnalyticsParams.STATUS to "on"))
        AnalyticsPrivacy.assertPrivate(AnalyticsEvents.REMINDER_TOGGLED, mapOf(AnalyticsParams.STATUS to "off"))
        assertFails {
            AnalyticsPrivacy.assertPrivate(AnalyticsEvents.REMINDER_TOGGLED, mapOf(AnalyticsParams.STATUS to "07:30"))
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
        } catch (_: AssertionError) {
            return
        }
        fail("expected the privacy check to fail")
    }
}
