package io.github.xgifsaver.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.xgifsaver.BuildConfig
import io.github.xgifsaver.Release
import io.github.xgifsaver.UpdateChecker
import io.github.xgifsaver.XGifSaverApp
import io.github.xgifsaver.lookup.PostGifs
import io.github.xgifsaver.lookup.PostUrl
import io.github.xgifsaver.lookup.XGif
import io.github.xgifsaver.save.SaveService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LookupState {
    data object Idle : LookupState
    data object Loading : LookupState
    data class Found(val post: PostGifs, val selected: Set<XGif>) : LookupState
    data class Error(val message: String) : LookupState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as XGifSaverApp
    val settings = app.settings
    val history = app.history
    val jobs = app.saveQueue.jobs

    private val _input = MutableStateFlow("")
    val input = _input.asStateFlow()
    private val _lookup = MutableStateFlow<LookupState>(LookupState.Idle)
    val lookup = _lookup.asStateFlow()
    private val _release = MutableStateFlow<Release?>(null)
    val release = _release.asStateFlow()

    private var lookupJob: Job? = null
    private var lastClipboardPostId: String? = null

    init {
        if (settings.updateCheck.value) viewModelScope.launch {
            _release.value = UpdateChecker.newerRelease(BuildConfig.GITHUB_REPO, BuildConfig.VERSION_NAME)
        }
    }

    fun setInput(text: String) {
        _input.value = text
    }

    /** Clipboard text seen when the app gains focus. Each post is only picked up once. */
    fun onClipboard(text: String?) {
        val id = text?.let(PostUrl::findPostId) ?: return
        if (id == lastClipboardPostId) return
        lastClipboardPostId = id
        submit(text)
    }

    /** Text from the share menu or the input box. */
    fun submit(text: String = _input.value) {
        _input.value = text
        val id = PostUrl.findPostId(text)
        if (id == null) {
            _lookup.value = LookupState.Error("没有找到 X 推文链接")
            return
        }
        lastClipboardPostId = id
        lookupJob?.cancel()
        _lookup.value = LookupState.Loading
        lookupJob = viewModelScope.launch {
            _lookup.value = try {
                val post = app.lookup.lookup(id)
                if (post.isEmpty) LookupState.Error("这条推文没有 GIF")
                else LookupState.Found(post, post.gifs.toSet())
            } catch (e: Exception) {
                LookupState.Error(e.message ?: "查询失败")
            }
        }
    }

    fun toggle(gif: XGif) = _lookup.update { s ->
        if (s !is LookupState.Found) s
        else s.copy(selected = if (gif in s.selected) s.selected - gif else s.selected + gif)
    }

    fun saveSelected() {
        val s = _lookup.value as? LookupState.Found ?: return
        val ordered = (s.post.gifs + s.post.quotedGifs).filter { it in s.selected }
        if (ordered.isEmpty()) return
        app.saveQueue.enqueue(ordered)
        SaveService.start(app)
        _lookup.value = LookupState.Idle
        _input.value = ""
    }

    fun cancelJob(id: Long) = app.saveQueue.cancel(id)
    fun clearFinishedJobs() = app.saveQueue.clearFinished()
}
