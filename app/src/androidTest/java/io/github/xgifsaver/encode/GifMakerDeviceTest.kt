package io.github.xgifsaver.encode

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** Runs the real decode -> gifski pipeline on a Source MP4 downloaded from X (takke/780936369677832192). */
@RunWith(AndroidJUnit4::class)
class GifMakerDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var mp4: File

    @Before fun copyAsset() {
        mp4 = File(context.cacheDir, "takke.mp4")
        InstrumentationRegistry.getInstrumentation().context.assets.open("takke.mp4").use { input ->
            mp4.outputStream().use { input.copyTo(it) }
        }
    }

    @Test fun savedGifKeepsSizeTimingAndLooping() {
        val out = File(context.cacheDir, "takke.gif")
        GifMaker(context.cacheDir).encode(mp4, out)
        val gif = GifInfo.parse(out.readBytes())
        val plan = Mp4Frames(mp4).use { FramePlan.plan(it.ptsUs, it.endUs) }

        assertEquals(400, gif.width)
        assertEquals(274, gif.height)
        assertTrue("loops forever", gif.loopsForever)
        assertTrue("frames ${gif.delaysCs.size} <= plan ${plan.size}", gif.delaysCs.size in 1..plan.size)
        assertEquals("total duration (cs)", plan.sumOf { it.delayCs }, gif.delaysCs.sum())
    }

    @Test fun decodedColoursMatchThePlatformDecoder() {
        var ours: ByteArray? = null
        Mp4Frames(mp4).use { frames ->
            frames.decode(setOf(0), {}) { _, _, _, rgba -> ours = rgba }
        }
        val reference = MediaMetadataRetriever().run {
            setDataSource(mp4.absolutePath)
            getFrameAtIndex(0)!!.also { release() }
        }
        val px = IntArray(reference.width * reference.height)
        reference.getPixels(px, 0, reference.width, 0, 0, reference.width, reference.height)
        val mean = meanAbsDiff(ours!!, px)
        assertTrue("mean channel difference $mean", mean < 4.0)
    }

    @Test fun gifFirstFrameMatchesDecodedFrame() {
        val out = File(context.cacheDir, "takke_first.gif")
        GifMaker(context.cacheDir).encode(mp4, out)
        var ours: ByteArray? = null
        Mp4Frames(mp4).use { it.decode(setOf(0), {}) { _, _, _, rgba -> ours = rgba } }
        val bmp = BitmapFactory.decodeFile(out.absolutePath)
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val mean = meanAbsDiff(ours!!, px)
        assertTrue("mean channel difference $mean", mean < 4.0)
    }

    /** FuyuKaede_VRC/2129140475164811307 failed on device with "MP4 中没有视频轨". */
    @Test fun encodesKaedeSample() {
        val src = File(context.cacheDir, "kaede.mp4")
        InstrumentationRegistry.getInstrumentation().context.assets.open("kaede.mp4").use { input ->
            src.outputStream().use { input.copyTo(it) }
        }
        val out = File(context.cacheDir, "kaede.gif")
        GifMaker(context.cacheDir).encode(src, out)
        assertTrue(GifInfo.parse(out.readBytes()).delaysCs.isNotEmpty())
    }

    private fun meanAbsDiff(rgba: ByteArray, argb: IntArray): Double {
        var sum = 0L
        for (i in argb.indices) {
            val c = argb[i]
            sum += abs((rgba[i * 4].toInt() and 0xff) - (c shr 16 and 0xff)) +
                abs((rgba[i * 4 + 1].toInt() and 0xff) - (c shr 8 and 0xff)) +
                abs((rgba[i * 4 + 2].toInt() and 0xff) - (c and 0xff))
        }
        return sum / (argb.size * 3.0)
    }
}

/** Minimal GIF block walker: logical size, per-frame delays, and the NETSCAPE loop count. */
private class GifInfo(val width: Int, val height: Int, val delaysCs: List<Int>, val loopsForever: Boolean) {
    companion object {
        fun parse(b: ByteArray): GifInfo {
            require(String(b, 0, 6) == "GIF89a") { "not GIF89a" }
            fun u16(i: Int) = (b[i].toInt() and 0xff) or ((b[i + 1].toInt() and 0xff) shl 8)
            fun skipSubBlocks(start: Int): Int {
                var i = start
                while (b[i].toInt() != 0) i += (b[i].toInt() and 0xff) + 1
                return i + 1
            }
            val flags = b[10].toInt()
            var i = 13 + if (flags and 0x80 != 0) 3 * (1 shl ((flags and 7) + 1)) else 0
            val delays = mutableListOf<Int>()
            var pendingDelay = 0
            var loops = false
            while (true) {
                when (b[i].toInt() and 0xff) {
                    0x21 -> {
                        val label = b[i + 1].toInt() and 0xff
                        if (label == 0xF9) pendingDelay = u16(i + 4)
                        if (label == 0xFF && String(b, i + 3, 11) == "NETSCAPE2.0") loops = u16(i + 16) == 0
                        i = skipSubBlocks(i + 2)
                    }
                    0x2C -> {
                        val packed = b[i + 9].toInt()
                        i += 10 + if (packed and 0x80 != 0) 3 * (1 shl ((packed and 7) + 1)) else 0
                        i = skipSubBlocks(i + 1)
                        delays += pendingDelay
                        pendingDelay = 0
                    }
                    0x3B -> return GifInfo(u16(6), u16(8), delays, loops)
                    else -> error("bad block 0x%02x at $i".format(b[i]))
                }
            }
        }
    }
}
