package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogShaMatcherTest {

    @Test
    fun matchHash_matchesCaseInsensitivelyAndRejectsInvalid() {
        val sampleSha = "a".repeat(64)
        val entries = listOf(CatalogHashEntry("Ubuntu 24.04", sampleSha, "Official Catalog"))
        val hit = CatalogShaMatcher.matchHash(sampleSha.uppercase(), entries)
        assertNotNull(hit)
        assertEquals("Ubuntu 24.04", hit?.title)

        assertNull(CatalogShaMatcher.matchHash("b".repeat(64), entries))
        assertNull(CatalogShaMatcher.matchHash("not-a-hash", entries))
    }

    @Test
    fun parseEntriesFromDistrosJson_extractsValid64CharHashes() {
        val sha = "0123456789abcdef".repeat(4)
        val json = """
            {"distros":[{"title":"Arch Linux","versions":[{"label":"Latest","sha256":"$sha"},{"label":"Bad","sha256":"123"}]}]}
        """.trimIndent()
        val parsed = CatalogShaMatcher.parseEntriesFromDistrosJson(json, "Catalog")
        assertEquals(1, parsed.size)
        assertEquals("Arch Linux — Latest", parsed[0].title)
        assertEquals(sha, parsed[0].sha256)
    }
}
