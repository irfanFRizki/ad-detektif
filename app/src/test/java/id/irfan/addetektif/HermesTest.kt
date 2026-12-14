package id.irfan.addetektif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HermesTest {
    @Test fun normalizeBaseAddsSchemeAndV1AndStripsChatPath() {
        assertEquals("http://192.168.7.1:20128/v1", Hermes.normalizeBase("192.168.7.1:20128"))
        assertEquals("http://192.168.7.1:20128/v1", Hermes.normalizeBase("http://192.168.7.1:20128/v1/chat/completions"))
        assertEquals("http://192.168.7.1:20128/v1", Hermes.normalizeBase(""))
    }

    @Test fun contextPromptIdentifiesSourceAndPreservesOnlyProvidedData() {
        val prompt = Hermes.buildContextPrompt("SDK", "Paket Foto (x.y): Google AdMob")
        assertTrue(prompt.contains("tab SDK"))
        assertTrue(prompt.contains("Paket Foto (x.y): Google AdMob"))
        assertTrue(!prompt.contains("API key"))
        assertTrue(Hermes.buildContextPrompt("LOG", "x".repeat(13_000)).length < 13_000)
    }

    @Test fun parseReplyReadsFirstChoice() {
        assertEquals("halo", Hermes.parseReply("""{"choices":[{"message":{"content":" halo "}}]}"""))
        assertEquals("", Hermes.parseReply("""{"choices":[]}"""))
    }

    @Test fun promptContainsPackageAndReasonsButNoKey() {
        val app = SinyalApp("x.y", "Paket Foto", false, null, 1L, true, false, false, false, false, false, false, false, false)
        val p = Hermes.buildPrompt(listOf(app), 10_000L)
        assertTrue(p.contains("x.y")); assertTrue(p.contains("Dapat membaca atau menerima SMS"))
    }
}
