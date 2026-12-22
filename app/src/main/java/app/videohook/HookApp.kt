package app.videohook

import android.app.Application
import android.util.Log
import androidx.core.content.edit
import app.videohook.data.DownloadItem
import app.videohook.data.DownloadStore
import app.videohook.data.Status
import app.videohook.engine.DownloadEngine
import app.videohook.engine.Format
import app.videohook.update.AppUpdater
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HookApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var store: DownloadStore
        private set
    lateinit var engine: DownloadEngine
        private set
    lateinit var updater: AppUpdater
        private set
    private var updateDownload: Job? = null

    private val prefs by lazy { getSharedPreferences("choices", MODE_PRIVATE) }

    /** The quality picked last, offered first next time. */
    var lastFormat: Format
        get() = Format.parse(prefs.getString(LAST_FORMAT, null))
        set(value) = prefs.edit { putString(LAST_FORMAT, value.name) }

    override fun onCreate() {
        super.onCreate()
        store = DownloadStore(File(filesDir, "downloads.json"), scope)
        engine = DownloadEngine(this)
        updater = AppUpdater(this)
        Notifications.createChannels(this)
    }

    /** Gets the engine ready ahead of the first download. Failures show up again when downloading. */
    fun warmUp() {
        scope.launch {
            try {
                engine.prepare()
            } catch (e: Exception) {
                Log.e("HookApp", "Could not prepare the engine", e)
            }
        }
    }

    fun updateEngine() {
        scope.launch {
            try {
                engine.updateNow()
            } catch (e: Exception) {
                Log.e("HookApp", "Could not update the engine", e)
            }
        }
    }

    fun checkForAppUpdate(always: Boolean) {
        scope.launch { if (always) updater.check() else updater.checkOnOpen() }
    }

    fun useUpdateToken(token: String) {
        updater.setToken(token)
        checkForAppUpdate(always = true)
    }

    fun downloadAppUpdate() {
        if (updateDownload?.isActive != true) updateDownload = scope.launch { updater.download() }
    }

    fun stopAppUpdate() {
        updateDownload?.cancel()
    }

    fun download(url: String, format: Format) {
        store.add(DownloadItem(id = UUID.randomUUID().toString(), url = url, format = format))
        DownloadService.start(this)
    }

    fun retry(id: String) {
        store.change(id) {
            DownloadItem(id = it.id, url = it.url, format = it.format, title = it.title)
        }
        DownloadService.start(this)
    }

    fun cancel(id: String) {
        store.change(id) { if (it.isActive) it.copy(status = Status.CANCELED) else it }
        scope.launch(Dispatchers.IO) { engine.cancel(id) }
    }

    private companion object {
        const val LAST_FORMAT = "format"
    }
}
