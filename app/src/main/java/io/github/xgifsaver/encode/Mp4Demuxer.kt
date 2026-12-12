package io.github.xgifsaver.encode

import java.io.IOException
import java.nio.ByteBuffer

/**
 * Reads the single video track of a non-fragmented MP4 straight from its boxes.
 *
 * We don't use MediaExtractor because some vendor builds reject valid Source MP4s outright
 * (vivo, Android 15: no tracks found for X's "Twitter-vork muxer" files).
 */
class Mp4Demuxer private constructor(private val data: ByteArray) {
    class Sample(val offset: Int, val size: Int, val ptsUs: Long, val isSync: Boolean)

    class VideoTrack(
        val mime: String,
        val width: Int,
        val height: Int,
        /** Codec config as Annex-B NAL units: csd-0, csd-1, ... */
        val csd: List<ByteArray>,
        /** In decode order. */
        val samples: List<Sample>,
        /** When the last Source Frame stops showing, on the same clock as the samples. */
        val endUs: Long,
        private val nalLengthSize: Int,
        private val data: ByteArray,
    ) {
        /** One sample's NAL units, with length prefixes replaced by Annex-B start codes. */
        fun annexB(sample: Sample): ByteArray {
            val out = java.io.ByteArrayOutputStream(sample.size + 16)
            var i = sample.offset
            val end = sample.offset + sample.size
            while (i + nalLengthSize <= end) {
                var len = 0
                repeat(nalLengthSize) { len = (len shl 8) or (data[i + it].toInt() and 0xff) }
                i += nalLengthSize
                if (len <= 0 || i + len > end) throw IOException("损坏的 NAL 长度")
                out.write(START_CODE)
                out.write(data, i, len)
                i += len
            }
            return out.toByteArray()
        }
    }

    companion object {
        private val START_CODE = byteArrayOf(0, 0, 0, 1)

        fun parse(data: ByteArray): VideoTrack = Mp4Demuxer(data).videoTrack()
    }

    private class Box(val type: String, val start: Int, val end: Int)

    private fun u8(i: Int) = data[i].toInt() and 0xff
    private fun u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
    private fun u32(i: Int) = (u8(i).toLong() shl 24) or (u8(i + 1).toLong() shl 16) or (u8(i + 2).toLong() shl 8) or u8(i + 3).toLong()
    private fun s32(i: Int) = u32(i).toInt()
    private fun u64(i: Int) = (u32(i) shl 32) or u32(i + 4)

    /** Child boxes of the range [start, end). [start] points at the first child header. */
    private fun children(start: Int, end: Int): List<Box> {
        val boxes = mutableListOf<Box>()
        var i = start
        while (i + 8 <= end) {
            var size = u32(i)
            val type = String(data, i + 4, 4, Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L) {
                size = u64(i + 8)
                header = 16
            } else if (size == 0L) {
                size = (end - i).toLong()
            }
            if (size < header || i + size > end) throw IOException("MP4 结构损坏（$type）")
            boxes += Box(type, i + header, (i + size).toInt())
            i += size.toInt()
        }
        return boxes
    }

    private fun List<Box>.find(type: String) = firstOrNull { it.type == type }
    private fun List<Box>.need(type: String) = find(type) ?: throw IOException("MP4 缺少 $type")

    private fun videoTrack(): VideoTrack {
        val top = children(0, data.size)
        val moov = top.need("moov")
        val moovKids = children(moov.start, moov.end)
        val movieTimescale = moovKids.find("mvhd")?.let { fullBoxTimescale(it) } ?: 1L
        for (trak in moovKids.filter { it.type == "trak" }) {
            val trakKids = children(trak.start, trak.end)
            val mdia = children(trakKids.need("mdia").let { it.start }, trakKids.need("mdia").end)
            val hdlr = mdia.need("hdlr")
            if (String(data, hdlr.start + 8, 4, Charsets.ISO_8859_1) != "vide") continue
            return buildTrack(trakKids, mdia, movieTimescale)
        }
        throw IOException("MP4 中没有视频轨")
    }

    private fun fullBoxTimescale(box: Box): Long =
        if (u8(box.start) == 1) u32(box.start + 20) else u32(box.start + 12)

