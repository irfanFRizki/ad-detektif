package id.irfan.addetektif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IklanSistemTest {
    private fun k(pkg: String, n: Int, inti: Boolean = false, label: String = pkg) =
        KomponenSistem(pkg, label, "", "", true, n, inti)

    @Test fun coreComponentFirstThenMostShown() {
        val urut = IklanSistem.urut(listOf(k("b", 1), k("msa", 0, inti = true), k("a", 9)))
        assertEquals(listOf("msa", "a", "b"), urut.map { it.pkg })
    }

    @Test fun catalogHasUniquePackagesAndSteps() {
        assertEquals(IklanSistem.katalog.size, IklanSistem.katalog.map { it.pkg }.toSet().size)
        assertTrue(IklanSistem.katalog.all { it.langkah.isNotBlank() && it.peran.isNotBlank() })
        assertTrue(IklanSistem.katalog.any { it.inti })
    }
}
