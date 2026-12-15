package id.irfan.addetektif

import org.junit.Assert.assertEquals
import org.junit.Test

class LaporTest {
    @Test fun recencyBonusFavorsFreshEvents() {
        assertEquals(20, Lapor.recency(5))
        assertEquals(10, Lapor.recency(90))
        assertEquals(0, Lapor.recency(200))
    }

    @Test fun sdkEvidenceOutranksContextAndOverlay() {
        val ranked = Lapor.rank(mapOf(
            "app.konteks" to listOf(Bukti(15, "konteks")),
            "app.overlay" to listOf(Bukti(45, "overlay")),
            "app.iklan" to listOf(Bukti(110, "sdk"), Bukti(25, "terpasang"))
        ))
        assertEquals(listOf("app.iklan", "app.overlay", "app.konteks"), ranked.map { it.first })
        assertEquals("sdk", ranked.first().second.first().alasan)
    }

    @Test fun rankKeepsOnlyTopFive() {
        val many = (1..8).associate { "p$it" to listOf(Bukti(it, "x")) }
        assertEquals(listOf("p8", "p7", "p6", "p5", "p4"), Lapor.rank(many).map { it.first })
    }

    private fun q(time: Long, host: String, client: String, reason: String = "NotFilteredNotFound") =
        QueryEntry(time, host, "", "A", client, reason, "", "", "", "", 0.0)

    @Test fun dnsHitsOnlyFromThisPhoneInsideTheWindowAdsFirst() {
        val ts = 1_000_000L
        val phone = setOf(ClientMatch.key("192.168.7.245")!!)
        val hits = Lapor.ringkasDns(listOf(
            q(ts - 10_000, "cdn.example.com", "192.168.7.245"),
            q(ts - 20_000, "ads.applovin.com", "192.168.7.245"),
            q(ts - 20_000, "ads.applovin.com", "192.168.7.245"),
            q(ts - 15_000, "googleads.g.doubleclick.net", "192.168.7.245", "FilteredBlackList"),
            q(ts - 10_000, "ads.other-phone.com", "192.168.7.99"),
            q(ts - 300_000, "old.ads.example.com", "192.168.7.245")
        ), phone, ts)
        assertEquals(listOf("ads.applovin.com", "googleads.g.doubleclick.net", "cdn.example.com"), hits.map { it.host })
        assertEquals(2, hits.first().n)
        assertEquals(true, hits[1].blocked)
        assertEquals(false, hits.last().iklan)
    }

    @Test fun adDomainHeuristic() {
        assertEquals(true, Lapor.domainIklan("ads.unity3d.com"))
        assertEquals(true, Lapor.domainIklan("ad-x.example.net"))
        assertEquals(false, Lapor.domainIklan("static.cdn.example.com"))
        assertEquals(false, Lapor.domainIklan("download.example.com"))
    }
}
