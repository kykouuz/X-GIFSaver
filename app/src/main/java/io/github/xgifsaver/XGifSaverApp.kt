package io.github.xgifsaver

import android.app.Application
import io.github.xgifsaver.encode.GifMaker
import io.github.xgifsaver.lookup.FallbackLookup
import io.github.xgifsaver.lookup.FxTwitterLookup
import io.github.xgifsaver.lookup.PostLookup
import io.github.xgifsaver.lookup.SyndicationLookup
import io.github.xgifsaver.save.GifStore
import io.github.xgifsaver.save.History
import io.github.xgifsaver.save.SaveQueue
import java.io.File

class XGifSaverApp : Application() {
    lateinit var settings: Settings
    lateinit var history: History
    lateinit var lookup: PostLookup
    lateinit var saveQueue: SaveQueue

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        history = History(File(filesDir, "history.json"))
        lookup = FallbackLookup(SyndicationLookup(), FxTwitterLookup()) { settings.fxTwitterFallback.value }
        val store = GifStore(this)
        saveQueue = SaveQueue(GifMaker(File(cacheDir, "work")), { gif, file -> store.publish(gif, file).toString() }, history)
    }
}
