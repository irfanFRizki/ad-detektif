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

class ClientMatchTest {
    private val v4 = ClientMatch.key("192.168.7.245")!!
    private val v6 = ClientMatch.key("fd92:709b:489b:0:702e:55f6:937e:81cf")!!
    private val locals = setOf(v4, v6)

    @org.junit.Test fun matchesIpv4WithAndWithoutPort() {
        org.junit.Assert.assertTrue(ClientMatch.matches("192.168.7.245", locals))
        org.junit.Assert.assertTrue(ClientMatch.matches("192.168.7.245:5353", locals))
        org.junit.Assert.assertFalse(ClientMatch.matches("192.168.7.246", locals))
    }

    @org.junit.Test fun matchesIpv6InCompressedAndBracketedForms() {
        org.junit.Assert.assertTrue(ClientMatch.matches("fd92:709b:489b::702e:55f6:937e:81cf", locals))
        org.junit.Assert.assertTrue(ClientMatch.matches("FD92:709B:489B:0:702E:55F6:937E:81CF", locals))
        org.junit.Assert.assertTrue(ClientMatch.matches("[fd92:709b:489b:0:702e:55f6:937e:81cf]:53", locals))
        org.junit.Assert.assertFalse(ClientMatch.matches("fd92:709b:489b:0:d0f1:a2f0:c12c:539c", locals))
    }

    @org.junit.Test fun ignoresHostnamesAndBlank() {
        org.junit.Assert.assertNull(ClientMatch.key("HP_IRFAN"))
        org.junit.Assert.assertNull(ClientMatch.key("bad"))
        org.junit.Assert.assertNull(ClientMatch.key(""))
    }
}
