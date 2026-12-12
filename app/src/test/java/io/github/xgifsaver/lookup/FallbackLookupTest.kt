package io.github.xgifsaver.lookup

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FallbackLookupTest {
    private val found = PostGifs("1", emptyList(), emptyList())
    private var fallbackCalls = 0
    private val fallback = PostLookup { fallbackCalls++; found }

    @Test fun `network failure falls back when enabled`() = runTest {
        val r = FallbackLookup({ throw IOException("down") }, fallback) { true }.lookup("1")
        assertEquals(found, r)
        assertEquals(1, fallbackCalls)
    }

    @Test fun `disabled fallback reports the primary error`() = runTest {
        val e = runCatching { FallbackLookup({ throw IOException("down") }, fallback) { false }.lookup("1") }.exceptionOrNull()
        assertTrue(e is LookupException.Unavailable)
        assertEquals(0, fallbackCalls)
    }

    @Test fun `not found on X still tries the fallback`() = runTest {
        val r = FallbackLookup({ throw LookupException.NotFound() }, fallback) { true }.lookup("1")
        assertEquals(found, r)
        assertEquals(1, fallbackCalls)
    }

    @Test fun `fallback error is reported when both fail`() = runTest {
        val e = runCatching {
            FallbackLookup({ throw IOException("down") }, { throw LookupException.NotFound() }) { true }.lookup("1")
        }.exceptionOrNull()
        assertTrue(e is LookupException.NotFound)
    }
}
