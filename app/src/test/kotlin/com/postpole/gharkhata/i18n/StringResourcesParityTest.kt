package com.postpole.gharkhata.i18n

import java.io.File
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.xml.sax.InputSource

/**
 * Guards against missing Hindi translations and mismatched format placeholders,
 * which would otherwise crash at runtime with IllegalFormatException.
 */
class StringResourcesParityTest {

    private val dollar = '$'

    /** key -> placeholders (set of "index:conversion"). */
    private fun parse(xml: String): Map<String, Set<String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(InputSource(StringReader(xml)))
        val result = linkedMapOf<String, Set<String>>()
        val root = doc.documentElement.childNodes
        for (i in 0 until root.length) {
            val el = root.item(i) as? Element ?: continue
            if (el.getAttribute("translatable") == "false") continue
            val name = el.getAttribute("name")
            when (el.tagName) {
                "string" -> result["string:$name"] = placeholders(el.textContent)
                "plurals" -> {
                    // Quantity items may legitimately omit the number (e.g. "one"), so
                    // compare the union of placeholders across all items.
                    val items = el.getElementsByTagName("item")
                    val all = mutableSetOf<String>()
                    for (j in 0 until items.length) all += placeholders(items.item(j).textContent)
                    result["plurals:$name"] = all
                }
                "string-array" -> {
                    val items = el.getElementsByTagName("item")
                    for (j in 0 until items.length) {
                        result["array:$name[$j]"] = placeholders(items.item(j).textContent)
                    }
                }
            }
        }
        return result
    }

    private val formatRegex = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?([a-zA-Z%])")

    private fun placeholders(text: String): Set<String> {
        var next = 1
        val out = mutableSetOf<String>()
        for (m in formatRegex.findAll(text)) {
            val conv = m.groupValues[2]
            if (conv == "%" || conv == "n") continue
            val idx = m.groupValues[1].takeIf { it.isNotEmpty() }?.dropLast(1)?.toInt() ?: next++
            out += "$idx:${conv.lowercase()}"
        }
        return out
    }

    /** Returns human-readable problems; empty when the two files are in parity. */
    private fun compare(defaultXml: String, translatedXml: String): List<String> {
        val base = parse(defaultXml)
        val tr = parse(translatedXml)
        val problems = mutableListOf<String>()
        for ((key, ph) in base) {
            val other = tr[key]
            if (other == null) {
                problems += "Missing in Hindi: $key"
            } else if (other != ph) {
                problems += "Placeholder mismatch for $key: en=${ph.sorted()} hi=${other.sorted()}"
            }
        }
        return problems
    }

    private fun resFile(dir: String): File {
        val rel = "src/main/res/$dir/strings.xml"
        return listOf(File(rel), File("app/$rel")).first { it.exists() }
    }

    @Test
    fun hindiStringsMatchDefaultStrings() {
        val problems = compare(resFile("values").readText(), resFile("values-hi").readText())
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun detectsMissingKeyAndPlaceholderMismatch() {
        val en = """<resources>
            <string name="a">Hello %1${dollar}s</string>
            <string name="b">Count %1${dollar}d</string>
            <string name="c">Missing</string>
            <string name="skip" translatable="false">%s</string>
            <plurals name="p"><item quantity="one">%d day</item><item quantity="other">%d days</item></plurals>
        </resources>"""
        val hi = """<resources>
            <string name="a">नमस्ते %1${dollar}s</string>
            <string name="b">गिनती %1${dollar}s</string>
            <plurals name="p"><item quantity="one">दिन</item><item quantity="other">%d दिन</item></plurals>
        </resources>"""
        val problems = compare(en, hi)
        assertEquals(2, problems.size)
        assertTrue(problems.any { it.startsWith("Placeholder mismatch for string:b") })
        assertTrue(problems.any { it == "Missing in Hindi: string:c" })
    }
}
