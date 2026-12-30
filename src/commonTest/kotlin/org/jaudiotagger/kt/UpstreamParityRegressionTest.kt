package org.jaudiotagger.kt

import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import org.jaudiotagger.kt.audio.dff.DffFileReader
import org.jaudiotagger.kt.audio.dsf.DsfFile
import org.jaudiotagger.kt.audio.flac.FlacInfoReader
import org.jaudiotagger.kt.audio.flac.FlacTagWriter
import org.jaudiotagger.kt.audio.mp3.MpegFrameHeader
import org.jaudiotagger.kt.audio.mp3.XingFrame
import org.jaudiotagger.kt.audio.mp4.Mp4TagReader
import org.jaudiotagger.kt.io.FileIo
import org.jaudiotagger.kt.io.int32BE
import org.jaudiotagger.kt.tag.FieldKey
import org.jaudiotagger.kt.tag.ape.ApeTag
import org.jaudiotagger.kt.tag.asf.AsfTag
import org.jaudiotagger.kt.tag.id3.Id3v2Tag
import org.jaudiotagger.kt.tag.id3.Id3v2Version
import org.jaudiotagger.kt.tag.mp4.Mp4Tag
import org.jaudiotagger.kt.tag.vorbiscomment.VorbisCommentTag
import org.jaudiotagger.kt.tag.wav.WavTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpstreamParityRegressionTest {

    private class MemoryFileIo(initial: ByteArray) : FileIo {
        private var buf = initial
        override var position: Long = 0L
        override val size: Long get() = buf.size.toLong()

        override fun read(dest: ByteArray, offset: Int, length: Int): Int {
            val pos = position.toInt()
            if (pos >= buf.size) return -1
            val n = minOf(length, buf.size - pos)
            buf.copyInto(dest, offset, pos, pos + n)
            position += n
            return n
        }

        override fun write(src: ByteArray, offset: Int, length: Int) {
            val pos = position.toInt()
            if (pos + length > buf.size) {
                buf = buf.copyOf(pos + length)
            }
            src.copyInto(buf, pos, offset, offset + length)
            position += length
        }

        override fun truncate(newSize: Long) {
            buf = buf.copyOf(newSize.toInt())
            if (position > newSize) position = newSize
        }

        override fun flush() {}
        override fun close() {}
    }

    private fun int64BE(v: Long): ByteArray = ByteArray(8) { i -> (v ushr (56 - 8 * i)).toByte() }

    private fun int64LE(v: Long): ByteArray = ByteArray(8) { i -> (v ushr (8 * i)).toByte() }

    private fun chunkBE(id: String, payload: ByteArray): ByteArray {
        val out = Buffer()
        out.write(id.encodeToByteArray())
        out.write(int64BE(payload.size.toLong()))
        out.write(payload)
        return out.readByteArray()
    }

    private fun atom(id: String, payload: ByteArray): ByteArray {
        val out = Buffer()
        out.write(int32BE(8 + payload.size))
        out.write(ByteArray(id.length) { id[it].code.toByte() })
        out.write(payload)
        return out.readByteArray()
    }

    @Test
    fun newAndWiredFieldKeysRoundTripAcrossTags() {
        val newKeys = listOf(
            FieldKey.MUSICBRAINZ_COMPOSERID to "mb-comp-1",
            FieldKey.ENCODED_BY to "Engineer Person",
            FieldKey.ENCODER to "LAME 3.100",
            FieldKey.ARTIST_COMMENT to "artist note",
            FieldKey.ALBUM_ARTIST_COMMENT to "album artist note",
            FieldKey.ARTIST_TYPE to "Group",
            FieldKey.ALBUM_ARTIST_TYPE to "Person",
            FieldKey.ARTIST_COUNTRY to "JP",
            FieldKey.ALBUM_ARTIST_COUNTRY to "GB",
        )
        val withMatch = newKeys + (FieldKey.IS_COMPLETE_RELEASE_MATCH to "1")

        for (ver in listOf(Id3v2Version.V22, Id3v2Version.V23, Id3v2Version.V24)) {
            val tag = Id3v2Tag(ver)
            for ((k, v) in withMatch) tag.set(k, v)
            for ((k, v) in withMatch) assertEquals(v, tag.first(k), "ID3 $ver $k")
        }

        val mp4 = Mp4Tag()
        for ((k, v) in withMatch) mp4.set(k, v)
        for ((k, v) in withMatch) assertEquals(v, mp4.first(k), "MP4 $k")

        val asf = AsfTag()
        for ((k, v) in withMatch) asf.set(k, v)
        for ((k, v) in withMatch) assertEquals(v, asf.first(k), "ASF $k")

        val vorbis = VorbisCommentTag()
        for ((k, v) in withMatch) vorbis.set(k, v)
        for ((k, v) in withMatch) assertEquals(v, vorbis.first(k), "Vorbis $k")

        val ape = ApeTag()
        for ((k, v) in newKeys) ape.set(k, v)
        for ((k, v) in newKeys) assertEquals(v, ape.first(k), "APE $k")

        val wav = WavTag()
        wav.set(FieldKey.ENCODED_BY, "Person")
        wav.set(FieldKey.ENCODER, "Tool")
        assertEquals("Person", wav.infoFields["IENC"])
        assertEquals("Tool", wav.infoFields["ISFT"])
    }

    @Test
    fun dffSixChannelDurationUsesFloatingPointDivision() {
        val sampleRate = 2822400
        val channels = 6
        // 1.000 s of 6-ch 1-bit DSD = 2822400 * 6 / 8 = 2116800 bytes
        val dsdBytes = 2116800L
        val prop = Buffer().apply {
            write("SND ".encodeToByteArray())
            write(chunkBE("FS  ", int32BE(sampleRate)))
            write(chunkBE("CHNL", byteArrayOf(0, channels.toByte())))
        }.readByteArray()
        val body = Buffer().apply {
            write("DSD ".encodeToByteArray())
            write(chunkBE("PROP", prop))
            write("DSD ".encodeToByteArray())
            write(int64BE(dsdBytes))
        }.readByteArray()
        val form = Buffer().apply {
            write("FRM8".encodeToByteArray())
            write(int64BE(body.size.toLong()))
            write(body)
        }.readByteArray()

        val props = DffFileReader.readProperties(MemoryFileIo(form))
        assertEquals(1000L, props.duration.inWholeMilliseconds)
    }

    @Test
    fun dsfRejectsCorruptMetadataPointerInsideAudio() {
        val dsdHeader = Buffer().apply {
            write("DSD ".encodeToByteArray())
            write(int64LE(28))
            write(int64LE(28 + 52 + 64))
            write(int64LE(40)) // invalid: points inside fmt/data chunks
        }.readByteArray()
        val fmtChunk = Buffer().apply {
            write("fmt ".encodeToByteArray())
            write(int64LE(52))
            write(ByteArray(40))
        }.readByteArray()
        val dataChunk = Buffer().apply {
            write("data".encodeToByteArray())
            write(int64LE(64))
            write(ByteArray(52))
        }.readByteArray()
        val io = MemoryFileIo(dsdHeader + fmtChunk + dataChunk)
        assertFailsWith<CannotWriteException> {
            DsfFile.deleteTag(io)
        }
    }

    @Test
    fun flacDeleteOnMinimalUntaggedFileMarksStreamInfoAsLastBlock() {
        val streamInfoData = ByteArray(34).apply {
            this[10] = 0x0A; this[11] = 0xC4.toByte(); this[12] = 0x42; this[13] = 0xF0.toByte()
            this[17] = 1
        }
        val streamInfoHeader = byteArrayOf(0x80.toByte(), 0, 0, 34)
        val io = MemoryFileIo("fLaC".encodeToByteArray() + streamInfoHeader + streamInfoData)
        FlacTagWriter.delete(io)
        assertEquals(0x80, io.readByteAt(4))
        val props = FlacInfoReader.read(io)
        assertEquals(44100, props.sampleRate)
    }

    private fun FileIo.readByteAt(offset: Long): Int {
        position = offset
        val b = ByteArray(1)
        read(b, 0, 1)
        return b[0].toInt() and 0xFF
    }

    @Test
    fun mp4MalformedReverseDnsDoesNotThrow() {
        val malformedMean = atom("mean", byteArrayOf(0, 0)) // < 12 bytes total
        val badReverseDns = atom("----", malformedMean)
        val title = atom("©nam", atom("data", int32BE(1) + int32BE(0) + "Ok".encodeToByteArray()))
        val ilst = atom("ilst", badReverseDns + title)
        val meta = atom("meta", ByteArray(4) + ilst)
        val moov = atom("moov", atom("udta", meta))
        val tag = Mp4TagReader.read(MemoryFileIo(moov))
        assertEquals("Ok", tag.first(FieldKey.TITLE))
    }

    @Test
    fun mp3TruncatedXingHeaderDoesNotThrow() {
        // Valid MPEG-1 Layer III 128kbps 44100Hz Stereo frame header: FF FB 90 00
        val frameHeaderBytes = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
        val header = MpegFrameHeader.parse(frameHeaderBytes, 0)
        val buf = ByteArray(36 + 8)
        frameHeaderBytes.copyInto(buf, 0)
        "Xing".encodeToByteArray().copyInto(buf, 36)
        // flags = 0x3 (frameCount + audioSize), but buffer ends before reading them
        buf[43] = 0x03
        val xing = XingFrame.parseIfPresent(buf, 0, header)
        assertNotNull(xing)
        assertTrue(xing.isFrameCountPresent)
        assertEquals(-1, xing.frameCount)
        assertEquals(-1, xing.audioSize)
    }
}
