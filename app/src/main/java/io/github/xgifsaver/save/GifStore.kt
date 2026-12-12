package io.github.xgifsaver.save

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import io.github.xgifsaver.lookup.XGif
import java.io.File
import java.io.IOException

/** Puts Saved GIFs in the gallery under Pictures/X-GIFsaver/. */
class GifStore(private val context: Context) {
    companion object {
        const val FOLDER = "X-GIFsaver"
        fun fileName(gif: XGif) = "${gif.author.filter { it.isLetterOrDigit() || it == '_' }}_${gif.postId}_${gif.index}.gif"
    }

    fun publish(gif: XGif, file: File): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName(gif))
            put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法在相册中创建文件")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}