    private fun buildTrack(trakKids: List<Box>, mdia: List<Box>, movieTimescale: Long): VideoTrack {
        val mdhd = mdia.need("mdhd")
        val timescale = fullBoxTimescale(mdhd)
        val mediaDuration = if (u8(mdhd.start) == 1) u64(mdhd.start + 24) else u32(mdhd.start + 16)
        val minf = mdia.need("minf").let { children(it.start, it.end) }
        val stbl = minf.need("stbl").let { children(it.start, it.end) }

        // stsd: one visual sample entry with avcC or hvcC.
        val stsd = stbl.need("stsd")
        val entry = children(stsd.start + 8, stsd.end).firstOrNull() ?: throw IOException("MP4 缺少样本描述")
        val width = u16(entry.start + 24)
        val height = u16(entry.start + 26)
        val config = children(entry.start + 78, entry.end)
        val (mime, csd, nalLengthSize) = when {
            config.find("avcC") != null -> avcConfig(config.need("avcC"))
            config.find("hvcC") != null -> hevcConfig(config.need("hvcC"))
            else -> throw IOException("不支持的视频编码：${entry.type}")
        }

        // Sample sizes.
        val stsz = stbl.need("stsz")
        val fixedSize = u32(stsz.start + 4).toInt()
        val count = u32(stsz.start + 8).toInt()
        val sizes = IntArray(count) { if (fixedSize != 0) fixedSize else u32(stsz.start + 12 + 4 * it).toInt() }

        // Chunk offsets and sample-to-chunk mapping.
        val chunkOffsets = stbl.find("stco")?.let { b -> LongArray(u32(b.start + 4).toInt()) { u32(b.start + 8 + 4 * it) } }
            ?: stbl.need("co64").let { b -> LongArray(u32(b.start + 4).toInt()) { u64(b.start + 8 + 8 * it) } }
        val stsc = stbl.need("stsc")
        val stscCount = u32(stsc.start + 4).toInt()
        val offsets = LongArray(count)
        var sample = 0
        for (e in 0 until stscCount) {
            val p = stsc.start + 8 + 12 * e
            val firstChunk = u32(p).toInt() - 1
            val perChunk = u32(p + 4).toInt()
            val lastChunk = if (e + 1 < stscCount) u32(p + 12).toInt() - 1 else chunkOffsets.size
            for (chunk in firstChunk until lastChunk) {
                var off = chunkOffsets[chunk]
                repeat(perChunk) {
                    if (sample < count) {
                        offsets[sample] = off
                        off += sizes[sample]
                        sample++
                    }
                }
            }
        }
        if (sample != count) throw IOException("MP4 样本表不完整（$sample/$count）")

        // Decode times, composition offsets, sync samples.
        val dts = LongArray(count)
        val stts = stbl.need("stts")
        var t = 0L
        var s = 0
        for (e in 0 until u32(stts.start + 4).toInt()) {
            val n = u32(stts.start + 8 + 8 * e).toInt()
            val delta = u32(stts.start + 12 + 8 * e)
            repeat(n) {
                if (s < count) dts[s++] = t
                t += delta
            }
        }
        val decodeEnd = t
        val cto = LongArray(count)
        stbl.find("ctts")?.let { b ->
            val signed = u8(b.start) == 1
            var k = 0
            for (e in 0 until u32(b.start + 4).toInt()) {
                val n = u32(b.start + 8 + 8 * e).toInt()
                val off = if (signed) s32(b.start + 12 + 8 * e).toLong() else u32(b.start + 12 + 8 * e)
                repeat(n) { if (k < count) cto[k++] = off }
            }
        }
        val sync = stbl.find("stss")?.let { b -> (0 until u32(b.start + 4).toInt()).map { u32(b.start + 8 + 4 * it).toInt() - 1 }.toSet() }

        // Edit list: where presentation starts, and how long it lasts.
        var mediaStart = 0L
        var presentedTicks = -1L
        trakKids.find("edts")?.let { edts ->
            children(edts.start, edts.end).find("elst")?.let { b ->
                val v1 = u8(b.start) == 1
                val entries = u32(b.start + 4).toInt()
                var p = b.start + 8
                repeat(entries) {
                    val segment = if (v1) u64(p) else u32(p)
                    val mediaTime = if (v1) u64(p + 8) else s32(p + 4).toLong()
                    p += if (v1) 20 else 12
                    if (mediaTime >= 0 && presentedTicks < 0) {
                        mediaStart = mediaTime
                        presentedTicks = segment * timescale / movieTimescale
                    }
                }
            }
        }

        fun us(ticks: Long) = ticks * 1_000_000 / timescale
        val samples = (0 until count).map { i ->
            if (offsets[i] + sizes[i] > data.size) throw IOException("MP4 文件被截断")
            Sample(offsets[i].toInt(), sizes[i], us(dts[i] + cto[i] - mediaStart), sync?.contains(i) ?: true)
        }
        val endTicks = when {
            presentedTicks > 0 -> presentedTicks
            mediaDuration > 0 -> mediaDuration - mediaStart
            else -> decodeEnd - mediaStart
        }
        return VideoTrack(mime, width, height, csd, samples, us(endTicks), nalLengthSize, data)
    }

    private fun avcConfig(box: Box): Triple<String, List<ByteArray>, Int> {
        var p = box.start
        val lengthSize = (u8(p + 4) and 3) + 1
        val spsCount = u8(p + 5) and 0x1f
        p += 6
        val sps = java.io.ByteArrayOutputStream()
        repeat(spsCount) {
            val len = u16(p)
            sps.write(START_CODE); sps.write(data, p + 2, len)
            p += 2 + len
        }
        val pps = java.io.ByteArrayOutputStream()
        val ppsCount = u8(p)
        p += 1
        repeat(ppsCount) {
            val len = u16(p)
            pps.write(START_CODE); pps.write(data, p + 2, len)
            p += 2 + len
        }
        return Triple("video/avc", listOf(sps.toByteArray(), pps.toByteArray()), lengthSize)
    }

    private fun hevcConfig(box: Box): Triple<String, List<ByteArray>, Int> {
        val lengthSize = (u8(box.start + 21) and 3) + 1
        var p = box.start + 23
        val out = java.io.ByteArrayOutputStream()
        repeat(u8(box.start + 22)) {
            p += 1
            val n = u16(p)
            p += 2
            repeat(n) {
                val len = u16(p)
                out.write(START_CODE); out.write(data, p + 2, len)
                p += 2 + len
            }
        }
        return Triple("video/hevc", listOf(out.toByteArray()), lengthSize)
    }
}
