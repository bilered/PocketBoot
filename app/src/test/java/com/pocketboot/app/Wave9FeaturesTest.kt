package com.pocketboot.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave9FeaturesTest {

    @Test
    fun appSettingsBackup_roundTripsAllV413SettingsAndNeverLeaksProductKey() {
        val original = AppSettings(
            usbBiosCompatProfile = true,
            pauseDownloadOnCellular = true,
            autoWaitOnNetworkDrop = false,
            downloadSpeedLimitMbSec = 20,
            downloadConnections = 12,
            autoVerifySha256 = true,
            preferredWindowsSource = "NTRIVER_ARCHIVE",
            preferredWindowsArch = "ARM64"
        )
        val exported = AppPrefs.exportBackupJson(original)
        assertFalse(exported.contains("productKey"))
        val restored = AppPrefs.importBackupJson(exported, AppSettings())
        assertNotNull(restored)
        assertEquals(true, restored?.usbBiosCompatProfile)
        assertEquals(true, restored?.pauseDownloadOnCellular)
        assertEquals(false, restored?.autoWaitOnNetworkDrop)
        assertEquals(20, restored?.downloadSpeedLimitMbSec)
        assertEquals(12, restored?.downloadConnections)
        assertEquals("ARM64", restored?.preferredWindowsArch)
    }

    @Test
    fun genericSetupKeys_allMatchStrictProductKeyRegex() {
        assertTrue(WindowsCustomizationEngine.GENERIC_SETUP_KEYS.size >= 3)
        WindowsCustomizationEngine.GENERIC_SETUP_KEYS.forEach { (label, key) ->
            assertTrue("Expected valid 5x5 key for $label", WindowsCustomizationEngine.validateProductKey(key) == key)
        }
        assertNull(WindowsCustomizationEngine.validateProductKey(""))
        assertNull(WindowsCustomizationEngine.validateProductKey("12345-12345-12345-12345"))
    }

    @Test
    fun driverPackArchDetector_handlesPathFallbacksAndMultiArchPacks() {
        assertEquals("x64", DriverPackManager.detectArchitectureFromInfContent("", listOf("/drivers/intel_vmd_x64/iaStorVD.inf")))
        assertEquals("ARM64", DriverPackManager.detectArchitectureFromInfContent("", listOf("/drivers/qcom_arm64/qcn.inf")))
        assertEquals("x86", DriverPackManager.detectArchitectureFromInfContent("", listOf("/drivers/win32/net.inf")))
        assertEquals("Universal", DriverPackManager.detectArchitectureFromInfContent("", listOf("/drivers/generic/audio.inf")))
        assertFalse(DriverPackManager.isArchMismatch("x64", null))
        assertFalse(DriverPackManager.isArchMismatch("x64", ""))
    }

    @Test
    fun ventoyThemeCatalog_cliModeGfxModeAndPrunedDefaultImageWorkCleanly() {
        val obj = JSONObject()
        val cfg = MultiBootMenuConfig(
            themeId = MultiBootThemePreset.STOCK.id,
            menuTimeoutSec = 25,
            displayMode = "CLI",
            gfxMode = "1280x720",
            defaultImagePath = "/Deleted.iso"
        )
        // Deleted.iso is NOT in existingImageRelPaths -> pruned cleanly
        VentoyThemeCatalog.applyMenuConfigPreservingAll(obj, cfg, existingImageRelPaths = setOf("/Ubuntu.iso"))
        val readBack = VentoyThemeCatalog.readMenuConfig(obj)
        assertEquals("CLI", readBack.displayMode)
        assertEquals("1280x720", readBack.gfxMode)
        assertEquals(25, readBack.menuTimeoutSec)
        assertEquals("", readBack.defaultImagePath)
    }

    @Test
    fun imageLoopExplorer_and_storageHygieneEdgeCases_handleEmptyAndSpecialNames() {
        assertEquals("PocketBoot_Setup.log", ImageLoopExplorer.sanitizeEntryName("  PocketBoot_Setup.log. "))
        assertEquals("", ImageLoopExplorer.sanitizeEntryName("foo\\bar"))
        assertEquals("", ImageLoopExplorer.sanitizeEntryName("a..b"))
        assertTrue(ImageLoopExplorer.isPreviewableTextFile("persistence.conf"))
        assertFalse(ImageLoopExplorer.isPreviewableTextFile("README"))

        val emptySummary = StorageHygieneCalculator.summarize(
            images = emptyList(),
            driverPacks = emptyList(),
            tempStats = TempStorageStats(),
            phoneFreeBytes = 10_000_000_000L
        )
        assertEquals(0L, emptySummary.totalOnDiskBytes)
        assertEquals(0L, emptySummary.sparseSavedBytes)
        assertEquals(10_000_000_000L, emptySummary.phoneFreeBytes)
    }

    @Test
    fun widgetDisplayState_handlesLun1OnlyGracefully() {
        val lun1Only = PocketBootWidgetProvider.buildDisplayState(
            GadgetStatus(secondaryMountedFile = "/data/media/0/ISOs/Rescue.iso"),
            ""
        )
        assertEquals("Mounted · LUN 1", lun1Only.title)
        assertEquals("Rescue.iso", lun1Only.subtitle)
        assertEquals("Eject", lun1Only.actionLabel)
        assertTrue(lun1Only.isMounted)
    }
}
