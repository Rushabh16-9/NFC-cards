package com.tapforge.app

import com.nfcraft.core.model.TaskRecord
import com.nfcraft.feature.tasks.TaskCatalog
import com.nfcraft.feature.tasks.WorkflowUriCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkflowUriCodecTest {
    @Test
    fun roundTripMultiStepWorkflowWithSpecialChars() {
        val byMime = TaskCatalog.descriptors.associateBy { it.mimeType }
        val records = listOf(
            TaskRecord(byMime.getValue("w5/1"), listOf("vibrate")),
            TaskRecord(byMime.getValue("w10/1"), listOf("https://example.com/hook", "{\"a\":\"b|c\"}", "tok_123")),
            TaskRecord(byMime.getValue("w10/21"), listOf("3")),
            TaskRecord(byMime.getValue("w5/8"), listOf("80")),
            TaskRecord(byMime.getValue("w10/22"), emptyList()),
        )

        val uri = WorkflowUriCodec.encode(records, "Desk Mode | Pro")
        assertTrue(WorkflowUriCodec.isWorkflowUri(uri))

        val decoded = WorkflowUriCodec.decode(uri)
        assertNotNull(decoded)
        assertEquals("Desk Mode | Pro", decoded!!.name)
        assertEquals(5, decoded.records.size)
        assertEquals("{\"a\":\"b|c\"}", decoded.records[1].args[1])
        assertEquals("w10/22", decoded.records[4].descriptor.mimeType)
    }

    @Test
    fun rejectsMalformedOrNonWorkflowUris() {
        assertFalse(WorkflowUriCodec.isWorkflowUri("https://example.com"))
        assertNull(WorkflowUriCodec.decode("https://example.com"))
        assertNull(WorkflowUriCodec.decode("tapforge://run?v=1&d=not_base64!!!"))
    }
}
