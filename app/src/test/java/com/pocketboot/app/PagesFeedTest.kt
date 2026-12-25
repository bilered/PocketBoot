package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PagesFeedTest {

    @Test
    fun parseEngineManifestJson_acceptsValidTrustedRelease() {
        val validSha = "a".repeat(64)
        val raw = """
            {
              "schemaVersion": 1,
              "engine": "ventoy",
              "version": "v1.1.19",
              "assetName": "ventoy-1.1.19-linux.tar.gz",
              "downloadUrl": "https://github.com/ventoy/Ventoy/releases/download/v1.1.19/ventoy-1.1.19-linux.tar.gz",
              "sha256": "${validSha.uppercase()}",
              "sizeBytes": 16777216,
              "releaseNotesUrl": "https://github.com/ventoy/Ventoy/releases/tag/v1.1.19"
            }
        """.trimIndent()
        val parsed = VentoyImageBuilder.parseEngineManifestJson(raw)
        assertNotNull(parsed)
        assertEquals("1.1.19", parsed!!.version)
        assertEquals(validSha, parsed.sha256)
        assertEquals(16777216L, parsed.sizeBytes)
        assertEquals("pages", parsed.source)
    }

    @Test
    fun parseEngineManifestJson_rejectsUntrustedOrHttpUrl() {
        val httpRaw = """
            {
              "version": "1.1.19",
              "downloadUrl": "http://github.com/ventoy/Ventoy/releases/download/v1.1.19/ventoy-1.1.19-linux.tar.gz"
            }
        """.trimIndent()
        assertNull(VentoyImageBuilder.parseEngineManifestJson(httpRaw))

        val untrustedRaw = """
            {
              "version": "1.1.19",
              "downloadUrl": "https://evil.example.com/ventoy-1.1.19-linux.tar.gz"
            }
        """.trimIndent()
        assertNull(VentoyImageBuilder.parseEngineManifestJson(untrustedRaw))
    }

    @Test
    fun parseEngineManifestJson_ignoresMalformedSha256() {
        val raw = """
            {
              "version": "1.1.19",
              "downloadUrl": "https://github.com/ventoy/Ventoy/releases/download/v1.1.19/ventoy-1.1.19-linux.tar.gz",
              "sha256": "not-a-valid-hash"
            }
        """.trimIndent()
        val parsed = VentoyImageBuilder.parseEngineManifestJson(raw)
        assertNotNull(parsed)
        assertEquals("", parsed!!.sha256)
    }
}
