package io.github.xgifsaver.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostUrlTest {
    @Test fun `finds ids in all common link shapes`() {
        listOf(
            "https://x.com/takke/status/780936369677832192",
            "https://twitter.com/takke/status/780936369677832192?s=20&t=abc",
            "看这个 https://mobile.twitter.com/takke/status/780936369677832192/photo/1 哈哈",
            "https://x.com/i/status/780936369677832192",
            "https://twitter.com/i/web/status/780936369677832192",
            "https://fxtwitter.com/takke/status/780936369677832192",
            "https://vxtwitter.com/takke/statuses/780936369677832192",
            "HTTPS://X.COM/takke/status/780936369677832192",
        ).forEach { assertEquals(it, "780936369677832192", PostUrl.findPostId(it)) }
    }

    @Test fun `ignores non-post links`() {
        assertNull(PostUrl.findPostId("https://x.com/takke"))
        assertNull(PostUrl.findPostId("https://example.com/a/status/123456"))
        assertNull(PostUrl.findPostId("没有链接"))
    }
}
