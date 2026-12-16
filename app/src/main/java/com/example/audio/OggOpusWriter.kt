package com.example.audio

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * Writes an Ogg Opus file: the Ogg page structure around Opus packets, with the two header
 * packets the format requires.
 *
 * Android's own Ogg muxer only arrived in Android 10, so when the app encodes Opus with its own
 * bundled library this writer is what puts the packets into a file any player can open. It uses
 * nothing beyond java.io, so it can be exercised on a plain JVM.
 */
object OggOpusWriter {

    private const val SERIAL = 0x4F707573
    private const val MAX_SEGMENTS = 255
    private const val MAX_PACKETS_PER_PAGE = 50
    private const val MAX_PAGE_BYTES = 4000
    private const val VENDOR = "Accessible Studio"

    private val CRC_TABLE = IntArray(256).also { table ->
        for (index in 0 until 256) {
            var value = index shl 24
            for (bit in 0 until 8) {
                value = if (value and 0x80000000.toInt() != 0) {
                    (value shl 1) xor 0x04C11DB7
                } else {
                    value shl 1
                }
            }
            table[index] = value
        }
    }

    /** Ogg's checksum: CRC-32 with the 0x04C11DB7 polynomial, no reflection and no final xor. */
    fun crc32(data: ByteArray): Int {
        var crc = 0
        for (byte in data) {
            crc = (crc shl 8) xor CRC_TABLE[((crc ushr 24) xor (byte.toInt() and 0xFF)) and 0xFF]
        }
        return crc
    }

    /** The nineteen byte OpusHead packet: version, channels, pre-skip, input rate, gain, mapping. */
    fun opusHead(channels: Int, preSkip: Int, inputSampleRate: Int): ByteArray {
        val head = ByteArray(19)
        val tag = "OpusHead".toByteArray(Charsets.US_ASCII)
        System.arraycopy(tag, 0, head, 0, 8)
        head[8] = 1
        head[9] = channels.coerceIn(1, 2).toByte()
        head[10] = (preSkip and 0xFF).toByte()
        head[11] = ((preSkip shr 8) and 0xFF).toByte()
        head[12] = (inputSampleRate and 0xFF).toByte()
        head[13] = ((inputSampleRate shr 8) and 0xFF).toByte()
        head[14] = ((inputSampleRate shr 16) and 0xFF).toByte()
        head[15] = ((inputSampleRate shr 24) and 0xFF).toByte()
        head[16] = 0
        head[17] = 0
        head[18] = 0
        return head
    }

    /** The OpusTags comment packet, with a vendor string and no user comments. */
    fun opusTags(vendor: String = VENDOR): ByteArray {
        val vendorBytes = vendor.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        out.write("OpusTags".toByteArray(Charsets.US_ASCII))
        out.write(le32(vendorBytes.size))
        out.write(vendorBytes)
        out.write(le32(0))
        return out.toByteArray()
    }

    private fun le32(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte()
    )

    private fun le64(value: Long): ByteArray = ByteArray(8) { index ->
        ((value shr (8 * index)) and 0xFF).toByte()
    }

    /**
     * Streams packets into pages. The header pages are written first, then audio packets are
     * collected until a page is full, and [finish] writes the last page marked as end of stream.
     */
    class Writer(
        private val out: OutputStream,
        private val channels: Int,
        private val preSkip: Int,
        private val inputSampleRate: Int
    ) {
        private var sequence = 0
        private var samplesWritten = 0
        private var segmentCount = 0
        private var packetBytes = 0
        private val packets = ArrayList<ByteArray>()

        fun start() {
            writePage(listOf(opusHead(channels, preSkip, inputSampleRate)), 0x02, 0L)
            writePage(listOf(opusTags()), 0x00, 0L)
        }

        fun writePacket(packet: ByteArray, samples: Int) {
            val segments = segmentsFor(packet.size)
            if (packets.isNotEmpty() &&
                (packets.size >= MAX_PACKETS_PER_PAGE ||
                    segmentCount + segments > MAX_SEGMENTS ||
                    packetBytes + packet.size > MAX_PAGE_BYTES)
            ) {
                flushPage(0x00, samplesWritten.toLong())
            }
            packets.add(packet)
            segmentCount += segments
            packetBytes += packet.size
            samplesWritten += samples
        }

        fun finish(totalSamples: Int) {
            flushPage(0x04, (totalSamples + preSkip).toLong())
            out.flush()
        }

        private fun flushPage(headerType: Int, granule: Long) {
            writePage(packets.toList(), headerType, granule)
            packets.clear()
            segmentCount = 0
            packetBytes = 0
        }

        private fun segmentsFor(size: Int): Int {
            var segments = size / 255
            if (size % 255 != 0) segments++
            if (segments == 0) segments = 1
            return segments
        }

        private fun writePage(pagePackets: List<ByteArray>, headerType: Int, granule: Long) {
            val segments = ArrayList<Int>()
            for (packet in pagePackets) {
                var remaining = packet.size
                while (remaining >= 255) {
                    segments.add(255)
                    remaining -= 255
                }
                segments.add(remaining)
            }
            var bodySize = 0
            for (packet in pagePackets) bodySize += packet.size
            val page = ByteArray(27 + segments.size + bodySize)
            page[0] = 0x4F
            page[1] = 0x67
            page[2] = 0x67
            page[3] = 0x53
            page[4] = 0
            page[5] = headerType.toByte()
            System.arraycopy(le64(granule), 0, page, 6, 8)
            System.arraycopy(le32(SERIAL), 0, page, 14, 4)
            System.arraycopy(le32(sequence), 0, page, 18, 4)
            page[22] = 0
            page[23] = 0
            page[24] = 0
            page[25] = 0
            page[26] = segments.size.toByte()
            var offset = 27
            for (segment in segments) {
                page[offset++] = segment.toByte()
            }
            for (packet in pagePackets) {
                System.arraycopy(packet, 0, page, offset, packet.size)
                offset += packet.size
            }
            val checksum = crc32(page)
            System.arraycopy(le32(checksum), 0, page, 22, 4)
            out.write(page)
            sequence++
        }
    }

    /** Convenience for a whole file: writes the header pages, every packet, then the end page. */
    fun writeFile(
        file: File,
        packets: List<ByteArray>,
        samplesPerPacket: Int,
        totalSamples: Int,
        channels: Int,
        preSkip: Int,
        inputSampleRate: Int
    ) {
        BufferedOutputStream(FileOutputStream(file), 1 shl 16).use { stream ->
            val writer = Writer(stream, channels, preSkip, inputSampleRate)
            writer.start()
            for (packet in packets) writer.writePacket(packet, samplesPerPacket)
            writer.finish(totalSamples)
        }
    }
}
