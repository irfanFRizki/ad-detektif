package id.irfan.addetektif

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryLogDomainsTest {
    @Test fun questionHostVariants() {
        assertEquals("ads.example", QueryLogDomains.questionHost(JSONObject("""{"host":"ads.example"}""")))
        assertEquals("ads.example", QueryLogDomains.questionHost(JSONObject("""{"NaMe":"ads.example."}""")))
        assertEquals("ads.example", QueryLogDomains.questionHost(JSONObject("""{"host":"","name":"ads.example"}""")))
        assertEquals("ads.example", QueryLogDomains.questionHost("ads.example."))
        assertEquals("", QueryLogDomains.questionHost(""))
        assertEquals("fallback.example", QueryLogDomains.questionHost(JSONObject("{}"), JSONObject("""{"DoMaIn":"fallback.example."}""")))
    }

    @Test fun ruleDomainVariants() {
        assertEquals("ads.example", QueryLogDomains.ruleDomain("||ads.example^"))
        assertEquals("ads.example", QueryLogDomains.ruleDomain("127.0.0.1 ads.example"))
        assertEquals("", QueryLogDomains.ruleDomain("@@||ads.example^"))
        assertEquals("", QueryLogDomains.ruleDomain(""))
    }

    @Test fun timeWindowAndReturnedLogOverlap() {
        assertTrue(QueryLogWindow.contains(10_000, 15_000, 20_000))
        assertFalse(QueryLogWindow.contains(9_999, 15_000, 20_000))
        assertTrue(QueryLogWindow.overlaps(10_000, 20_000, 19_000, 30_000))
        assertFalse(QueryLogWindow.overlaps(10_000, 20_000, 21_000, 30_000))
    }
}
