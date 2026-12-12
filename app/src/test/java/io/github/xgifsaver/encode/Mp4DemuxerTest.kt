package io.github.xgifsaver.encode

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Uses the Source MP4s in androidTest/assets (git-ignored; see AGENTS.md for how to fetch them). */
class Mp4DemuxerTest {
    private fun sample(name: String): ByteArray {
        val f = File("src/androidTest/assets/$name")
        assumeTrue("$name not downloaded", f.exists())
        return f.readBytes()
    }

    @Test fun `parses the vork-muxer file that MediaExtractor rejects on vivo`() {
        val track = Mp4Demuxer.parse(sample("kaede.mp4"))
        assertEquals("video/avc", track.mime)
        assertEquals(500, track.width)
        assertEquals(500, track.height)
        assertEquals(62, track.samples.size)
        val pts = track.samples.map { it.ptsUs }.sorted()
        assertEquals(0L, pts.first())
        assertEquals((0 until 62).map { it * 20_000L }, pts)
        assertEquals(1_240_000L, track.endUs)
        assertEquals(true, track.samples[0].isSync)
        assertArrayEquals(byteArrayOf(0, 0, 0, 1, 0x67), track.csd[0].copyOf(5))
        assertArrayEquals(byteArrayOf(0, 0, 0, 1, 0x68), track.csd[1].copyOf(5))
        assertArrayEquals(byteArrayOf(0, 0, 0, 1), track.annexB(track.samples[0]).copyOf(4))
    }

    @Test fun `parses the older ffmpeg-style file`() {
        val track = Mp4Demuxer.parse(sample("takke.mp4"))
        assertEquals(400, track.width)
        assertEquals(274, track.height)
        assertEquals(25, track.samples.size)
        assertEquals(2_400_000L, track.endUs)
    }
}
