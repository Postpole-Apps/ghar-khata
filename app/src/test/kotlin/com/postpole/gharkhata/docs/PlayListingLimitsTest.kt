package com.postpole.gharkhata.docs

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the Play listing copy inside the Play Console limits and keeps the
 * hand-written counts in the headings honest.
 *
 * Layout of the docs (all three files):
 *  - a heading line "Title (N chars, limit L)", "Short description (...)" or
 *    "Full description (...)", written with one or two leading '#';
 *  - the body is every line up to the next heading, with leading and trailing
 *    blank lines removed;
 *  - lines starting with "Internal note" are owner notes, never pasted into Play,
 *    and are not counted.
 * Counts are in Unicode code points, line breaks count as one.
 */
class PlayListingLimitsTest {

    data class Field(val name: String, val claimed: Int, val limit: Int, val actual: Int)

    companion object {
        private val HEADING = Regex("""^#{1,2}\s+(.+?)\s*\((\d+) chars, limit (\d+)\)\s*$""")
        private val ANY_HEADING = Regex("""^#{1,6}\s""")
        private val FIELD_LIMITS = mapOf("Title" to 30, "Short description" to 80, "Full description" to 4000)

        fun codePoints(s: String): Int = s.codePointCount(0, s.length)

        /** Parses every counted field (title, short and full description) out of a listing doc. */
        fun parse(text: String): List<Field> {
            val lines = text.replace("\r\n", "\n").split("\n")
            val result = mutableListOf<Field>()
            var i = 0
            while (i < lines.size) {
                val m = HEADING.matchEntire(lines[i])
                if (m == null) {
                    i++
                    continue
                }
                val body = mutableListOf<String>()
                i++
                while (i < lines.size && !ANY_HEADING.containsMatchIn(lines[i])) {
                    if (!lines[i].startsWith("Internal note")) body += lines[i]
                    i++
                }
                val name = m.groupValues[1]
                result += Field(
                    name = name,
                    claimed = m.groupValues[2].toInt(),
                    limit = m.groupValues[3].toInt(),
                    actual = codePoints(body.joinToString("\n").trim('\n')),
                )
            }
            return result
        }

        /** Human-readable problems for one doc; empty when the doc is fine. */
        fun problems(label: String, text: String): List<String> {
            val fields = parse(text)
            val out = mutableListOf<String>()
            for (name in FIELD_LIMITS.keys) {
                if (fields.none { it.name == name }) out += "$label: no '$name (N chars, limit L)' heading found"
            }
            for (f in fields) {
                val limit = FIELD_LIMITS[f.name]
                if (limit != null && f.limit != limit) {
                    out += "$label: ${f.name} heading says limit ${f.limit}, Play limit is $limit"
                }
                if (f.actual > f.limit) out += "$label: ${f.name} has ${f.actual} chars, over limit ${f.limit}"
                if (f.actual != f.claimed) {
                    out += "$label: ${f.name} heading says ${f.claimed} chars, real count is ${f.actual}"
                }
            }
            return out
        }

        private fun docFile(name: String): File {
            // Gradle runs unit tests with the module dir (app/) as working directory.
            val rel = "docs/$name"
            return listOf(File(rel), File("../$rel"), File("app/$rel")).firstOrNull { it.isFile }
                ?: error("Cannot find $rel from ${File(".").absoluteFile.normalize()}")
        }
    }

    @Test
    fun enUs_listing_is_within_limits_and_counts_match() = checkDoc("play-listing-en-US.md")

    @Test
    fun hiIn_listing_is_within_limits_and_counts_match() = checkDoc("play-listing-hi-IN.md")

    @Test
    fun enIn_listing_is_within_limits_and_counts_match() = checkDoc("play-listing.md")

    private fun checkDoc(name: String) {
        val p = problems(name, docFile(name).readText())
        assertTrue(p.joinToString("\n"), p.isEmpty())
    }

    // --- parser tests on inline samples ---

    private fun sample(title: String, claimed: Int = title.length, limit: Int = 30) =
        "# Title ($claimed chars, limit $limit)\n\n$title\n\n" +
            "## Short description (3 chars, limit 80)\n\nabc\n\n" +
            "## Full description (5 chars, limit 4000)\n\nab\ncd\n"

    @Test
    fun parser_accepts_exact_limit() {
        val t = "a".repeat(30)
        assertEquals(emptyList<String>(), problems("s", sample(t)))
    }

    @Test
    fun parser_flags_over_limit() {
        val t = "a".repeat(31)
        val p = problems("s", sample(t))
        assertEquals(1, p.size)
        assertTrue(p[0], p[0].contains("over limit 30"))
    }

    @Test
    fun parser_flags_wrong_count() {
        val p = problems("s", sample("hello", claimed = 7))
        assertEquals(1, p.size)
        assertTrue(p[0], p[0].contains("says 7") && p[0].contains("real count is 5"))
    }

    @Test
    fun parser_counts_code_points_not_utf16_units() {
        // One emoji is two UTF-16 units but one code point.
        val fields = parse(sample("a😀b"))
        assertEquals(3, fields.first { it.name == "Title" }.actual)
    }

    @Test
    fun parser_ignores_internal_note_and_counts_line_breaks() {
        val text = "## Full description (5 chars, limit 4000)\n\nab\ncd\n\nInternal note, skip me.\n\n## Other\n"
        assertEquals(5, parse(text).single().actual)
    }

    @Test
    fun parser_reports_missing_headings() {
        val p = problems("s", "# Title (1 chars, limit 30)\n\na\n")
        assertTrue(p.any { it.contains("Short description") })
        assertTrue(p.any { it.contains("Full description") })
    }
}
