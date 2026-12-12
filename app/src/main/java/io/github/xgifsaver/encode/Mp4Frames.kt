package io.github.xgifsaver.encode

import android.graphics.ImageFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.Closeable
import java.io.File
import java.io.IOException

/** The video track of a Source MP4: its timing, and frame-exact decoding to RGBA. */
class Mp4Frames(private val file: File) : Closeable {
    private val extractor = MediaExtractor().apply { setDataSource(file.absolutePath) }
    private val track: Int
    private val format: MediaFormat

    /** Presentation timestamps of every Source Frame, in display order. */
    val ptsUs: List<Long>

    /** When the last Source Frame stops showing. */
    val endUs: Long

    init {
        track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        } ?: throw IOException("MP4 中没有视频轨")
        format = extractor.getTrackFormat(track)
        extractor.selectTrack(track)
        val times = mutableListOf<Long>()
        while (true) {
            val t = extractor.sampleTime
            if (t < 0) break
            times += t
            extractor.advance()
        }
        if (times.isEmpty()) throw IOException("MP4 中没有视频帧")
        ptsUs = times.sorted()
        val lastGap = if (ptsUs.size > 1) ptsUs.last() - ptsUs[ptsUs.size - 2] else 100_000
        val duration = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0
        endUs = if (duration > ptsUs.last()) duration else ptsUs.last() + lastGap
    }

    /**
     * Decodes the Source Frames whose indices are in [wanted], in display order, calling [onFrame]
     * with tightly packed RGBA of [width] x [height] (known once the first frame arrives).
     */
    fun decode(wanted: Set<Int>, checkCancelled: () -> Unit, onFrame: (index: Int, width: Int, height: Int, rgba: ByteArray) -> Unit) {
        extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val indexOfPts = ptsUs.withIndex().associate { (i, t) -> t to i }
        val converter = YuvToRgba.forFormat(format)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        try {
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var nextExpected = 0
            while (true) {
                checkCancelled()
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(inIndex)!!, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex < 0) continue
                if (info.size > 0) {
                    val index = indexOfPts[info.presentationTimeUs] ?: nextExpected
                    nextExpected = index + 1
                    if (index in wanted) {
                        codec.getOutputImage(outIndex)!!.use { image ->
                            val rgba = converter.convert(image)
                            onFrame(index, image.cropRect.width(), image.cropRect.height(), rgba)
                        }
                    }
                }
                codec.releaseOutputBuffer(outIndex, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            codec.stop()
        } finally {
            codec.release()
        }
    }

    override fun close() = extractor.release()
}

/** YUV 4:2:0 to RGBA, using the color matrix and range declared by the stream. */
internal class YuvToRgba(private val kr: Double, private val kb: Double, private val fullRange: Boolean) {
    companion object {
        fun forFormat(format: MediaFormat): YuvToRgba {
            val standard = format.intOrNull(MediaFormat.KEY_COLOR_STANDARD)
            val height = format.getInteger(MediaFormat.KEY_HEIGHT)
            val bt709 = when (standard) {
                MediaFormat.COLOR_STANDARD_BT709 -> true
                MediaFormat.COLOR_STANDARD_BT601_NTSC, MediaFormat.COLOR_STANDARD_BT601_PAL -> false
                else -> height >= 720
            }
            val full = format.intOrNull(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL
            return if (bt709) YuvToRgba(0.2126, 0.0722, full) else YuvToRgba(0.299, 0.114, full)
        }

        private fun MediaFormat.intOrNull(key: String) = if (containsKey(key)) getInteger(key) else null
    }

    // 16.16 fixed-point coefficients.
    private val yScale: Int
    private val crToR: Int
    private val cbToG: Int
    private val crToG: Int
    private val cbToB: Int

    init {
        val kg = 1 - kr - kb
        val ys = if (fullRange) 1.0 else 255.0 / 219.0
        val cs = if (fullRange) 1.0 else 255.0 / 224.0
        fun fx(v: Double) = (v * 65536).toInt()
        yScale = fx(ys)
        crToR = fx(2 * (1 - kr) * cs)
        cbToB = fx(2 * (1 - kb) * cs)
        cbToG = fx(2 * (1 - kb) * kb / kg * cs)
        crToG = fx(2 * (1 - kr) * kr / kg * cs)
    }

    fun convert(image: Image): ByteArray {
        require(image.format == ImageFormat.YUV_420_888) { "unexpected image format ${image.format}" }
        val crop = image.cropRect
        val w = crop.width()
        val h = crop.height()
        val (yp, up, vp) = image.planes
        val yBuf = yp.buffer
        val uBuf = up.buffer
        val vBuf = vp.buffer
        val yRow = yp.rowStride
        val yPix = yp.pixelStride
        val cRow = up.rowStride
        val cPix = up.pixelStride
        val yOff = if (fullRange) 0 else 16
        val out = ByteArray(w * h * 4)
        var o = 0
        for (row in 0 until h) {
            val sy = row + crop.top
            val yBase = sy * yRow
            val cBase = (sy / 2) * cRow
            for (col in 0 until w) {
                val sx = col + crop.left
                val y = ((yBuf.get(yBase + sx * yPix).toInt() and 0xff) - yOff) * yScale
                val ci = cBase + (sx / 2) * cPix
                val cb = (uBuf.get(ci).toInt() and 0xff) - 128
                val cr = (vBuf.get(ci).toInt() and 0xff) - 128
                out[o] = clamp((y + crToR * cr) shr 16)
                out[o + 1] = clamp((y - cbToG * cb - crToG * cr) shr 16)
                out[o + 2] = clamp((y + cbToB * cb) shr 16)
                out[o + 3] = -1
                o += 4
            }
        }
        return out
    }

    private fun clamp(v: Int): Byte = (if (v < 0) 0 else if (v > 255) 255 else v).toByte()
}
