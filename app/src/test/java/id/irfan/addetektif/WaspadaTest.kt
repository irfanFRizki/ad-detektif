package id.irfan.addetektif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaspadaTest {
    private fun app(installer: String? = "com.android.vending", installedAt: Long = 1L) = SinyalApp(
        pkg = "sample.app", label = "Sample", sistem = false, installer = installer, installedAt = installedAt,
        izinSmsBaca = false, izinSmsKirim = false, aksesibilitasAktif = false, notifListenerAktif = false,
        adminAktif = false, tanpaIkon = false, izinMelayang = false, mintaPasangApp = false,
        cocokDaftarBahaya = false
    )

    @Test fun scoreAndLevelsUseSpecifiedThresholds() {
        val now = 10_000L
        assertEquals(null, Waspada.tingkat(app(), now))
        assertEquals("RENDAH", Waspada.tingkat(app(installer = "unlisted"), now))
        assertEquals("SEDANG", Waspada.tingkat(app().copy(izinSmsBaca = true), now))
        assertEquals("TINGGI", Waspada.tingkat(app().copy(cocokDaftarBahaya = true), now))
        assertEquals("TINGGI", Waspada.tingkat(app(installer = "unlisted").copy(izinSmsBaca = true), now))
    }

    @Test fun receiveSmsSignalFromOutsideStoreCoversReceiveSmsScanSignalAndReason() {
        val candidate = app(installer = "unlisted").copy(izinSmsBaca = true)
        assertEquals("TINGGI", Waspada.tingkat(candidate, 10_000L))
        assertTrue(Waspada.skor(candidate, 10_000L).second.contains("Dapat membaca atau menerima SMS"))
    }

    @Test fun ordinaryFdroidAppStaysBelowVisibilityThreshold() {
        assertEquals(null, Waspada.tingkat(app(installer = "org.fdroid.fdroid"), 10_000L))
        assertEquals(null, Waspada.tingkat(app(installer = "org.fdroid.basic"), 10_000L))
    }

    @Test fun dangerousPackageListIgnoresCommentsAndRejectsMalformedEntries() {
        val entries = Waspada.bacaDaftarBahaya(sequenceOf(
            "# Sumber: daftar kosong hingga terverifikasi",
            "",
            "com.example.verified # sumber: https://example.org/advisory",
            "not-a-package",
            " com.example.second "
        ))
        assertEquals(setOf("com.example.verified", "com.example.second"), entries)
    }

    @Test fun lureBonusRequiresRecentSideloadAndIndonesianTerm() {
        val now = 10 * 24 * 60 * 60 * 1000L
        val recent = app(installer = "unknown", installedAt = now - 7 * 24 * 60 * 60 * 1000L).copy(label = "Paket Anda")
        val old = recent.copy(installedAt = now - 7 * 24 * 60 * 60 * 1000L - 1)
        assertTrue(Waspada.skor(recent, now).second.any { it.contains("umpan") })
        assertTrue(Waspada.skor(old, now).second.none { it.contains("umpan") })
        assertEquals(null, Waspada.tingkat(recent.copy(installer = "com.android.vending", installedAt = 1L), now))
    }
}
