package io.github.xgifsaver.save

import io.github.xgifsaver.encode.GifMaker
import io.github.xgifsaver.lookup.XGif
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

sealed interface JobState {
    data object Queued : JobState
    data class Running(val progress: Float) : JobState
    data class Done(val uri: String) : JobState
    data class Failed(val message: String) : JobState
    data object Cancelled : JobState
}

data class SaveJob(val id: Long, val gif: XGif, val state: JobState)

/** The X GIFs waiting to become Saved GIFs, processed one at a time. */
class SaveQueue(
    private val maker: GifMaker,
    private val publish: (XGif, java.io.File) -> String,
    private val history: History,
) {
    private val ids = AtomicLong()
    private val _jobs = MutableStateFlow<List<SaveJob>>(emptyList())
    val jobs: StateFlow<List<SaveJob>> = _jobs.asStateFlow()
    private val running = mutableMapOf<Long, Job>()

    fun enqueue(gifs: List<XGif>) {
        _jobs.update { it + gifs.map { g -> SaveJob(ids.incrementAndGet(), g, JobState.Queued) } }
    }

    fun cancel(id: Long) {
        synchronized(running) { running[id]?.cancel() }
        set(id) { if (it == JobState.Queued) JobState.Cancelled else it }
    }

    fun clearFinished() = _jobs.update { list -> list.filter { it.state == JobState.Queued || it.state is JobState.Running } }

    val hasPending get() = _jobs.value.any { it.state == JobState.Queued }

    /** Runs queued jobs until none remain. [onUpdate] gets the running job after every progress change. */
    suspend fun runPending(onUpdate: (SaveJob) -> Unit) {
        while (true) {
            val job = _jobs.value.firstOrNull { it.state == JobState.Queued } ?: return
            runOne(job, onUpdate)
        }
    }

    private suspend fun runOne(job: SaveJob, onUpdate: (SaveJob) -> Unit) {
        fun report(state: JobState) {
            set(job.id) { state }
            onUpdate(job.copy(state = state))
        }
        report(JobState.Running(0f))
        val result = try {
            withContext(Dispatchers.Default) {
                val ctx = coroutineContext
                synchronized(running) { running[job.id] = ctx.job }
                var last = -1
                val file = maker.make(job.gif, { p ->
                    val pct = (p * 100).toInt()
                    if (pct != last) {
                        last = pct
                        report(JobState.Running(p))
                    }
                }, { ctx.ensureActive() })
                try {
                    val uri = publish(job.gif, file)
                    history.add(job.gif, uri)
                    JobState.Done(uri)
                } finally {
                    file.delete()
                }
            }
        } catch (e: CancellationException) {
            JobState.Cancelled
        } catch (e: Throwable) {
            JobState.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            synchronized(running) { running.remove(job.id) }
        }
        report(result)
    }

    private fun set(id: Long, transform: (JobState) -> JobState) =
        _jobs.update { list -> list.map { if (it.id == id) it.copy(state = transform(it.state)) else it } }
}
