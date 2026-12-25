package com.pocketboot.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class CatalogHashEntry(
    val title: String,
    val sha256: String,
    val sourceLabel: String = "Official Catalog"
)

data class CatalogShaMatch(
    val title: String,
    val sourceLabel: String
)

/**
 * Pure-JVM matcher that checks a locally computed ISO SHA-256 against the built-in
 * and cached official distro catalogs (and download history expected hashes).
 */
object CatalogShaMatcher {

    fun matchHash(sha256Hex: String, entries: List<CatalogHashEntry>): CatalogShaMatch? {
        val needle = sha256Hex.trim().lowercase(Locale.ROOT)
        if (needle.length != 64 || !needle.all { it in '0'..'9' || it in 'a'..'f' }) return null
        val hit = entries.firstOrNull { it.sha256.trim().lowercase(Locale.ROOT) == needle } ?: return null
        return CatalogShaMatch(title = hit.title, sourceLabel = hit.sourceLabel)
    }

    fun parseEntriesFromDistrosJson(rawJson: String, sourceLabel: String = "Catalog"): List<CatalogHashEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val trimmed = rawJson.trim()
            val arr: JSONArray = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONObject(trimmed).optJSONArray("distros") ?: JSONArray()
            }
            val out = mutableListOf<CatalogHashEntry>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val vers = item.optJSONArray("versions") ?: continue
                for (j in 0 until vers.length()) {
                    val v = vers.optJSONObject(j) ?: continue
                    val sha = v.optString("sha256", "").trim().lowercase(Locale.ROOT)
                    val label = v.optString("label", "").trim()
                    if (sha.length == 64) {
                        val fullTitle = if (label.isNotBlank()) "$title — $label" else title
                        out.add(CatalogHashEntry(title = fullTitle, sha256 = sha, sourceLabel = sourceLabel))
                    }
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun findOfficialMatch(context: Context, sha256Hex: String): CatalogShaMatch? {
        val needle = sha256Hex.trim().lowercase(Locale.ROOT)
        if (needle.length != 64) return null
        val prefs = AppPrefs(context).load()
        val entries = mutableListOf<CatalogHashEntry>()
        entries.addAll(parseEntriesFromDistrosJson(prefs.cachedDistrosJson, "Official Catalog"))
        entries.addAll(builtinCatalogHashes())
        DownloadHistoryStore.load(context).forEach { h ->
            if (h.expectedSha256.length == 64) {
                entries.add(CatalogHashEntry(h.title.ifBlank { h.fileName }, h.expectedSha256, "Verified History"))
            }
        }
        return matchHash(needle, entries)
    }
}
