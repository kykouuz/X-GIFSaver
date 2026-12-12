package io.github.xgifsaver.encode

import android.graphics.ImageFormat
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/** The video track of a Source MP4: its timing, and frame-exact decoding to RGBA. */
class Mp4Frames(file: File) : Closeable {
    private val track = Mp4Demuxer.parse(file.readBytes())

    /** Presentation timestamps of every Source Frame, in display order. */
    val ptsUs: List<Long> = track.samples.map { it.ptsUs }.sorted()
        .also { if (it.isEmpty()) throw IOException("MP4 中没有视频帧") }

    /** When the last Source Frame stops showing. */
    val endUs: Long = maxOf(track.endUs, ptsUs.last() + 1)

    /**
     * Decodes the Source Frames whose indices are in [wanted], in display order, calling [onFrame]
     * with tightly packed RGBA of [width] x [height].
     */
    fun decode(wanted: Set<Int>, checkCancelled: () -> Unit, onFrame: (index: Int, width: Int, height: Int, rgba: ByteArray) -> Unit) {
        val format = MediaFormat.createVideoFormat(track.mime, track.width, track.height).apply {
            track.csd.forEachIndexed { i, bytes -> setByteBuffer("csd-$i", ByteBuffer.wrap(bytes)) }
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, track.samples.maxOf { it.size } * 2 + 1024)
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        }
        val indexOfPts = ptsUs.withIndex().associate { (i, t) -> t to i }
        val codec = MediaCodec.createDecoderByType(track.mime)
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var next = 0
            var inputDone = false
            var nextExpected = 0
            var converter: YuvToRgba? = null
            while (true) {
                checkCancelled()
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        if (next == track.samples.size) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val sample = track.samples[next++]
                            val bytes = track.annexB(sample)
                            codec.getInputBuffer(inIndex)!!.put(bytes)
                            val flags = if (sample.isSync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                            codec.queueInputBuffer(inIndex, 0, bytes.size, sample.ptsUs, flags)
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) converter = null
                if (outIndex < 0) continue
                if (info.size > 0) {
                    val index = indexOfPts[info.presentationTimeUs] ?: nextExpected
                    nextExpected = index + 1
                    if (index in wanted) {
                        val conv = converter ?: YuvToRgba.forFormat(codec.outputFormat, track.height).also { converter = it }
                        codec.getOutputImage(outIndex)!!.use { image ->
                            onFrame(index, image.cropRect.width(), image.cropRect.height(), conv.convert(image))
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

    override fun close() = Unit
}

/** YUV 4:2:0 to RGBA, using the color matrix and range declared by the stream. */
internal class YuvToRgba(private val kr: Double, private val kb: Double, private val fullRange: Boolean) {
    companion object {
        /** Uses the colour info the decoder reports from the bitstream, else guesses from [height]. */
        fun forFormat(format: MediaFormat, height: Int): YuvToRgba {
            val standard = format.intOrNull(MediaFormat.KEY_COLOR_STANDARD)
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
