package io.github.fate_grand_automata.localization

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LocalizedResourcesConsistencyTest {
    private val localeDirs = listOf(
        "values",
        "values-ja",
        "values-b+zh+CN",
        "values-b+zh+TW",
        "values-ko",
        "values-vi",
    )

    private val resDir: File by lazy {
        generateSequence(File(".").canonicalFile) { it.parentFile }
            .map { File(it, "app/src/main/res") }
            .firstOrNull { File(it, "values/localized.xml").isFile }
            ?: error("Could not locate app/src/main/res from ${System.getProperty("user.dir")}")
    }

    private val placeholderRegex = Regex("""%((?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[A-Za-z])""")

    private fun parseLocale(locale: String): Map<String, String> {
        val file = File(resDir, "$locale/localized.xml")
        assertTrue(file.isFile, "Missing $file")
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val nodes = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
        val result = linkedMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as Element
            val name = element.getAttribute("name")
            assertTrue(!result.containsKey(name), "$file has duplicate string key: $name")
            result[name] = element.textContent.orEmpty()
        }
        return result
    }

    private fun attackKeys(keys: Map<String, String>): Set<String> = keys.keys.filter {
        it == "skill_maker_atk_servant_np" ||
            it.startsWith("fga_po_atk_") ||
            it.startsWith("fga_po_summary_")
    }.toSet()

    private fun placeholders(text: String): List<String> =
        placeholderRegex.findAll(text).map { it.value }.sorted().toList()

    @Test
    fun allSixLocalesShareAttackAndSummaryKeySets() {
        val english = attackKeys(parseLocale("values"))
        assertTrue(english.size >= 27, "Unexpectedly few Attack/summary keys: $english")
        for (locale in localeDirs) {
            assertEquals(
                english,
                attackKeys(parseLocale(locale)),
                "Attack/summary keys differ in $locale",
            )
        }
    }

    @Test
    fun formatPlaceholdersMatchEnglishForEveryTranslatedKey() {
        val english = parseLocale("values")
        for (locale in localeDirs.drop(1)) {
            val translated = parseLocale(locale)
            val mismatches = translated.mapNotNull { (key, value) ->
                val source = english[key] ?: return@mapNotNull null
                val expected = placeholders(source)
                val actual = placeholders(value)
                if (expected == actual) {
                    null
                } else {
                    "$key: expected $expected but was $actual"
                }
            }
            assertTrue(
                mismatches.isEmpty(),
                "$locale placeholder mismatches:\n${mismatches.joinToString("\n")}",
            )
        }
    }
}
