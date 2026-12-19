package app.mamenglish.data.dictionary

import app.mamenglish.data.dictionary.pack.OfflineDictionary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class SearchHistoryTest {

    @Test
    fun newestFirstDedupedAndCapped() {
        var list = emptyList<String>()
        listOf("memory", "run", "Memory", "  ", "take off").forEach { list = SearchHistory.push(list, it, max = 3) }
        assertEquals(listOf("take off", "Memory", "run"), list)
        assertEquals(3, SearchHistory.push(list, "new", max = 3).size)
    }

    @Test
    fun vietnameseInputIsDetectedInAnyUnicodeForm() {
        assertTrue(OfflineDictionary.looksVietnamese("trí nhớ"))
        // Some keyboards send base letters followed by combining marks.
        assertTrue(OfflineDictionary.looksVietnamese(Normalizer.normalize("trí nhớ", Normalizer.Form.NFD)))
        assertTrue(OfflineDictionary.looksVietnamese("ĐẸP"))
        assertFalse(OfflineDictionary.looksVietnamese("memory"))
        assertFalse(OfflineDictionary.looksVietnamese("take off"))
    }
}
