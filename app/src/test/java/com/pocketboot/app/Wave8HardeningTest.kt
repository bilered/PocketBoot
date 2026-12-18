package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave8HardeningTest {

    @Test
    fun buildThermalHelper_computesDeterministicCpuAffinityMasksAndThreadArgs() {
        val snapdragon8 = listOf(
            0 to 1_800_000L, 1 to 1_800_000L, 2 to 1_800_000L, 3 to 1_800_000L,
            4 to 2_800_000L, 5 to 2_800_000L, 6 to 2_800_000L,
            7 to 3_360_000L
        )
        val (cool, balanced, all) = BuildThermalHelper.computeCpuMasksFromFreqPairs(snapdragon8)
        assertEquals("0x3f", cool)
        assertEquals("0x7f", balanced)
        assertEquals("0xff", all)

        assertEquals(Triple("", "", ""), BuildThermalHelper.computeCpuMasksFromFreqPairs(listOf(0 to 2_000_000L)))

        assertEquals("-mmt=2", BuildThermalHelper.sevenZipThreadArgFor(BuildThermalProfile.COOL))
        assertEquals("-mmt=4", BuildThermalHelper.sevenZipThreadArgFor(BuildThermalProfile.BALANCED))
        assertEquals("", BuildThermalHelper.sevenZipThreadArgFor(BuildThermalProfile.MAX))

        BuildThermalHelper.configureThermal(BuildThermalProfile.COOL, false)
        assertEquals(BuildThermalProfile.COOL, BuildThermalHelper.currentDefaultThermalProfile())
        assertFalse(BuildThermalHelper.isAutoCooldownEnabled())
        BuildThermalHelper.configureThermal(BuildThermalProfile.BALANCED, true)
    }

    @Test
    fun windowsDirectCatalog_parsesReleaseTableAndGroupsPairsWithoutLeakingWin10Ids() {
        val sampleScript = """
            ${'$'}WindowsVersions = @(
                @("Windows 11", @(
                    @("25H2 (Build 26200.6584)", @(
                        @("Windows 11 Home/Pro/Edu", @(3813, 3816)),
                        @("Windows 11 Home China", @(3814, 3817)),
                        @("Accidental Legacy Entry", 2618)
                    ))
                )),
                @("Windows 10", @(
                    @("22H2 (Build 19045.3803)", @(
                        @("Windows 10 Home/Pro/Edu", 2618)
                    ))
                ))
            )
            function Main {}
        """.trimIndent()

        val parsed = WindowsDirectCatalog.parseReleaseTable(sampleScript)
        val win11 = parsed.filter { it.osFamily == "win11" }
        val win10 = parsed.filter { it.osFamily == "win10" }

        assertEquals(2, win11.size)
        assertTrue(win11.any { it.editionId == 3813 && !it.isArm64Only })
        assertTrue(win11.any { it.editionId == 3816 && it.isArm64Only })
        assertEquals(1, win10.size)
        assertEquals(2618, win10.first().editionId)

        val groups = WindowsDirectCatalog.groupReleases(win11)
        assertEquals(1, groups.size)
        assertEquals("25H2", groups.first().shortChipLabel)
        assertEquals(3813, groups.first().x64Release?.editionId)
        assertEquals(3816, groups.first().arm64Release?.editionId)
        assertEquals("24H2 V1", WindowsDirectCatalog.extractShortReleaseKey("24H2 v1 (Build 26100)"))
    }

    @Test
    fun linkWatchdogTrackerAndUsbBuildManager_trackLifecycleTransitionsCleanly() {
        LinkWatchdogTracker.setActive(false)
        assertFalse(LinkWatchdogTracker.state.value.serviceActive)

        LinkWatchdogTracker.setActive(true)
        assertTrue(LinkWatchdogTracker.state.value.serviceActive)

        LinkWatchdogTracker.recordRecovery("Rebound UDC cleanly", countAsRecovery = true)
        assertEquals(1, LinkWatchdogTracker.state.value.recoveryCount)
        assertEquals("Rebound UDC cleanly", LinkWatchdogTracker.state.value.lastEventMessage)
        assertEquals(1, LinkWatchdogTracker.state.value.recentLogs.size)

        LinkWatchdogTracker.updateCableState(disconnected = true)
        assertTrue(LinkWatchdogTracker.state.value.cableDisconnected)
        LinkWatchdogTracker.dismissBanner()
        assertNull(LinkWatchdogTracker.state.value.lastEventMessage)
        LinkWatchdogTracker.setActive(false)

        assertFalse(UsbBuildManager.isBusy())
        UsbBuildManager.consumeCompletion(-1L)
        assertNull(UsbBuildManager.completion.value)
    }

    @Test
    fun fastIsoDownloader_persistentQueueJsonRoundTripsFiltersBadUrlsAndDeduplicates() {
        FastIsoDownloader.clearQueue()
        val req1 = QueuedDownloadRequest(
            id = "q1",
            title = "Ubuntu 26.04 LTS",
            url = "https://releases.ubuntu.com/resolute/ubuntu-26.04.1-desktop-amd64.iso",
            fileName = "ubuntu-26.04.1-desktop-amd64.iso",
            targetDir = "/data/media/0/ISOs",
            approxBytes = 6_335_076_761L,
            expectedSha256 = "a".repeat(64),
            connections = 8,
            autoMount = false,
            autoVerifySha256 = true
        )
        val req2 = QueuedDownloadRequest(
            id = "q2",
            title = "GParted Live",
            url = "https://downloads.sourceforge.net/gparted/gparted-live-1.8.1-6-amd64.iso",
            fileName = "gparted-live-1.8.1-6-amd64.iso",
            targetDir = "/data/media/0/ISOs",
            connections = 12,
            autoMount = false
        )

        val json = FastIsoDownloader.encodeQueueJson(listOf(req1, req2))
        val parsed = FastIsoDownloader.parseQueueJson(json)
        assertEquals(2, parsed.size)
        assertEquals(req1.fileName, parsed[0].fileName)
        assertEquals(req1.expectedSha256, parsed[0].expectedSha256)
        assertFalse(parsed[0].autoMount)
        assertEquals(12, parsed[1].connections)

        val badJson = """{"version":1,"items":[{"id":"x","title":"Bad","url":"file:///etc/passwd","fileName":"bad.iso"}]}"""
        assertTrue(FastIsoDownloader.parseQueueJson(badJson).isEmpty())
        assertTrue(FastIsoDownloader.parseQueueJson("not-json").isEmpty())

        assertTrue(FastIsoDownloader.enqueue(req1))
        assertFalse(FastIsoDownloader.enqueue(req1.copy(id = "q1_dup")))
        assertTrue(FastIsoDownloader.enqueue(req2))
        assertEquals(2, FastIsoDownloader.queue.value.size)
        FastIsoDownloader.removeFromQueue("q1")
        assertEquals(listOf("q2"), FastIsoDownloader.queue.value.map { it.id })
        FastIsoDownloader.clearQueue()
        assertTrue(FastIsoDownloader.queue.value.isEmpty())
    }

    @Test
    fun wave2_storageHygieneSummaryAndCompressNaming_areAccurate() {
        val imgs = listOf(
            ImageFile("/a/win11.iso", "win11.iso", 6_000_000_000L, "ISOs", actualDiskBytes = 6_000_000_000L),
            ImageFile("/a/mb.img", "mb.img", 16_000_000_000L, "ISOs", actualDiskBytes = 4_000_000_000L),
            ImageFile("/a/backup.img.zst", "backup.img.zst", 1_500_000_000L, "ISOs", actualDiskBytes = 1_500_000_000L)
        )
        val packs = listOf(
            DriverPackItem("p1", "Intel VMD", "/a/PocketBoot_Drivers/p1", 4, 12, 50_000_000L, DriverPackCategory.INTEL_STORAGE)
        )
        val temp = TempStorageStats(workTempBytes = 10_000_000L, resumableBytes = 20_000_000L, rootTmpBytes = 5_000_000L)
        val summary = StorageHygieneCalculator.summarize(imgs, packs, temp, phoneFreeBytes = 30_000_000_000L)
        assertEquals(1, summary.isoCount)
        assertEquals(6_000_000_000L, summary.isoBytes)
        assertEquals(1, summary.imgCount)
        assertEquals(4_000_000_000L, summary.imgActualBytes)
        assertEquals(16_000_000_000L, summary.imgVirtualBytes)
        assertEquals(12_000_000_000L, summary.sparseSavedBytes)
        assertEquals(1, summary.compressedCount)
        assertEquals(35_000_000L, summary.tempBytes)
        assertEquals(11_585_000_000L, summary.totalOnDiskBytes)

        assertEquals("win11.img.zst", CompressedImageEngine.deriveCompressedFileName("win11.img"))
        assertEquals("backup.img.zst", CompressedImageEngine.deriveCompressedFileName("backup.img.zst"))
        assertFalse(AppSettings().usbBiosCompatProfile)
    }

    @Test
    fun wave3_downloadHistorySidecarThrottleQueuePriorityAndShareParser_workCleanly() {
        val many = (1..105).map { i ->
            DownloadHistoryEntry(
                id = "h$i",
                timestampMs = 1_700_000_000_000L + i,
                title = "ISO $i",
                fileName = "iso_$i.iso",
                savedPath = "/data/media/0/ISOs/iso_$i.iso",
                url = "https://example.com/iso_$i.iso",
                host = "example.com",
                sizeBytes = 1024L * i,
                computedSha256 = "b".repeat(64),
                expectedSha256 = "b".repeat(64),
                checksumStatusName = ChecksumVerifyStatus.VERIFIED_MATCH.name
            )
        }
        val encodedHist = DownloadHistoryStore.encodeHistoryJson(many)
        val parsedHist = DownloadHistoryStore.parseHistoryJson(encodedHist)
        assertEquals(DownloadHistoryStore.MAX_HISTORY_ENTRIES, parsedHist.size)
        assertEquals(ChecksumVerifyStatus.VERIFIED_MATCH, parsedHist.first().checksumStatus)
        val badHist = """{"version":1,"entries":[{"id":"bad","fileName":"x.iso","savedPath":"/a/x.iso","url":"file:///etc/passwd"}]}"""
        assertTrue(DownloadHistoryStore.parseHistoryJson(badHist).isEmpty())

        val h1 = "1".repeat(64)
        val h2 = "2".repeat(64)
        val gnuSums = """
            # SHA256SUMS
            $h1  ubuntu-26.04.1-desktop-amd64.iso
            $h2  ubuntu-26.04.1-live-server-amd64.iso
        """.trimIndent()
        assertEquals(h2, FastIsoDownloader.parseSha256SidecarText(gnuSums, "ubuntu-26.04.1-live-server-amd64.iso"))
        assertEquals(h1, FastIsoDownloader.parseSha256SidecarText("$h1\n", "any.iso"))
        assertNull(FastIsoDownloader.parseSha256SidecarText("<html>404</html>", "any.iso"))

        assertEquals(0L, FastIsoDownloader.computeThrottleDelayMs(262_144L, 0L, 0L, 0L))
        assertEquals(500L, FastIsoDownloader.computeThrottleDelayMs(5 * 1024 * 1024L, 10 * 1024 * 1024L, 0L, 0L))
        assertEquals(0L, FastIsoDownloader.computeThrottleDelayMs(1024L, 10 * 1024 * 1024L, 0L, 200L))

        FastIsoDownloader.clearQueue()
        val qa = QueuedDownloadRequest("qa", "A", "https://example.com/a.iso", "a.iso", "/d")
        val qb = QueuedDownloadRequest("qb", "B", "https://example.com/b.iso", "b.iso", "/d")
        val qc = QueuedDownloadRequest("qc", "C", "https://example.com/c.iso", "c.iso", "/d")
        FastIsoDownloader.enqueue(qa)
        FastIsoDownloader.enqueue(qb)
        FastIsoDownloader.enqueue(qc)
        assertTrue(FastIsoDownloader.moveQueueItemUp("qc"))
        assertEquals(listOf("qa", "qc", "qb"), FastIsoDownloader.queue.value.map { it.id })
        assertTrue(FastIsoDownloader.moveQueueItemToTop("qb"))
        assertEquals(listOf("qb", "qa", "qc"), FastIsoDownloader.queue.value.map { it.id })
        FastIsoDownloader.clearQueue()

        assertEquals(
            "https://releases.ubuntu.com/26.04/ubuntu-26.04.1-desktop-amd64.iso",
            ShareIntentParser.extractSharedHttpUrl("Check this ISO: https://releases.ubuntu.com/26.04/ubuntu-26.04.1-desktop-amd64.iso.")
        )
        assertNull(ShareIntentParser.extractSharedHttpUrl("file:///sdcard/evil.iso"))
        assertEquals(
            "ubuntu-26.04.1-desktop-amd64.iso",
            ShareIntentParser.deriveFileNameFromUrl("https://releases.ubuntu.com/26.04/ubuntu-26.04.1-desktop-amd64.iso?token=123")
        )
    }

    @Test
    fun wave4_explorerSanitizerDriverArchValidatorAndWidgetState_workCleanly() {
        assertEquals("unattend.xml", ImageLoopExplorer.sanitizeEntryName("unattend.xml"))
        assertEquals("", ImageLoopExplorer.sanitizeEntryName("../evil.xml"))
        assertEquals("", ImageLoopExplorer.sanitizeEntryName("dir/sub"))
        assertEquals("", ImageLoopExplorer.sanitizeEntryName(".."))
        assertTrue(ImageLoopExplorer.isPreviewableTextFile("autounattend.xml"))
        assertTrue(ImageLoopExplorer.isPreviewableTextFile("ventoy.json"))
        assertTrue(ImageLoopExplorer.isPreviewableTextFile("grub.cfg"))
        assertTrue(ImageLoopExplorer.isPreviewableTextFile("PocketBoot_Setup.log"))
        assertFalse(ImageLoopExplorer.isPreviewableTextFile("install.wim"))
        assertFalse(ImageLoopExplorer.isPreviewableTextFile("bootx64.efi"))

        val vmdInf = "[Manufacturer]\n%Intel% = Intel, NTamd64.10.0\n[Intel.NTamd64.10.0]"
        assertEquals("x64", DriverPackManager.detectArchitectureFromInfContent(vmdInf))
        assertFalse(DriverPackManager.isArchMismatch("x64", "amd64"))
        assertTrue(DriverPackManager.isArchMismatch("x64", "arm64"))

        val armInf = "[Manufacturer]\n%Qualcomm% = QCOM, NTARM64\n"
        assertEquals("ARM64", DriverPackManager.detectArchitectureFromInfContent(armInf))
        assertFalse(DriverPackManager.isArchMismatch("ARM64", "arm64"))
        assertTrue(DriverPackManager.isArchMismatch("ARM64", "x64"))

        assertEquals("Universal", DriverPackManager.detectArchitectureFromInfContent("[Version]\nSignature=\"\$Windows NT\$\""))
        assertFalse(DriverPackManager.isArchMismatch("Universal", "arm64"))
        assertEquals("x64 + ARM64", DriverPackManager.detectArchitectureFromInfContent("NTamd64\nNTARM64"))
        assertFalse(DriverPackManager.isArchMismatch("x64 + ARM64", "arm64"))

        val idle = PocketBootWidgetProvider.buildDisplayState(GadgetStatus(), "")
        assertEquals("Open", idle.actionLabel)
        assertFalse(idle.isMounted)

        val idleFav = PocketBootWidgetProvider.buildDisplayState(GadgetStatus(), "/data/media/0/ISOs/MultiBoot.img")
        assertEquals("Mount", idleFav.actionLabel)
        assertEquals("MultiBoot.img", idleFav.subtitle)

        val mounted = PocketBootWidgetProvider.buildDisplayState(
            GadgetStatus(mountedFile = "/data/media/0/ISOs/Win11.img"),
            ""
        )
        assertEquals("Eject", mounted.actionLabel)
        assertEquals("Mounted · LUN 0", mounted.title)
        assertTrue(mounted.isMounted)

        val dual = PocketBootWidgetProvider.buildDisplayState(
            GadgetStatus(mountedFile = "/a/Win11.img", secondaryMountedFile = "/a/Drivers.img"),
            ""
        )
        assertEquals("Dual LUN Mounted", dual.title)
        assertEquals("Eject", dual.actionLabel)
    }

    @Test
    fun wave5_externalXmlProductKeyVentoyStudioAndOtgBackup_workCleanly() {
        assertEquals("VK7JG-NPHTM-C97JM-9MPGT-3V66T", WindowsCustomizationEngine.validateProductKey("vk7jg-nphtm-c97jm-9mpgt-3v66t"))
        assertNull(WindowsCustomizationEngine.validateProductKey("INVALID-KEY"))
        val xmlWithKey = WindowsCustomizationEngine.generateAutounattendXml(
            experience = WindowsExperienceConfig(productKey = "VK7JG-NPHTM-C97JM-9MPGT-3V66T"),
            winUtil = WinUtilTweaksConfig(),
            arch = "amd64",
            selectedEditionIndex = null,
            includeWindowsPePass = true
        )
        assertTrue(xmlWithKey.contains("<Key>VK7JG-NPHTM-C97JM-9MPGT-3V66T</Key>"))

        val validXml = """<?xml version="1.0" encoding="utf-8"?><unattend xmlns="urn:schemas-microsoft-com:unattend"></unattend>"""
        assertTrue(WindowsCustomizationEngine.validateExternalUnattendXml(validXml).first)
        assertFalse(WindowsCustomizationEngine.validateExternalUnattendXml("<notUnattend/>").first)
        val xxeXml = """<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><unattend>&xxe;</unattend>"""
        assertFalse(WindowsCustomizationEngine.validateExternalUnattendXml(xxeXml).first)
        val oversized = "<unattend>" + "a".repeat(WindowsCustomizationEngine.MAX_EXTERNAL_XML_BYTES + 10) + "</unattend>"
        assertFalse(WindowsCustomizationEngine.validateExternalUnattendXml(oversized).first)

        val rootObj = org.json.JSONObject()
        VentoyThemeCatalog.mergeBypassControlPreservingTimeout(rootObj, bypassCheck = true, bypassNro = true)
        val cfg = MultiBootMenuConfig(
            themeId = MultiBootThemePreset.MINIMAL_BLUE.id,
            menuTimeoutSec = 15,
            displayMode = "GUI",
            gfxMode = "1920x1080",
            defaultImagePath = "/Windows11.iso"
        )
        VentoyThemeCatalog.applyMenuConfigPreservingAll(rootObj, cfg, setOf("/Windows11.iso", "/Ubuntu.iso"))
        val parsedMenu = VentoyThemeCatalog.readMenuConfig(rootObj)
        assertEquals(MultiBootThemePreset.MINIMAL_BLUE.id, parsedMenu.themeId)
        assertEquals(15, parsedMenu.menuTimeoutSec)
        assertEquals("GUI", parsedMenu.displayMode)
        assertEquals("1920x1080", parsedMenu.gfxMode)
        assertEquals("/Windows11.iso", parsedMenu.defaultImagePath)
        assertTrue(rootObj.toString().contains("VTOY_WIN11_BYPASS_CHECK"))
        assertTrue(VentoyThemeCatalog.buildGrubThemeTxt(MultiBootThemePreset.MINIMAL_BLUE).contains("#0B132B"))

        val usb = OtgUsbDevice(
            devName = "sda", devPath = "/dev/block/sda", vendor = "SanDisk", model = "Ultra Fit",
            sizeBytes = 32_000_000_000L, sysfsRealPath = "/sys/devices/platform/usb1/sda", readOnly = false,
            devMajorMinor = "8:0"
        )
        assertEquals("SanDisk_Ultra_Fit_backup.img.zst", OtgUsbFlasher.deriveBackupFileName(usb, compressZst = true))
        assertEquals("SanDisk_Ultra_Fit_backup.img", OtgUsbFlasher.deriveBackupFileName(usb, compressZst = false))
        assertTrue(OtgUsbFlasher.matchesVerifiedOtgTarget(usb, usb.copy(readOnly = true), allowReadOnly = true))
        assertFalse(OtgUsbFlasher.matchesVerifiedOtgTarget(usb, usb.copy(readOnly = true), allowReadOnly = false))
    }
}
