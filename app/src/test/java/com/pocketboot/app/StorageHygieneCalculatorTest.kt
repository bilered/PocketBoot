package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Test

class StorageHygieneCalculatorTest {

    @Test
    fun summarize_splitsSafeTempVsResumableAndComputesSparseSavings() {
        val images = listOf(
            ImageFile(
                name = "win11.iso",
                path = "/data/media/0/PocketBoot/win11.iso",
                sizeBytes = 6_000_000_000L,
                actualDiskBytes = 6_000_000_000L,
                folderLabel = "PocketBoot"
            ),
            ImageFile(
                name = "multiboot.img",
                path = "/data/media/0/PocketBoot/multiboot.img",
                sizeBytes = 16_000_000_000L,
                actualDiskBytes = 2_500_000_000L,
                folderLabel = "PocketBoot"
            ),
            ImageFile(
                name = "backup.img.zst",
                path = "/data/media/0/PocketBoot/backup.img.zst",
                sizeBytes = 1_200_000_000L,
                actualDiskBytes = 0L, // fallback to sizeBytes
                folderLabel = "PocketBoot"
            )
        )
        val packs = listOf(
            DriverPackItem(
                id = "1",
                name = "Intel_VMD",
                dirPath = "/data/media/0/PocketBoot_Drivers/Intel_VMD",
                infCount = 2,
                fileCount = 5,
                sizeBytes = 50_000_000L,
                category = DriverPackCategory.INTEL_STORAGE
            )
        )
        val temp = TempStorageStats(
            workTempBytes = 100_000_000L,
            resumableBytes = 400_000_000L,
            rootTmpBytes = 25_000_000L
        )

        val summary = StorageHygieneCalculator.summarize(
            images = images,
            driverPacks = packs,
            tempStats = temp,
            phoneFreeBytes = 20_000_000_000L
        )

        assertEquals(1, summary.isoCount)
        assertEquals(6_000_000_000L, summary.isoBytes)
        assertEquals(1, summary.imgCount)
        assertEquals(2_500_000_000L, summary.imgActualBytes)
        assertEquals(16_000_000_000L, summary.imgVirtualBytes)
        assertEquals(13_500_000_000L, summary.sparseSavedBytes)
        assertEquals(1, summary.compressedCount)
        assertEquals(1_200_000_000L, summary.compressedBytes)
        assertEquals(1, summary.driverPacksCount)
        assertEquals(50_000_000L, summary.driverPacksBytes)
        assertEquals(125_000_000L, summary.safeTempBytes)
        assertEquals(400_000_000L, summary.resumableBytes)
        assertEquals(525_000_000L, summary.tempBytes)
        assertEquals(20_000_000_000L, summary.phoneFreeBytes)
    }
}
