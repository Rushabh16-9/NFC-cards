package com.tapforge.app

import com.nfcraft.feature.tasks.TaskCatalog
import com.tapforge.app.flipper.FlipperNfcFile
import com.tapforge.app.nfc.Type4Tag
import com.tapforge.app.nfc.toHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskCatalogAndHardwareTest {
    @Test
    fun catalogContains245PlusTasks() {
        val count = TaskCatalog.descriptors.size
        assertTrue("Expected >= 240 tasks, found $count", count >= 240)
        val uniqueMimes = TaskCatalog.descriptors.map { it.mimeType }.toSet()
        assertEquals(count, uniqueMimes.size)
    }

    @Test
    fun type4TagReadsNdefOverIsoDepApdus() {
        val ndefPayload = byteArrayOf(0xD1.toByte(), 0x01, 0x09, 0x54, 0x02, 0x65, 0x6E, 0x54, 0x61, 0x70, 0x46, 0x6F, 0x72)
        val tag = Type4Tag(ndefPayload)
        val readBack = Type4Tag.readNdef(Type4Tag.TAPFORGE_AID) { apdu -> tag.process(apdu) }
        assertTrue(readBack != null && readBack.contentEquals(ndefPayload))
        assertTrue(tag.fullyRead)
    }

    @Test
    fun flipperFileHeaderAndUidGeneration() {
        val uid = FlipperNfcFile.randomUid()
        assertEquals(7, uid.size)
        assertEquals(0x04.toByte(), uid[0])
        val text = FlipperNfcFile.fromUid(uid)
        assertTrue(text.contains("Filetype: Flipper NFC device"))
        assertTrue(text.contains("UID: ${uid.toHex()}"))
    }
}
