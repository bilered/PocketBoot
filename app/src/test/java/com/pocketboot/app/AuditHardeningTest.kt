package com.pocketboot.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditHardeningTest {

    @Test
    fun sanitizers_blockShellMetacharactersInLabelsAndFilenames() {
        val label = IsoInspector.sanitizeFatLabel("\$(reboot)`id`", fallback = "SAFE")
        assertFalse(label.contains("$"))
        assertFalse(label.contains("("))
        assertFalse(label.contains(")"))
        assertFalse(label.contains("`"))
        assertEquals("REBOOTID", label)

        val fileName = UsbGadgetEngine.sanitizeOutputFileName("test\$(id)`whoami`;rm&.img", ".img")
        assertFalse(fileName.contains("$"))
        assertFalse(fileName.contains("`"))
        assertFalse(fileName.contains(";"))
        assertFalse(fileName.contains("&"))
        assertTrue(fileName.endsWith(".img"))
    }

    @Test
    fun ventoyThemeCatalog_rejectsTraversalAndPreservesCustomTheme() {
        assertEquals("", VentoyThemeCatalog.normalizeRelPath("/../../data/system"))
        assertEquals("", VentoyThemeCatalog.normalizeRelPath("\\..\\evil.dat"))
        assertEquals("/ventoy/persistence/ubuntu.dat", VentoyThemeCatalog.normalizeRelPath("ventoy/persistence/ubuntu.dat"))

        val root = JSONObject().put(
            "theme",
            JSONObject()
                .put("file", "/ventoy/theme/user_custom/theme.txt")
                .put("display_mode", "GUI")
        )
        VentoyThemeCatalog.applyMenuConfigPreservingAll(
            root,
            MultiBootMenuConfig(
                themeId = MultiBootThemePreset.STOCK.id,
                menuTimeoutSec = 10
            )
        )
        assertEquals(
            "/ventoy/theme/user_custom/theme.txt",
            root.optJSONObject("theme")?.optString("file")
        )
        assertEquals(10, VentoyThemeCatalog.readMenuConfig(root).menuTimeoutSec)
    }

    @Test
    fun pendingMeta_enforcesStagingContainmentAndCleanPaths() {
        val staging = "/storage/emulated/0/Android/data/com.pocketboot.app/files/turbo_dl"
        assertTrue(
            FastIsoDownloader.isValidPendingMeta(
                staging,
                "$staging/ubuntu.iso.part",
                "/data/media/0/Download",
                ""
            )
        )
        assertFalse(
            FastIsoDownloader.isValidPendingMeta(
                staging,
                "/data/media/0/Download/important.img",
                "/data/media/0/Download",
                ""
            )
        )
        assertFalse(
            FastIsoDownloader.isValidPendingMeta(
                staging,
                "$staging/../escape.part",
                "/data/media/0/Download",
                ""
            )
        )
        assertFalse(
            FastIsoDownloader.isValidPendingMeta(
                staging,
                "$staging/ubuntu.iso.part",
                "/data/media/0/../system",
                ""
            )
        )
    }

    @Test
    fun otgIdentityLock_failsClosedOnBlankMajorMinor() {
        val dev = OtgUsbDevice(
            devName = "sda",
            devPath = "/dev/block/sda",
            vendor = "SanDisk",
            model = "Ultra",
            sizeBytes = 32_000_000_000L,
            sysfsRealPath = "/sys/devices/platform/soc/a600000.ssusb/usb2/2-1/block/sda",
            readOnly = false,
            logicalBlockSize = 512,
            devMajorMinor = "8:0"
        )
        assertTrue(OtgUsbFlasher.matchesVerifiedOtgTarget(dev, dev.copy()))
        assertFalse(OtgUsbFlasher.matchesVerifiedOtgTarget(dev.copy(devMajorMinor = ""), dev.copy()))
        assertFalse(OtgUsbFlasher.matchesVerifiedOtgTarget(dev.copy(), dev.copy(devMajorMinor = "")))
    }

    @Test
    fun appPrefs_rejectsDelimiterInjectionAndInvalidBackupVersion() {
        val base = AppSettings()
        val badVer = JSONObject().put("pocketbootBackupVersion", 0).toString()
        assertNull(AppPrefs.importBackupJson(badVer, base))

        val injected = JSONObject()
            .put("pocketbootBackupVersion", 1)
            .put(
                "fileModes",
                JSONObject()
                    .put("/data/media/0/ok.iso", "CDROM")
                    .put("/data/media/0/bad.iso", "AUTO\n/data/media/0/evil.img|USB_RW")
            )
            .toString()
        val restored = AppPrefs.importBackupJson(injected, base)
        assertNotNull(restored)
        assertEquals("CDROM", restored!!.fileModes["/data/media/0/ok.iso"])
        assertNull(restored.fileModes["/data/media/0/bad.iso"])
    }

    @Test
    fun windowsAutounattend_omitsEmptyProductKeyWhenUnset() {
        val xml = WindowsCustomizationEngine.generateAutounattendXml(
            experience = WindowsExperienceConfig.stock(),
            winUtil = WinUtilTweaksConfig(),
            arch = "amd64",
            selectedEditionIndex = 2
        )
        assertFalse(xml.contains("<ProductKey><Key></Key><WillShowUI>Never</WillShowUI></ProductKey>"))
        assertTrue(xml.contains("<Value>2</Value>"))
    }
}
