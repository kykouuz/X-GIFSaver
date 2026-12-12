package io.github.xgifsaver.encode

import io.github.xgifsaver.lookup.XGif
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Builds a Saved GIF at Full Fidelity from one X GIF's Source MP4. */
class GifMaker(private val workDir: File) {
    /**
     * @param onProgress called with 0..1
     * @param checkCancelled throws to stop
     * @return the finished GIF in [workDir]; the caller moves or deletes it.
     */
    fun make(gif: XGif, onProgress: (Float) -> Unit, checkCancelled: () -> Unit): File {
        workDir.mkdirs()
        val base = "${gif.postId}_${gif.index}"
        val mp4 = File(workDir, "$base.mp4")
        val out = File(workDir, "$base.gif")
        try {
            download(gif.mp4Url, mp4, checkCancelled) { onProgress(it * 0.1f) }
            encode(mp4, out, checkCancelled) { onProgress(0.1f + 0.85f * it) }
            onProgress(1f)
            return out
        } catch (e: Throwable) {
            out.delete()
            throw e
        } finally {
            mp4.delete()
        }
    }

    /** Rebuilds [mp4] as a GIF at [out]. [onProgress] gets 0..1 as frames are encoded. */
    fun encode(mp4: File, out: File, checkCancelled: () -> Unit = {}, onProgress: (Float) -> Unit = {}) {
        Mp4Frames(mp4).use { frames ->
            val plan = FramePlan.plan(frames.ptsUs, frames.endUs)
            val slot = plan.withIndex().associate { (k, f) -> f.sourceIndex to k }
            GifskiEncoder(out).use { encoder ->
                var fed = 0
                frames.decode(slot.keys, checkCancelled) { src, w, h, rgba ->
                    val k = slot.getValue(src)
                    encoder.addFrame(k, rgba, w, h, FramePlan.encoderPtsSeconds(plan, plan[k]))
                    fed++
                    onProgress(fed.toFloat() / plan.size)
                }
                if (fed != plan.size) throw IOException("解码器只输出了 $fed/${plan.size} 帧")
                encoder.finish()
            }
        }
    }

    private fun download(url: String, to: File, checkCancelled: () -> Unit, onProgress: (Float) -> Unit) {
        if (!URL(url).host.endsWith("twimg.com")) throw IOException("拒绝下载非 X 域名的文件：$url")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "X-GIFsaver (Android)")
            if (conn.responseCode !in 200..299) throw IOException("下载 MP4 失败：HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                to.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        checkCancelled()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        read += n
                        if (total > 0) onProgress(read.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }
}
