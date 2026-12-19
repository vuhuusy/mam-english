package app.mamenglish.data.voice

import org.junit.Assert.assertEquals
import org.junit.Test

/** Must match scripts/voice/texts.py key(): whitespace collapsed, trimmed, NFC. */
class VoiceKeyTest {
    @Test
    fun collapsesWhitespaceAndTrims() {
        assertEquals("Can I borrow your ladder?", VoicePacks.key("  Can I\\tborrow   your\\nladder? ".replace("\\t", "\t").replace("\\n", "\n")))
    }

    @Test
    fun normalisesToNfc() {
        assertEquals("café", VoicePacks.key("cafe\u0301"))
    }
}
