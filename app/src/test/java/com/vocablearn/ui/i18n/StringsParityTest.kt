package com.vocablearn.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards rule 5 of the operating rules: every user-visible string ships in **both** locales,
 * with the same format arguments. A missing key crashes at runtime for zh-CN users only; a
 * dropped `%1$s` crashes for everyone. Both are cheap to catch here.
 *
 * Unit test (no device): it reads the two `strings.xml` files as text.
 */
class StringsParityTest {

    @Test
    fun `english and chinese string files declare the same keys`() {
        val en = strings("values")
        val zh = strings("values-zh-rCN")

        val missingInZh = (en.keys - zh.keys).sorted()
        val missingInEn = (zh.keys - en.keys).sorted()

        assertEquals("zh-CN is missing: $missingInZh", emptyList<String>(), missingInZh)
        assertEquals("values/ is missing: $missingInEn", emptyList<String>(), missingInEn)
    }

    @Test
    fun `no locale ships an empty string`() {
        listOf("values", "values-zh-rCN").forEach { folder ->
            strings(folder).filterValues { it.isBlank() }.keys.sorted().let { blanks ->
                assertEquals("$folder has blank strings: $blanks", emptyList<String>(), blanks)
            }
        }
    }

    @Test
    fun `format arguments match across locales`() {
        val en = strings("values")
        val zh = strings("values-zh-rCN")
        (en.keys intersect zh.keys).sorted().forEach { key ->
            val enArgs = placeholders(en.getValue(key))
            val zhArgs = placeholders(zh.getValue(key))
            assertEquals("$key format args differ (en=$enArgs zh=$zhArgs)", enArgs, zhArgs)
        }
    }

    @Test
    fun `string resources are declared exactly once each`() {
        val raw = resourceFile("values").readText()
        val keys = REGEX_STRING_NAME.findAll(raw).map { it.groupValues[1] }.toList()
        val duplicates = keys.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.sorted()
        assertEquals("duplicate string names: $duplicates", emptyList<String>(), duplicates)
    }

    // ---- helpers -------------------------------------------------------------------------

    private fun strings(folder: String): Map<String, String> =
        REGEX_STRING.findAll(resourceFile(folder).readText())
            .associate { match ->
                val name = match.groupValues[1]
                // Trim the indentation/newlines of multi-line literals, unescape the XML apostrophe.
                val value = match.groupValues[2].trim().replace("\\'", "'")
                name to value
            }

    private fun placeholders(value: String): List<String> =
        REGEX_PLACEHOLDER.findAll(value).map { it.value }.sorted().toList()

    /** Unit tests run from the module directory; fall back to the repo root just in case. */
    private fun resourceFile(folder: String): File {
        val candidates = listOf(
            File("src/main/res/$folder/strings.xml"),
            File("app/src/main/res/$folder/strings.xml"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("strings.xml not found; looked in ${candidates.map { it.absolutePath }}")
    }

    private companion object {
        val REGEX_STRING_NAME = Regex("""<string\s+name="([^"]+)"""")
        val REGEX_STRING = Regex("""<string\s+name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        val REGEX_PLACEHOLDER = Regex("""%(\d+\$)?[a-zA-Z]""")
    }
}
