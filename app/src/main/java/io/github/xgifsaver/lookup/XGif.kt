package io.github.xgifsaver.lookup

/** One X GIF, carrying the identity of the post it belongs to. [index] is 1-based among that post's X GIFs. */
data class XGif(
    val postId: String,
    val author: String,
    val index: Int,
    val mp4Url: String,
    val thumbnailUrl: String?,
    val width: Int,
    val height: Int,
)

/** The X GIFs found for a Post: its own, and the Quoted GIFs of the post it quotes. */
data class PostGifs(
    val postId: String,
    val gifs: List<XGif>,
    val quotedGifs: List<XGif>,
) {
    val isEmpty get() = gifs.isEmpty() && quotedGifs.isEmpty()
}

sealed class LookupException(message: String) : Exception(message) {
    class NotFound : LookupException("推文不存在、已删除或不是公开推文")
    class Unavailable(detail: String) : LookupException("无法获取推文：$detail")
}

fun interface PostLookup {
    suspend fun lookup(postId: String): PostGifs
}
