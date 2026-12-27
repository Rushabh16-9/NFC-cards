package com.tapforge.app.nfc

import android.nfc.NdefMessage
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import com.nfcraft.core.model.ChipIdentifier
import com.nfcraft.core.model.NdefCodec
import com.nfcraft.core.model.NdefRecordModel
import com.nfcraft.core.model.NfcException
import com.nfcraft.core.model.NfcResult
import com.nfcraft.core.model.TagDump
import com.nfcraft.core.model.TagInfo
import com.nfcraft.core.model.TagWriter
import com.nfcraft.core.model.TaskCodec
import com.nfcraft.core.model.TaskRecord
import com.nfcraft.core.nfc.NfcIoHelper
import com.tapforge.app.engine.TagEngine

class TagOperations(
    private val tagEngine: TagEngine,
    private val ndefCodec: NdefCodec,
    private val taskCodec: TaskCodec,
    private val chipIdentifier: ChipIdentifier,
    private val tagWriter: TagWriter,
) {
    fun read(tag: Tag): NfcResult<TagInfo> = tagEngine.read(tag)

    fun writeRawMessage(tag: Tag, message: NdefMessage, lock: Boolean = false): NfcResult<Unit> =
        NfcResult.of {
            val size = message.toByteArray().size
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.connect()
                try {
                    if (!ndef.isWritable) throw NfcException(NfcException.NOT_WRITABLE, "Tag is read-only")
                    if (size > ndef.maxSize) throw NfcException(NfcException.MESSAGE_TOO_LARGE, "Message too large ($size/${ndef.maxSize} B)")
                    ndef.writeNdefMessage(message)
                    if (lock && ndef.canMakeReadOnly()) ndef.makeReadOnly()
                } finally {
                    runCatching { ndef.close() }
                }
                return@of
            }

            val formatable = NdefFormatable.get(tag)
            if (formatable != null) {
                formatable.connect()
                try {
                    if (lock) formatable.formatReadOnly(message) else formatable.format(message)
                } finally {
                    runCatching { formatable.close() }
                }
                return@of
            }

            val io = NfcIoHelper(tag)
            try {
                io.connect()
                val chip = chipIdentifier.identify(io).type
                tagWriter.format(io, chip)
                when (val result = tagWriter.write(io, chip, message)) {
                    is NfcResult.Failure -> throw NfcException(result.code, result.message)
                    is NfcResult.Success -> Unit
                }
                if (lock) tagWriter.makeReadOnly(io, chip)
            } finally {
                io.close()
            }
        }

    fun writeNdef(tag: Tag, records: List<NdefRecordModel>, lock: Boolean): NfcResult<Unit> =
        NfcResult.of {
            if (records.isEmpty()) throw NfcException(NfcException.WRITE_FAILED, "Nothing to write")
            val message = ndefCodec.encode(records)
            when (val r = writeRawMessage(tag, message, lock)) {
                is NfcResult.Failure -> throw NfcException(r.code, r.message)
                is NfcResult.Success -> Unit
            }
        }

    fun writeTask(tag: Tag, record: TaskRecord, lock: Boolean): NfcResult<Unit> {
        val (mime, payload) = taskCodec.serialize(record)
        val rec = NdefRecordModel.MimeData(mime, payload.toByteArray(Charsets.UTF_8))
        return writeNdef(tag, listOf(rec), lock)
    }

    fun erase(tag: Tag): NfcResult<Unit> =
        writeRawMessage(tag, NdefMessage(android.nfc.NdefRecord(android.nfc.NdefRecord.TNF_EMPTY, null, null, null)), false)

    fun setPassword(tag: Tag, password: String): NfcResult<Unit> =
        withIo(tag) { io, chip -> tagWriter.setPassword(io, chip, password) }

    fun removePassword(tag: Tag, password: String): NfcResult<Unit> =
        withIo(tag) { io, chip -> tagWriter.removePassword(io, chip, password) }

    fun makeReadOnly(tag: Tag): NfcResult<Unit> =
        withIo(tag) { io, chip -> tagWriter.makeReadOnly(io, chip) }

    fun rawApdu(tag: Tag, command: ByteArray): NfcResult<ByteArray> {
        val io = NfcIoHelper(tag)
        return try {
            io.connect()
            NfcResult.Success(io.transceive(command))
        } catch (e: NfcException) {
            NfcResult.Failure(e.code, e.message ?: "IO error")
        } finally {
            io.close()
        }
    }

    fun dump(tag: Tag): NfcResult<TagDump> {
        val io = NfcIoHelper(tag)
        return try {
            io.connect()
            val chip = chipIdentifier.identify(io).type
            tagWriter.dump(io, chip)
        } catch (e: NfcException) {
            NfcResult.Failure(e.code, e.message ?: "IO error")
        } catch (e: Exception) {
            NfcResult.Failure(NfcException.IO_ERROR, e.message ?: "Read error")
        } finally {
            io.close()
        }
    }

    private inline fun withIo(
        tag: Tag,
        block: (io: NfcIoHelper, chip: com.nfcraft.core.model.ChipType) -> NfcResult<Unit>,
    ): NfcResult<Unit> {
        val io = NfcIoHelper(tag)
        return try {
            io.connect()
            val chip = chipIdentifier.identify(io).type
            block(io, chip)
        } catch (e: NfcException) {
            NfcResult.Failure(e.code, e.message ?: "IO error")
        } catch (e: Exception) {
            NfcResult.Failure(NfcException.IO_ERROR, e.message ?: "IO error")
        } finally {
            io.close()
        }
    }
}
