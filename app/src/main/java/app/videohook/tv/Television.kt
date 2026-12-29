package app.videohook.tv

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.util.Log
import app.videohook.engine.Cue
import app.videohook.player.Track
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A Chromecast, or a TV with one inside. */
data class Tv(val name: String, val host: String, val port: Int = 8009)

/** What the screens show about TVs. */
data class TvView(val looking: Boolean = false, val found: List<Tv> = emptyList(), /** The one that plays, or is about to. */ val on: Tv? = null)

/** Finds TVs in the same network, and stays connected to one of them. */
class Television(
    private val context: Context, private val scope: CoroutineScope, private val files: (TvServer) -> TvFiles,
    /** The subtitles that are on right now. */
    private val words: (Track) -> List<Cue>,
) {
    private val _view = MutableStateFlow(TvView())
    val view: StateFlow<TvView> = _view.asStateFlow()
    private val _state = MutableStateFlow(CastState())

    /** What the chosen TV says. */
    val state: StateFlow<CastState> = _state.asStateFlow()

    private var link: CastLink? = null
    private var server: TvServer? = null
    private var maker: TvFiles? = null
    private var search: Search? = null
    private var loading: Job? = null
    private var number = 0
    private val locks by lazy { Locks(context) }

    fun look() {
        if (search != null) return
        search = Search().also { it.start() }
        _view.update { it.copy(looking = true, found = emptyList()) }
    }

    fun stopLooking() {
        search?.stop()
        search = null
        _view.update { it.copy(looking = false) }
    }

    fun choose(tv: Tv) {
        if (_view.value.on == tv) return
        leave()
        val new = TvServer()
        server = new
        maker = files(new)
        _state.value = CastState(CastState.Playing.LOADING)
        link = CastLink(tv.host, tv.port, scope, onState = { _state.value = it }, onEnd = ::gone).also { it.connect() }
        locks.hold()
        _view.update { it.copy(on = tv) }
    }

    /** Goes on here instead. */
    fun leave() {
        link?.close()
        gone()
    }

    private fun gone() {
        loading?.cancel()
        link = null
        maker = null
        server?.let { old -> scope.launch(Dispatchers.IO) { old.stop() } }
        server = null
        locks.release()
        _view.update { it.copy(on = null) }
    }

    /** Plays [track] there. [ready] is asked at the last moment whether it should start right away. */
    fun play(track: Track, positionMs: Long, ready: () -> Boolean) {
        val tv = _view.value.on ?: return
        val now = ++number
        _state.update { CastState(CastState.Playing.LOADING, positionMs, volume = it.volume, item = now) }
        loading?.cancel()
        loading = scope.launch {
            try {
                val base = withContext(Dispatchers.IO) {
                    val own = TvServer.ownAddress(tv.host) ?: throw IOException("No way to the TV")
                    "http://${if (':' in own) "[${own.substringBefore('%')}]" else own}:${server?.start() ?: throw IOException("Gone")}"
                }
                val item = maker?.item(track, base, words(track)) ?: return@launch
                link?.load(item, positionMs, now, ready())
            } catch (e: IOException) {
                Log.w(TAG, "Nothing for the TV", e)
                _state.update { it.copy(state = CastState.Playing.FAILED) }
            } catch (e: com.yausername.youtubedl_android.YoutubeDLException) {
                Log.w(TAG, "No stream for the TV", e)
                _state.update { it.copy(state = CastState.Playing.FAILED) }
            }
        }
    }

    fun resume() = link?.play()
    fun pause() = link?.pause()
    fun seek(positionMs: Long) {
        _state.update { it.copy(positionMs = positionMs) }
        link?.seek(positionMs)
    }

    fun askAgain() = link?.askAgain()

    fun volume(level: Float) {
        // The TV answers a moment later, and the next press must not start from the old one.
        _state.update { it.copy(volume = level.coerceIn(0f, 1f)) }
        link?.volume(level)
    }

    /** Keeps the phone awake enough to hand out files with its screen off. */
    private class Locks(context: Context) {
        private val power = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "videohook:tv").apply { setReferenceCounted(false) }

        @Suppress("DEPRECATION")
        private val wifi = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "videohook:tv")
            .apply { setReferenceCounted(false) }

        fun hold() {
            power.acquire(LONGEST_MS)
            wifi.acquire()
        }

        fun release() {
            if (power.isHeld) power.release()
            if (wifi.isHeld) wifi.release()
        }
    }

    /** Listens for the names that such TVs call out. */
    private inner class Search : NsdManager.DiscoveryListener {
        private val nsd = context.getSystemService(NsdManager::class.java)

        // Older versions of Android can only ask about one at a time.
        private val waiting = ArrayDeque<NsdServiceInfo>()
        private var asking = false
        private var over = false

        fun start() = nsd.discoverServices("_googlecast._tcp", NsdManager.PROTOCOL_DNS_SD, this)

        fun stop() {
            over = true
            try {
                nsd.stopServiceDiscovery(this)
            } catch (_: IllegalArgumentException) {
                // It never began.
            }
        }

        override fun onServiceFound(info: NsdServiceInfo) = onMain {
            waiting += info
            next()
        }

        override fun onServiceLost(info: NsdServiceInfo) = Unit
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        override fun onStartDiscoveryFailed(type: String, error: Int) = onMain { _view.update { it.copy(looking = false) } }

        private fun onMain(action: () -> Unit) {
            scope.launch { if (!over) action() }
        }

        private fun next() {
            if (asking) return
            val info = waiting.removeFirstOrNull() ?: return
            asking = true
            @Suppress("DEPRECATION")
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) = done(null)
                override fun onServiceResolved(info: NsdServiceInfo) = done(info)

                private fun done(info: NsdServiceInfo?) = onMain {
                    asking = false
                    @Suppress("DEPRECATION")
                    info?.host?.hostAddress?.let { host ->
                        val name = info.attributes["fn"]?.decodeToString()?.ifBlank { null } ?: info.serviceName
                        _view.update { view -> view.copy(found = (view.found.filter { it.host != host } + Tv(name, host, info.port)).sortedBy { it.name }) }
                    }
                    next()
                }
            })
        }
    }

    private companion object {
        const val TAG = "Television"
        const val LONGEST_MS = 6 * 3_600_000L
    }
}
