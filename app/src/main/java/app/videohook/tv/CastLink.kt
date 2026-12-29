package app.videohook.tv

import android.annotation.SuppressLint
import android.util.Log
import java.io.IOException
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What the TV should play. The address has to be one that it can reach. */
data class CastItem(
    val address: String, val type: String, val title: String, val author: String = "", val picture: String? = null, val live: Boolean = false,
    /** Subtitles in the form of the web. */
    val words: String? = null,
)

/** What the TV says about itself. */
data class CastState(
    val state: Playing = Playing.IDLE,
    val positionMs: Long = 0,
    val durationMs: Long? = null,
    /** Between 0 and 1. */
    val volume: Float? = null,
    /** Which of the items that were sent it talks about. */
    val item: Int = 0,
) {
    enum class Playing { IDLE, LOADING, PLAYING, PAUSED, ENDED, FAILED }
}

/**
 * Talks to one Chromecast, or to a TV with one inside. It is asked to open the plain player that
 * every one of them has, and gets addresses from this phone.
 */
class CastLink(
    private val host: String, private val port: Int, private val scope: CoroutineScope,
    private val onState: (CastState) -> Unit,
    /** The TV was turned off, somebody else took over, or the network is gone. */
    private val onEnd: () -> Unit,
) {
    private val outbox = Channel<CastMessage>(Channel.UNLIMITED)
    private val requests = AtomicInteger()
    private var socket: SSLSocket? = null
    private val jobs = mutableListOf<Job>()

    // Everything below only changes on the scope's own thread.
    private var state = CastState()
    private var sessionId: String? = null
    private var player: String? = null
    private var playing: Int? = null
    private var waiting: Pair<CastItem, Long>? = null
    private var begin = true
    private var loading = -1
    private var ended = false

    fun connect() {
        jobs += scope.launch(Dispatchers.IO) {
            try {
                val open = (trusting().socketFactory.createSocket() as SSLSocket).also { socket = it }
                open.connect(InetSocketAddress(host, port), CONNECT_MS)
                open.soTimeout = SILENCE_MS
                open.startHandshake()
                jobs += scope.launch(Dispatchers.IO) { write(open) }
                scope.launch {
                    send(CONNECTION, """{"type":"CONNECT"}""")
                    send(RECEIVER, """{"type":"LAUNCH","appId":"$PLAYER_APP","requestId":${requests.incrementAndGet()}}""")
                    while (true) {
                        delay(PING_MS)
                        send(HEARTBEAT, """{"type":"PING"}""")
                    }
                }.let(jobs::add)
                val input = open.inputStream.buffered()
                while (true) {
                    val message = CastWire.read(input)
                    scope.launch { hear(message) }
                }
            } catch (e: IOException) {
                if (!ended) Log.w(TAG, "No connection to the TV", e)
                scope.launch { end() }
            }
        }
    }

    private suspend fun write(open: SSLSocket) {
        try {
            for (message in outbox) CastWire.write(message, open.outputStream)
        } catch (e: IOException) {
            Log.w(TAG, "The TV doesn't listen", e)
            scope.launch { end() }
        }
    }

    private fun send(about: String, text: String, to: String = PLATFORM) {
        outbox.trySend(CastMessage(ME, to, about, text))
    }

    private fun send(about: String, to: String = PLATFORM, content: JSONObject.() -> Unit): Int {
        val id = requests.incrementAndGet()
        send(about, JSONObject().put("requestId", id).apply(content).toString(), to)
        return id
    }

    private fun hear(message: CastMessage) {
        if (ended) return
        val json = try {
            JSONObject(message.text)
        } catch (_: JSONException) {
            return
        }
        when (json.optString("type")) {
            "PING" -> send(HEARTBEAT, """{"type":"PONG"}""", message.from)
            "RECEIVER_STATUS" -> json.optJSONObject("status")?.let(::hearTv)
            "MEDIA_STATUS" -> json.optJSONArray("status")?.optJSONObject(0)?.let { hearPlayer(it) }
            "LOAD_FAILED", "LOAD_CANCELLED", "INVALID_REQUEST", "INVALID_PLAYER_STATE" ->
                // Another item may have been sent already.
                if (json.optInt("requestId") == loading) change(state.copy(state = CastState.Playing.FAILED))

            "LAUNCH_ERROR" -> end()
            // The player there was closed, for example from another phone.
            "CLOSE" -> if (message.from == player || message.from == PLATFORM) end()
        }
    }

    private fun hearTv(status: JSONObject) {
        status.optJSONObject("volume")?.optDouble("level")?.takeIf { !it.isNaN() }?.let { change(state.copy(volume = it.toFloat())) }
        val apps = status.optJSONArray("applications")
        val app = (0 until (apps?.length() ?: 0)).map { apps!!.getJSONObject(it) }.firstOrNull { it.optString("appId") == PLAYER_APP }
        if (app == null) {
            // It comes up only after the launch, but after that nothing else may be there.
            if (player != null) end()
            return
        }
        val transport = app.optString("transportId")
        if (transport == player || transport.isEmpty()) return
        player = transport
        sessionId = app.optString("sessionId")
        send(CONNECTION, """{"type":"CONNECT"}""", transport)
        waiting?.let { (item, position) -> load(item, position, state.item, begin) }
    }

    private fun hearPlayer(status: JSONObject) {
        // What it still says about the one before comes late, and not always with its address.
        val id = status.optInt("mediaSessionId")
        val address = status.optJSONObject("media")?.optString("contentId")
        if (if (address == null) id != playing else address != waiting?.first?.address) return
        playing = id
        val duration = status.optJSONObject("media")?.optDouble("duration")?.takeIf { it > 0 }?.let { (it * 1000).toLong() }
        val now = when (status.optString("playerState")) {
            "PLAYING" -> CastState.Playing.PLAYING
            "PAUSED" -> CastState.Playing.PAUSED
            "BUFFERING", "LOADING" -> CastState.Playing.LOADING
            else -> when (status.optString("idleReason")) {
                "FINISHED" -> CastState.Playing.ENDED
                "ERROR" -> CastState.Playing.FAILED
                // Stopped to make place for the next one.
                else -> return
            }
        }
        val position = status.optDouble("currentTime").takeIf { !it.isNaN() }?.let { (it * 1000).toLong() } ?: state.positionMs
        change(state.copy(state = now, positionMs = position, durationMs = duration ?: state.durationMs))
    }

    private fun change(new: CastState) {
        state = new
        onState(new)
    }

    /** Plays [item] from there on. [number] comes back with everything that the TV says about it. */
    fun load(item: CastItem, positionMs: Long, number: Int, start: Boolean = true) {
        begin = start
        waiting = item to positionMs
        playing = null
        change(CastState(CastState.Playing.LOADING, positionMs, volume = state.volume, item = number))
        val to = player ?: return
        val media = JSONObject().put("contentId", item.address).put("contentType", item.type).put("streamType", if (item.live) "LIVE" else "BUFFERED")
            .put("metadata", JSONObject().put("metadataType", 0).put("title", item.title).put("subtitle", item.author)
                .putOpt("images", item.picture?.let { JSONArray().put(JSONObject().put("url", it)) }))
        if (item.words != null) {
            media.put("tracks", JSONArray().put(JSONObject().put("trackId", 1).put("type", "TEXT").put("subtype", "SUBTITLES").put("name", item.title)
                .put("language", "und").put("trackContentId", item.words).put("trackContentType", "text/vtt")))
        }
        loading = send(MEDIA, to) {
            put("type", "LOAD").put("autoplay", begin).put("media", media)
            if (!item.live) put("currentTime", positionMs / 1000.0)
            if (item.words != null) put("activeTrackIds", JSONArray().put(1))
        }
    }

    fun play() = ask("PLAY")
    fun pause() = ask("PAUSE")
    fun seek(positionMs: Long) = ask("SEEK") { put("currentTime", positionMs / 1000.0) }

    /** The TV doesn't tell by itself where it is. */
    fun askAgain() = ask("GET_STATUS")

    fun volume(level: Float) {
        send(RECEIVER) { put("type", "SET_VOLUME").put("volume", JSONObject().put("level", level.coerceIn(0f, 1f).toDouble())) }
    }

    private fun ask(type: String, more: JSONObject.() -> Unit = {}) {
        val to = player ?: return
        val id = playing ?: return
        send(MEDIA, to) { put("type", type).put("mediaSessionId", id).apply(more) }
    }

    /** Lets the TV show what it did before. */
    fun close() {
        if (ended) return
        sessionId?.let { id -> send(RECEIVER) { put("type", "STOP").put("sessionId", id) } }
        send(CONNECTION, """{"type":"CLOSE"}""")
        ended = true
        outbox.close()
        val open = socket
        val all = jobs.toList()
        // The last messages still have to get there.
        scope.launch(Dispatchers.IO) {
            delay(500)
            all.forEach { it.cancel() }
            shut(open)
        }
    }

    private fun end() {
        if (ended) return
        ended = true
        outbox.close()
        jobs.forEach { it.cancel() }
        val open = socket
        scope.launch(Dispatchers.IO) { shut(open) }
        onEnd()
    }

    private fun shut(open: SSLSocket?) = try {
        open?.close()
    } catch (e: IOException) {
        Log.w(TAG, "Not closed", e)
    }

    /**
     * Each of these devices makes a certificate for itself, which nobody else knows, so there is
     * nothing to compare it with. Only addresses of what is played go through here, and they work
     * for nothing else.
     */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private fun trusting(): SSLContext = SSLContext.getInstance("TLS").apply {
        val anyone = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        init(null, arrayOf(anyone), SecureRandom())
    }

    private companion object {
        const val TAG = "CastLink"

        /** The plain player that Google keeps for everybody. */
        const val PLAYER_APP = "CC1AD845"
        const val ME = "sender-0"
        const val PLATFORM = "receiver-0"
        const val CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
        const val HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
        const val RECEIVER = "urn:x-cast:com.google.cast.receiver"
        const val MEDIA = "urn:x-cast:com.google.cast.media"
        const val CONNECT_MS = 5_000
        const val PING_MS = 5_000L

        /** It answers every [PING_MS], so this means that it is gone. */
        const val SILENCE_MS = 16_000
    }
}
