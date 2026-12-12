package io.github.xgifsaver.lookup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Parsers for the two response shapes we read. Both are undocumented, so every field is treated as optional. */
internal object MediaJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseSyndication(postId: String, body: String): PostGifs {
        val root = json.parseToJsonElement(body) as? JsonObject ?: throw LookupException.NotFound()
        if (root.isEmpty() || root.str("__typename") == "TweetTombstone") throw LookupException.NotFound()
        val quoted = root["quoted_tweet"] as? JsonObject
        return PostGifs(
            postId = root.str("id_str") ?: postId,
            gifs = syndicationGifs(root),
            quotedGifs = quoted?.let(::syndicationGifs).orEmpty(),
        )
    }

    private fun syndicationGifs(tweet: JsonObject): List<XGif> {
        val postId = tweet.str("id_str") ?: return emptyList()
        val author = tweet.obj("user")?.str("screen_name") ?: "unknown"
        return tweet.arr("mediaDetails").orEmpty()
            .mapNotNull { it as? JsonObject }
            .filter { it.str("type") == "animated_gif" }
            .mapIndexedNotNull { i, media ->
                val mp4 = media.obj("video_info")?.arr("variants").orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .filter { it.str("content_type") == "video/mp4" }
                    .maxByOrNull { it.long("bitrate") ?: 0 }
                    ?.str("url") ?: return@mapIndexedNotNull null
                val info = media.obj("original_info")
                XGif(postId, author, i + 1, mp4, media.str("media_url_https"), info?.int("width") ?: 0, info?.int("height") ?: 0)
            }
    }

    fun parseFxTwitter(postId: String, body: String): PostGifs {
        val root = json.parseToJsonElement(body) as? JsonObject ?: throw LookupException.Unavailable("FxTwitter 响应无效")
        when (root.int("code")) {
            null, 200 -> Unit
            404, 401 -> throw LookupException.NotFound()
            else -> throw LookupException.Unavailable("FxTwitter 返回 ${root.int("code")}")
        }
        val status = root.obj("status") ?: root.obj("tweet") ?: throw LookupException.NotFound()
        return PostGifs(
            postId = status.str("id") ?: postId,
            gifs = fxGifs(status, postId),
            quotedGifs = status.obj("quote")?.let { fxGifs(it, null) }.orEmpty(),
        )
    }

    private fun fxGifs(status: JsonObject, fallbackId: String?): List<XGif> {
        val postId = status.str("id") ?: fallbackId ?: return emptyList()
        val author = status.obj("author")?.str("screen_name") ?: "unknown"
        val media = status.obj("media") ?: return emptyList()
        val all = media.arr("all") ?: media.arr("videos") ?: return emptyList()
        return all.mapNotNull { it as? JsonObject }
            .filter { it.str("type") == "gif" && it.str("url")?.contains(".mp4") == true }
            .mapIndexed { i, m ->
                XGif(postId, author, i + 1, m.str("url")!!, m.str("thumbnail_url"), m.int("width") ?: 0, m.int("height") ?: 0)
            }
    }

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.arr(key: String) = this[key] as? JsonArray
    private fun JsonObject.prim(key: String) = this[key] as? JsonPrimitive
    private fun JsonObject.str(key: String) = prim(key)?.takeIf { it.isString }?.content
    private fun JsonObject.int(key: String) = prim(key)?.intOrNull
    private fun JsonObject.long(key: String) = prim(key)?.longOrNull
}
