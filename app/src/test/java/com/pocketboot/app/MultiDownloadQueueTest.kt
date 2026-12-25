package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiDownloadQueueTest {

    @Test
    fun isSameDownloadIdentity_matchesFilenameUrlAndRefreshKey() {
        assertTrue(
            FastIsoDownloader.isSameDownloadIdentity(
                "Win11_25H2.iso", "https://cdn-a.example/file?sig=1", "nt_win11_25h2",
                "win11_25h2.iso", "https://cdn-b.example/file?sig=2", ""
            )
        )
        assertTrue(
            FastIsoDownloader.isSameDownloadIdentity(
                "pop-os_latest.iso", "https://api.pop-os.org/builds/24.04", "",
                "pop-os_24.04_amd64.iso", "https://api.pop-os.org/builds/24.04", ""
            )
        )
        assertTrue(
            FastIsoDownloader.isSameDownloadIdentity(
                "fileA.iso", "https://cdn-a.example/x?t=1", "nt_win11_en_x64",
                "fileB.iso", "https://cdn-b.example/y?t=2", "nt_win11_en_x64"
            )
        )
        assertFalse(
            FastIsoDownloader.isSameDownloadIdentity(
                "ubuntu-24.04.iso", "https://releases.ubuntu.com/24.04.iso", "",
                "fedora-42.iso", "https://download.fedoraproject.org/42.iso", ""
            )
        )
    }

    @Test
    fun deduplicateQueue_andParseQueueJson_removeDuplicateRefreshKeyEntries() {
        val r1 = QueuedDownloadRequest(
            id = "1",
            title = "Windows 11",
            url = "https://cdn1.example/win11.iso?tok=aaa",
            fileName = "win11_first.iso",
            targetDir = "/data/media/0/Download",
            refreshSourceKey = "nt_w11_en"
        )
        val r2DupKey = r1.copy(
            id = "2",
            url = "https://cdn2.example/win11.iso?tok=bbb",
            fileName = "win11_second.iso"
        )
        val r3DupName = QueuedDownloadRequest(
            id = "3",
            title = "Ubuntu",
            url = "https://a.example/ubuntu.iso",
            fileName = "Ubuntu-24.04.iso",
            targetDir = "/data/media/0/Download"
        )
        val r4DupNameCase = r3DupName.copy(
            id = "4",
            url = "https://b.example/ubuntu.iso",
            fileName = "ubuntu-24.04.iso"
        )
        val deduped = FastIsoDownloader.deduplicateQueue(listOf(r1, r2DupKey, r3DupName, r4DupNameCase))
        assertEquals(listOf("1", "3"), deduped.map { it.id })

        val encoded = FastIsoDownloader.encodeQueueJson(listOf(r1, r2DupKey, r3DupName, r4DupNameCase))
        val parsed = FastIsoDownloader.parseQueueJson(encoded)
        assertEquals(listOf("1", "3"), parsed.map { it.id })
    }

    @Test
    fun enqueue_rejectsDuplicateRefreshKey_andRespectsSlotsHelper() {
        FastIsoDownloader.clearQueue()
        val a = QueuedDownloadRequest(
            id = "qa",
            title = "Win 11",
            url = "https://cdn1.example/win11.iso?t=1",
            fileName = "win11_a.iso",
            targetDir = "/data/media/0/Download",
            refreshSourceKey = "nt_key_1"
        )
        val aDupKey = a.copy(
            id = "qa2",
            url = "https://cdn2.example/win11.iso?t=2",
            fileName = "win11_b.iso"
        )
        assertTrue(FastIsoDownloader.enqueue(a))
        assertFalse(FastIsoDownloader.enqueue(aDupKey))
        assertEquals(1, FastIsoDownloader.queue.value.size)
        assertTrue(FastIsoDownloader.hasOpenDownloadSlot(maxConcurrent = 1))
        assertTrue(FastIsoDownloader.hasOpenDownloadSlot(maxConcurrent = 4))
        FastIsoDownloader.clearQueue()
    }

    @Test
    fun backupImport_clampsMaxConcurrentDownloadsToOneThroughFour() {
        val base = AppSettings()
        val lowJson = AppPrefs.exportBackupJson(base.copy(maxConcurrentDownloads = 0))
        val highJson = AppPrefs.exportBackupJson(base.copy(maxConcurrentDownloads = 9))
        assertEquals(1, AppPrefs.importBackupJson(lowJson, base)!!.maxConcurrentDownloads)
        assertEquals(4, AppPrefs.importBackupJson(highJson, base)!!.maxConcurrentDownloads)
    }
}
