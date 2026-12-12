package io.github.xgifsaver.lookup

object PostUrl {
    private val pattern = Regex(
        """https?://(?:[\w-]+\.)?(?:x|twitter|fxtwitter|vxtwitter|fixupx|fixvx)\.com/(?:[\w]+/status(?:es)?|i/(?:web/)?status)/(\d{2,20})""",
        RegexOption.IGNORE_CASE,
    )

    /** The ID of the first post link found in [text], or null. */
    fun findPostId(text: String): String? = pattern.find(text)?.groupValues?.get(1)
}
