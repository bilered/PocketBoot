package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AppPrefsBackupTest {

    @Test
    fun exportAndImportBackupJson_roundTripsAllPersistedFields() {
        val original = AppSettings(
            hasCompletedSetup = true,
            defaultDir = "/data/media/0/ISOs",
            downloadTargetMultiBootPath = "/data/media/0/ISOs/MultiBoot.img",
            favoriteQuickMountPath = "/data/media/0/ISOs/Win11.img",
            keepAdbActive = true,
            autoPatchSelinux = false,
            surfaceMode = SurfaceMode.LIGHT,
            useMonet = true,
            accentHex = 0xFF3B82F6L,
            scanDirs = listOf("/data/media/0/ISOs", "/data/media/0/Download"),
            fileModes = mapOf("/data/media/0/ISOs/Win11.img" to MountMode.USB_RW.name),
            useDefaultDistroRepo = false,
            customRepoUrls = listOf("https://example.com/distros.json"),
            autounattendPresets = listOf(AutounattendPreset(name = "Workstation", localUsername = "Shadab")),
            systemTweaksPresets = listOf(SystemTweaksPreset(name = "CleanGaming", tweaksJson = WinUtilTweaksConfig.desktopPreset().toJsonString())),
            systemTweaksSearchHistory = listOf("telemetry", "edge"),
            downloadConnections = 12,
            maxConcurrentDownloads = 3,
            autoVerifySha256 = false,
            buildThermalProfile = BuildThermalProfile.COOL,
            autoThermalCooldown = false,
            keepScreenAwakeDuringBuilds = true,
            preferredWindowsSource = "MICROSOFT_CDN",
            preferredWindowsArch = "ARM64",
            usbBiosCompatProfile = true,
            pauseDownloadOnCellular = true,
            autoWaitOnNetworkDrop = false,
            downloadSpeedLimitMbSec = 10,
            autoUpdateVentoyOnWifi = false,
            blankDriveTemplates = listOf(
                BlankDriveTemplate(id = "t1", label = "BIOS", defaultName = "bios-update", sizeMb = 256, filesystemName = BlankDriveFilesystem.FAT32.name)
            )
        )

        val json = AppPrefs.exportBackupJson(original)
        val restored = AppPrefs.importBackupJson(json, AppSettings())
        assertNotNull(restored)
        assertEquals(original.defaultDir, restored!!.defaultDir)
        assertEquals(original.downloadTargetMultiBootPath, restored.downloadTargetMultiBootPath)
        assertEquals(original.favoriteQuickMountPath, restored.favoriteQuickMountPath)
        assertEquals(original.keepAdbActive, restored.keepAdbActive)
        assertEquals(original.autoPatchSelinux, restored.autoPatchSelinux)
        assertEquals(original.surfaceMode, restored.surfaceMode)
        assertEquals(original.downloadConnections, restored.downloadConnections)
        assertEquals(original.maxConcurrentDownloads, restored.maxConcurrentDownloads)
        assertEquals(original.buildThermalProfile, restored.buildThermalProfile)
        assertEquals(original.keepScreenAwakeDuringBuilds, restored.keepScreenAwakeDuringBuilds)
        assertEquals(1, restored.autounattendPresets.size)
        assertEquals("Workstation", restored.autounattendPresets.first().name)
        assertEquals(1, restored.systemTweaksPresets.size)
        assertEquals(listOf("telemetry", "edge"), restored.systemTweaksSearchHistory)
        assertEquals("MICROSOFT_CDN", restored.preferredWindowsSource)
        assertEquals("ARM64", restored.preferredWindowsArch)
        assertEquals(original.usbBiosCompatProfile, restored.usbBiosCompatProfile)
        assertEquals(original.pauseDownloadOnCellular, restored.pauseDownloadOnCellular)
        assertEquals(original.autoWaitOnNetworkDrop, restored.autoWaitOnNetworkDrop)
        assertEquals(original.downloadSpeedLimitMbSec, restored.downloadSpeedLimitMbSec)
        assertEquals(original.autoUpdateVentoyOnWifi, restored.autoUpdateVentoyOnWifi)
        assertEquals(original.useMonet, restored.useMonet)
        assertEquals(original.accentHex, restored.accentHex)
        assertEquals(original.scanDirs, restored.scanDirs)
        assertEquals(original.fileModes, restored.fileModes)
        assertEquals(original.useDefaultDistroRepo, restored.useDefaultDistroRepo)
        assertEquals(original.customRepoUrls, restored.customRepoUrls)
        assertEquals(original.autoVerifySha256, restored.autoVerifySha256)
        assertEquals(original.autoThermalCooldown, restored.autoThermalCooldown)
        assertEquals("Shadab", restored.autounattendPresets.first().localUsername)
        assertEquals("CleanGaming", restored.systemTweaksPresets.first().name)
        assertEquals(1, restored.blankDriveTemplates.size)
        assertEquals("BIOS", restored.blankDriveTemplates.first().label)
        assertEquals(256, restored.blankDriveTemplates.first().sizeMb)
        assertEquals(BlankDriveFilesystem.FAT32, restored.blankDriveTemplates.first().filesystem)
    }

    @Test
    fun importBackupJson_rejectsInvalidOrUnversionedPayload() {
        assertNull(AppPrefs.importBackupJson("not json", AppSettings()))
        assertNull(AppPrefs.importBackupJson("""{"defaultDir": "/sdcard/ISOs"}""", AppSettings()))
    }
}
