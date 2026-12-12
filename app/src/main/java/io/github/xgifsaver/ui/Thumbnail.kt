package io.github.xgifsaver.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

private val cache = LruCache<String, Bitmap>(32)

@Composable
fun Thumbnail(url: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState(url?.let(cache::get), url) {
        if (url == null || value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val small = if ("pbs.twimg.com" in url) "$url?name=small" else url
                URL(small).openStream().use(BitmapFactory::decodeStream)
            }.getOrNull()
        }?.also { cache.put(url, it) }
    }
    val b = bitmap
    if (b == null) Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    else Image(b.asImageBitmap(), contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
}
