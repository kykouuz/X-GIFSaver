package io.github.xgifsaver.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaJsonTest {
    private fun fixture(name: String) =
        javaClass.getResource("/fixtures/$name")!!.readText()

    private val expected = XGif(
        postId = "780936369677832192",
        author = "takke",
        index = 1,
        mp4Url = "https://video.twimg.com/tweet_video/CtZxeK3VUAAkBjw.mp4",
        thumbnailUrl = "https://pbs.twimg.com/tweet_video_thumb/CtZxeK3VUAAkBjw.jpg",
        width = 400,
        height = 274,
    )

    @Test fun `parses a real syndication response`() {
        val r = MediaJson.parseSyndication("780936369677832192", fixture("syndication_gif.json"))
        assertEquals(listOf(expected), r.gifs)
        assertTrue(r.quotedGifs.isEmpty())
    }

    @Test fun `parses a real fxtwitter response`() {
        val r = MediaJson.parseFxTwitter("780936369677832192", fixture("fxtwitter_gif.json"))
        assertEquals(listOf(expected), r.gifs)
        assertTrue(r.quotedGifs.isEmpty())
    }

    @Test fun `syndication separates quoted gifs and skips videos and photos`() {
        val body = """
            {"__typename":"Tweet","id_str":"2","user":{"screen_name":"a"},
             "mediaDetails":[
               {"type":"photo","media_url_https":"p"},
               {"type":"video","video_info":{"variants":[{"bitrate":800,"content_type":"video/mp4","url":"v.mp4"}]}},
               {"type":"animated_gif","original_info":{"width":10,"height":20},
                "video_info":{"variants":[{"bitrate":0,"content_type":"video/mp4","url":"g1.mp4"}]}},
               {"type":"animated_gif","video_info":{"variants":[{"bitrate":0,"content_type":"video/mp4","url":"g2.mp4"}]}}],
             "quoted_tweet":{"id_str":"1","user":{"screen_name":"b"},
               "mediaDetails":[{"type":"animated_gif","video_info":{"variants":[{"content_type":"video/mp4","url":"q.mp4"}]}}]}}
        """.trimIndent()
        val r = MediaJson.parseSyndication("2", body)
        assertEquals(listOf("g1.mp4" to 1, "g2.mp4" to 2), r.gifs.map { it.mp4Url to it.index })
        assertEquals(10, r.gifs[0].width)
        assertEquals(listOf(XGif("1", "b", 1, "q.mp4", null, 0, 0)), r.quotedGifs)
    }

    @Test(expected = LookupException.NotFound::class)
    fun `empty syndication body means not found`() {
        MediaJson.parseSyndication("1", "{}")
    }

    @Test(expected = LookupException.NotFound::class)
    fun `tombstone means not found`() {
        MediaJson.parseSyndication("1", """{"__typename":"TweetTombstone"}""")
    }
}
