package com.postpole.gharkhata.analytics

import java.io.File
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps docs/analytics-events.md in sync with [AnalyticsEvents]: every constant has exactly one table row
 * (first column, name in backticks) and every row names an existing constant.
 */
class AnalyticsEventsCatalogueTest {

    data class Diff(val missing: List<String>, val extra: List<String>, val duplicates: List<String>) {
        val isClean get() = missing.isEmpty() && extra.isEmpty() && duplicates.isEmpty()

        fun message(): String = buildList {
            if (missing.isNotEmpty()) add("Missing from docs/analytics-events.md: ${missing.joinToString()}")
            if (extra.isNotEmpty()) add("In docs/analytics-events.md but not in AnalyticsEvents: ${extra.joinToString()}")
            if (duplicates.isNotEmpty()) add("Listed more than once in docs/analytics-events.md: ${duplicates.joinToString()}")
        }.joinToString("\n")
    }

    companion object {
        private val ROW = Regex("""^\|\s*`([a-z0-9_]+)`\s*\|""")

        /** Event names from the first column of every table row, in file order (duplicates kept). */
        fun parseNames(text: String): List<String> =
            text.replace("\r\n", "\n").lineSequence().mapNotNull { ROW.find(it)?.groupValues?.get(1) }.toList()

        fun diff(constants: Collection<String>, docNames: List<String>): Diff = Diff(
            missing = constants.filter { it !in docNames }.sorted(),
            extra = docNames.distinct().filter { it !in constants }.sorted(),
            duplicates = docNames.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted(),
        )

        fun eventConstants(): List<String> = AnalyticsEvents::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java }
            .map { it.apply { isAccessible = true }.get(null) as String }

        private fun docFile(): File {
            // Gradle runs unit tests with the module dir (app/) as working directory.
            val rel = "docs/analytics-events.md"
            return listOf(File(rel), File("../$rel"), File("app/$rel")).firstOrNull { it.isFile }
                ?: error("Cannot find $rel from ${File(".").absoluteFile.normalize()}")
        }
    }

    @Test
    fun catalogue_matches_AnalyticsEvents() {
        val constants = eventConstants()
        assertTrue("No event constants found by reflection", constants.isNotEmpty())
        val d = diff(constants, parseNames(docFile().readText()))
        assertTrue(d.message(), d.isClean)
    }

    // --- parser tests on inline samples ---

    private val sample = """
        | Event | When | Parameters | Free / Pro |
        |---|---|---|---|
        | `alpha` | first | none | Both |
        | `beta` | second | status | Pro |
    """.trimIndent()

    @Test
    fun parser_reads_names_and_skips_header_and_separator() {
        assertEquals(listOf("alpha", "beta"), parseNames(sample))
    }

    @Test
    fun clean_sample_has_no_diff() {
        assertTrue(diff(listOf("alpha", "beta"), parseNames(sample)).isClean)
    }

    @Test
    fun missing_name_is_reported() {
        val d = diff(listOf("alpha", "beta", "gamma"), parseNames(sample))
        assertEquals(listOf("gamma"), d.missing)
        assertTrue(d.message().contains("gamma"))
    }

    @Test
    fun extra_name_is_reported() {
        val d = diff(listOf("alpha"), parseNames(sample))
        assertEquals(listOf("beta"), d.extra)
        assertTrue(d.message().contains("beta"))
    }

    @Test
    fun duplicate_row_is_reported() {
        val d = diff(listOf("alpha", "beta"), parseNames(sample + "\n| `alpha` | again | none | Both |"))
        assertEquals(listOf("alpha"), d.duplicates)
        assertTrue(d.missing.isEmpty() && d.extra.isEmpty())
    }

    @Test
    fun reflection_finds_known_constants() {
        val c = eventConstants()
        assertTrue(AnalyticsEvents.APP_OPEN in c)
        assertTrue(AnalyticsEvents.REMINDER_TOGGLED in c)
    }
}
