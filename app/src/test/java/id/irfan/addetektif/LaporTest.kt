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
}
