package io.github.xgifsaver

import io.github.xgifsaver.lookup.httpGet
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

data class Release(val version: String, val url: String)

object UpdateChecker {
    /** The latest GitHub release if it is newer than [current], else null. Network errors return null. */
    suspend fun newerRelease(repo: String, current: String): Release? = runCatching {
        val (code, body) = httpGet("https://api.github.com/repos/$repo/releases/latest")
        if (code != 200) return null
        val obj = Json.parseToJsonElement(body) as JsonObject
        val tag = obj["tag_name"]!!.jsonPrimitive.content
        val url = obj["html_url"]!!.jsonPrimitive.content
        Release(tag.removePrefix("v"), url).takeIf { isNewer(it.version, current) }
    }.getOrNull()

    internal fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
