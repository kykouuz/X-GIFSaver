package io.github.xgifsaver.save

import io.github.xgifsaver.lookup.XGif
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class HistoryEntry(
    val postId: String,
    val index: Int,
    val author: String,
    val uri: String,
    val savedAtMillis: Long,
)

/** Saved GIFs this device has produced, newest first, kept in a local JSON file. */
class History(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<HistoryEntry>> = _entries.asStateFlow()

    fun contains(gif: XGif) = _entries.value.any { it.postId == gif.postId && it.index == gif.index }

    @Synchronized
    fun add(gif: XGif, uri: String, now: Long = System.currentTimeMillis()) {
        _entries.update { old ->
            listOf(HistoryEntry(gif.postId, gif.index, gif.author, uri, now)) +
                old.filterNot { it.postId == gif.postId && it.index == gif.index }
        }
        persist()
    }

    @Synchronized
    fun remove(entry: HistoryEntry) {
        _entries.update { it - entry }
        persist()
    }

    private fun persist() {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(json.encodeToString(_entries.value))
        tmp.renameTo(file)
    }

    private fun load(): List<HistoryEntry> =
        runCatching { json.decodeFromString<List<HistoryEntry>>(file.readText()) }.getOrDefault(emptyList())
}
