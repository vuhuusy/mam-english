package app.mamenglish.ui.dictionary

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.dictionary.pack.DictHit
import app.mamenglish.data.dictionary.pack.DictionaryPackManager
import app.mamenglish.data.dictionary.pack.PackInfo
import app.mamenglish.data.dictionary.pack.WordLevel
import app.mamenglish.data.settings.ThemeMode
import app.mamenglish.ui.theme.MamTheme

/** Fixed states for previews and screenshot tests. Meanings are ASCII: UI text comes from resources. */
internal object DictionarySamples {
    private val ready = DictionaryPackManager.State.Ready(PackInfo("dict-v2", "2026-11-01", 1_414_105, 250_000, 120_000_000, emptyList()))

    private val hits = listOf(
        DictHit(1, "memory", "/\u02c8m\u025bm.\u0259.\u0279i/", WordLevel.NGSL, "su nho, tri nho, ky uc", "The ability of the brain to record information."),
        DictHit(2, "memory care", null, null, null, "The care of a patient suffering from a memory disorder."),
        DictHit(3, "memory board", null, null, null, "an electronic memory device"),
        DictHit(4, "memorandum", "/\u02ccm\u025bm.\u0259\u02c8\u0279\u00e6n.d\u0259m/", WordLevel.NAWL, "ban ghi nho", "A written business communication."),
        DictHit(5, "memory page", null, null, null, "A page in a book (e.g., a scrapbook) where one can write down special memories and keepsakes."),
    )

    val results = DictionaryUiState(query = "memory", packResults = hits, pack = ready)
    val vietnamese = DictionaryUiState(query = "tr\u00ed nh\u1edb", pack = ready, vietnameseInput = true)
    val recent = DictionaryUiState(pack = ready, recent = listOf("memory", "remember", "take off", "although"))
    val noPack = DictionaryUiState(pack = DictionaryPackManager.State.NotInstalled)
}

@Composable
private fun Frame(state: DictionaryUiState, dark: Boolean = false) {
    MamTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
        DictionaryContent(state, ExplainLang.VI, DictionaryActions())
    }
}

@Preview(name = "Results", showBackground = true)
@Composable
private fun PreviewResults() = Frame(DictionarySamples.results)

@Preview(name = "Results, dark", showBackground = true)
@Composable
private fun PreviewResultsDark() = Frame(DictionarySamples.results, dark = true)

@Preview(name = "Vietnamese input", showBackground = true)
@Composable
private fun PreviewVietnamese() = Frame(DictionarySamples.vietnamese)

@Preview(name = "Recent", showBackground = true)
@Composable
private fun PreviewRecent() = Frame(DictionarySamples.recent)

@Preview(name = "No pack", showBackground = true)
@Composable
private fun PreviewNoPack() = Frame(DictionarySamples.noPack)
