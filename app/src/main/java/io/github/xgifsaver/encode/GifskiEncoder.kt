package io.github.xgifsaver.encode

import java.io.Closeable
import java.io.File
import java.io.IOException

/** Writes a Saved GIF with gifski at full quality, looping forever, at the frames' own size. */
class GifskiEncoder(output: File) : Closeable {
    companion object {
        /** False when the APK was built without the native library (see native/README.md). */
        val isAvailable: Boolean by lazy { runCatching { System.loadLibrary("gifski_jni") }.isSuccess }

        @JvmStatic private external fun nativeNew(path: String): Long
        @JvmStatic private external fun nativeAddFrame(handle: Long, index: Int, rgba: ByteArray, width: Int, height: Int, ptsSeconds: Double)
        @JvmStatic private external fun nativeFinish(handle: Long)
        @JvmStatic private external fun nativeAbort(handle: Long)
    }

    private var handle: Long

    init {
        if (!isAvailable) throw IOException("缺少 gifski 原生库，请按 native/README.md 构建")
        handle = nativeNew(output.absolutePath)
    }

    fun addFrame(index: Int, rgba: ByteArray, width: Int, height: Int, ptsSeconds: Double) {
        check(handle != 0L) { "encoder closed" }
        nativeAddFrame(handle, index, rgba, width, height, ptsSeconds)
    }

    /** Waits until the file is completely written. Throws IOException if gifski failed. */
    fun finish() {
        check(handle != 0L) { "encoder closed" }
        val h = handle
        handle = 0
        nativeFinish(h)
    }

    /** Stops without finishing; the output file is incomplete. */
    override fun close() {
        if (handle != 0L) {
            nativeAbort(handle)
            handle = 0
        }
    }
}
