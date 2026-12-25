package com.pocketboot.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MultiPartitionParseTest {

    @Test
    fun parsePartitions_gptWithDataAndEfiReturnsBoth() {
        val totalBytes = 64L * 1024L * 1024L // 64 MB
        val header = ByteArray(512 * 4)
        // GPT header signature at LBA 1 (offset 512)
        "EFI PART".toByteArray(Charsets.US_ASCII).copyInto(header, 512)

        // Entry 1 at offset 1024
        val e1 = 1024
        header[e1] = 0x11
        ByteBuffer.wrap(header, e1 + 32, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(2048L)
        ByteBuffer.wrap(header, e1 + 40, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(65535L)
        "Main".toByteArray(Charsets.UTF_16LE).copyInto(header, e1 + 56)

        // Entry 2 at offset 1024 + 128
        val e2 = 1024 + 128
        header[e2] = 0x22
        ByteBuffer.wrap(header, e2 + 32, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(65536L)
        ByteBuffer.wrap(header, e2 + 40, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(131071L)
        "EFI".toByteArray(Charsets.UTF_16LE).copyInto(header, e2 + 56)

        val parts = ImageLoopExplorer.parsePartitions(header, totalBytes)
        assertEquals(2, parts.size)
        assertEquals("Part 1 · Main", parts[0].schemeLabel)
        assertEquals(2048L * 512L, parts[0].offsetBytes)
        assertEquals("Part 2 · EFI", parts[1].schemeLabel)
        assertEquals(65536L * 512L, parts[1].offsetBytes)
    }

    @Test
    fun parsePartitions_mbrWithTwoSlotsReturnsBoth() {
        val totalBytes = 64L * 1024L * 1024L
        val mbr = ByteArray(512)
        mbr[510] = 0x55.toByte()
        mbr[511] = 0xAA.toByte()

        // Slot 0: Data (0x07)
        val s0 = 446
        mbr[s0 + 4] = 0x07
        ByteBuffer.wrap(mbr, s0 + 8, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(2048)
        ByteBuffer.wrap(mbr, s0 + 12, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(60000)

        // Slot 1: EFI (0xEF)
        val s1 = 446 + 16
        mbr[s1 + 4] = 0xEF.toByte()
        ByteBuffer.wrap(mbr, s1 + 8, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(62048)
        ByteBuffer.wrap(mbr, s1 + 12, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(4096)

        val parts = ImageLoopExplorer.parsePartitions(mbr, totalBytes)
        assertEquals(2, parts.size)
        assertEquals("MBR Part 1", parts[0].schemeLabel)
        assertEquals(2048L * 512L, parts[0].offsetBytes)
        assertTrue(parts[1].schemeLabel.contains("EFI"))
        assertEquals(62048L * 512L, parts[1].offsetBytes)
    }

    @Test
    fun parsePartitions_rawImageFallback() {
        val totalBytes = 16L * 1024L * 1024L
        val blank = ByteArray(512)
        val parts = ImageLoopExplorer.parsePartitions(blank, totalBytes)
        assertEquals(1, parts.size)
        assertEquals("Raw Image", parts[0].schemeLabel)
        assertEquals(0L, parts[0].offsetBytes)
        assertEquals(totalBytes, parts[0].sizeBytes)
    }
}
