package io.github.xgifsaver.lookup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal suspend fun httpGet(url: String): Pair<Int, String> = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "X-GIFsaver (Android)")
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
    } finally {
        conn.disconnect()
    }
}

/** X's embed endpoint. Needs no login, and only serves public posts. */
class SyndicationLookup : PostLookup {
    override suspend fun lookup(postId: String): PostGifs {
        val (code, body) = httpGet(
            "https://cdn.syndication.twimg.com/tweet-result?id=$postId&lang=zh&token=${SyndicationToken.of(postId)}",
        )
        return when (code) {
            200 -> MediaJson.parseSyndication(postId, body)
            404 -> throw LookupException.NotFound()
            else -> throw LookupException.Unavailable("Syndication 返回 $code")
        }
    }
}

/** Third-party fallback. The post ID is sent to api.fxtwitter.com. */
class FxTwitterLookup : PostLookup {
    override suspend fun lookup(postId: String): PostGifs {
        val (_, body) = httpGet("https://api.fxtwitter.com/2/status/$postId")
        return MediaJson.parseFxTwitter(postId, body)
    }
}

/**
 * Tries [primary]; on any failure, and when [fallbackEnabled], tries [fallback]. NotFound also falls
 * back, because X's embed endpoint hides some public posts (e.g. ones marked sensitive).
 */
class FallbackLookup(
    private val primary: PostLookup,
    private val fallback: PostLookup,
    private val fallbackEnabled: () -> Boolean,
) : PostLookup {
    override suspend fun lookup(postId: String): PostGifs = try {
        primary.lookup(postId)
    } catch (e: Exception) {
        if (!fallbackEnabled()) throw e.asLookupError()
        try {
            fallback.lookup(postId)
        } catch (f: Exception) {
            throw f.asLookupError()
        }
    }

    private fun Exception.asLookupError(): Exception = when (this) {
        is LookupException -> this
        is IOException -> LookupException.Unavailable("网络错误：${message ?: javaClass.simpleName}")
        else -> LookupException.Unavailable(message ?: javaClass.simpleName)
    }
}
