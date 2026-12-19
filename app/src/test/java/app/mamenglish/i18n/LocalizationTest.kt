package app.mamenglish.i18n

import app.mamenglish.platform.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Resource parity between English (default) and Vietnamese, and a guard against hardcoded UI text. */
class LocalizationTest {
    private data class Res(val strings: Map<String, String>, val plurals: Map<String, Map<String, String>>, val arrays: Map<String, List<String>>)

    private fun load(dir: String): Res {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$dir/strings.xml"))
        fun nodes(tag: String) = doc.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
        val strings = nodes("string").associate { it.getAttribute("name") to it.textContent }
        val plurals = nodes("plurals").associate { p ->
            p.getAttribute("name") to p.getElementsByTagName("item").let { l -> (0 until l.length).map { l.item(it) as Element }.associate { it.getAttribute("quantity") to it.textContent } }
        }
        val arrays = nodes("string-array").associate { a ->
            a.getAttribute("name") to a.getElementsByTagName("item").let { l -> (0 until l.length).map { l.item(it).textContent } }
        }
        return Res(strings, plurals, arrays)
    }

    private val en = load("values")
    private val vi = load("values-vi")
    private val placeholder = Regex("%(\\d+\\$)?[sd]")
    private fun ph(s: String) = placeholder.findAll(s).map { it.value }.sorted().toList()

    @Test
    fun bothLocalesHaveTheSameKeys() {
        assertEquals(en.strings.keys, vi.strings.keys)
        assertEquals(en.plurals.keys, vi.plurals.keys)
        assertEquals(en.arrays.keys, vi.arrays.keys)
        en.arrays.forEach { (k, v) -> assertEquals(k, v.size, vi.arrays.getValue(k).size) }
    }

    @Test
    fun placeholdersMatchAcrossLocales() {
        en.strings.forEach { (k, v) -> assertEquals(k, ph(v), ph(vi.strings.getValue(k))) }
        en.plurals.forEach { (k, forms) ->
            assertTrue("$k needs one/other in English", forms.keys.containsAll(setOf("one", "other")))
            val expected = ph(forms.getValue("other"))
            forms.values.forEach { assertEquals(k, expected, ph(it)) }
            vi.plurals.getValue(k).values.forEach { assertEquals(k, expected, ph(it)) }
        }
    }

    @Test
    fun noEmptyTranslations() {
        (en.strings + vi.strings).forEach { (k, v) -> assertTrue(k, v.isNotBlank()) }
    }

    @Test
    fun englishDefaultIsReallyEnglish() {
        // The default (fallback) table must not contain Vietnamese text, except the brand name.
        val vietnamese = Regex("[ăâđêôơưạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ]", RegexOption.IGNORE_CASE)
        en.strings.filterKeys { it !in setOf("app_name", "app_version") }
            .filterValues { vietnamese.containsMatchIn(it.replace("Mầm English", "").replace("Hồ Ngọc Đức", "")) }
            .let { assertEquals("Vietnamese text in values/strings.xml", emptyMap<String, String>(), it) }
    }

    @Test
    fun noHardcodedVietnameseInUiCode() {
        // UI strings must come from resources. Allowed: the language name shown in its own language.
        val allowed = setOf("Tiếng Việt", "Mầm English")
        val literal = Regex("\"([^\"\\\\]*[ăâđêôơưạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ][^\"\\\\]*)\"", RegexOption.IGNORE_CASE)
        val offenders = listOf("src/main/java/app/mamenglish/ui", "src/main/java/app/mamenglish/widget")
            .flatMap { File(it).walkTopDown().filter { f -> f.extension == "kt" }.toList() }
            .flatMap { f ->
                f.readLines().withIndex()
                    .filter { (_, line) -> !line.trimStart().startsWith("//") && !line.trimStart().startsWith("*") }
                    .flatMap { (i, line) -> literal.findAll(line).map { it.groupValues[1] }.filter { it !in allowed }.map { "${f.name}:${i + 1}: $it" } }
            }
        assertEquals(emptyList<String>(), offenders)
    }
}

class AppLanguageTest {
    @Test
    fun parsesTags() {
        assertEquals(AppLanguage.VI, AppLanguage.fromTag("vi"))
        assertEquals(AppLanguage.VI, AppLanguage.fromTag("vi-VN"))
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("en-GB"))
        assertNull(AppLanguage.fromTag("fr-FR"))
        assertNull(AppLanguage.fromTag(null))
    }

    @Test
    fun firstRunDefaultFallsBackToEnglish() {
        assertEquals(AppLanguage.VI, AppLanguage.defaultFor("vi-VN"))
        assertEquals(AppLanguage.EN, AppLanguage.defaultFor("en-US"))
        assertEquals(AppLanguage.EN, AppLanguage.defaultFor("ja-JP"))
        assertEquals(AppLanguage.EN, AppLanguage.defaultFor(null))
    }
}
