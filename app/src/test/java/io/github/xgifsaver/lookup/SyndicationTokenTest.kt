package io.github.xgifsaver.lookup

import org.junit.Assert.assertEquals
import org.junit.Test

class SyndicationTokenTest {
    /** Expected values were produced by Node.js running the original JS expression. */
    @Test fun `matches the JavaScript implementation`() {
        assertEquals("6dq1a2xwd93", SyndicationToken.of("20"))
        assertEquals("3r52szk9zpi", SyndicationToken.of("1548602399862013953"))
        assertEquals("4iuck2sksik", SyndicationToken.of("1866043587355181056"))
        assertEquals("1w5dtm4jvph", SyndicationToken.of("780936369677832192"))
    }
}
