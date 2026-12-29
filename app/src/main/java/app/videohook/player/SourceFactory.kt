package app.videohook.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.CompositeMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.TimelineWithUpdatedMediaItem
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import app.videohook.engine.Failure
import app.videohook.engine.StreamPart
import app.videohook.engine.Streams
import app.videohook.lan.Lan
import app.videohook.lan.LanDataSource
import com.yausername.youtubedl_android.YoutubeDLException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.launch

/** Why a page can't be streamed. The message is the name of the [Failure], which is all that reaches the screen. */
class StreamException(message: String) : IOException(message)

/** Opens saved files directly, and finds the real addresses of a page only when its turn comes. */
@OptIn(UnstableApi::class)
class SourceFactory(context: Context, private val streams: Streams, lan: Lan) : MediaSource.Factory {
    private val files = DefaultMediaSourceFactory(context)
    private val shared = DefaultMediaSourceFactory(DataSource.Factory { LanDataSource(lan) })

    override fun createMediaSource(item: MediaItem): MediaSource =
        Track.page(item)?.let { PageSource(item, it, streams) }
            ?: (if (item.localConfiguration?.uri?.scheme == Lan.SCHEME) shared else files).createMediaSource(item)

    override fun getSupportedTypes(): IntArray = files.supportedTypes

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory = this

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory {
        files.setLoadErrorHandlingPolicy(policy)
        return this
    }
}

@OptIn(UnstableApi::class)
private class PageSource(
    private val item: MediaItem,
    private val page: String,
    private val streams: Streams,
) : CompositeMediaSource<Unit>() {
    private var search: Job? = null
    private var source: MediaSource? = null
    private var problem: IOException? = null

    // Gets the real title and picture once the page was looked at.
    private var shown = item

    override fun getMediaItem(): MediaItem = item

    override fun prepareSourceInternal(listener: TransferListener?) {
        super.prepareSourceInternal(listener)
        // The player only ever touches a source from the thread it prepares it on.
        val scope = CoroutineScope(Handler(Looper.myLooper()!!).asCoroutineDispatcher())
        search = scope.launch {
            try {
                val info = streams.find(page)
                val links = info.stream ?: throw StreamException(Failure.UNSUPPORTED.name)
                shown = item.buildUpon().setMediaMetadata(Track.of(info).metadata()).build()
                val main = open(links.main)
                val found = links.sound?.let { MergingMediaSource(true, true, main, open(it)) } ?: main
                source = found
                prepareChildSource(Unit, found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PageSource", "Cannot stream $page", e)
                problem = when (e) {
                    is StreamException -> e
                    is YoutubeDLException -> StreamException(Failure.of(e.message).name)
                    else -> StreamException(Failure.UNKNOWN.name)
                }
            }
        }
    }

    private fun open(part: StreamPart): MediaSource {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(part.headers)
        val uri = part.url.toUri()
        val pieces = uri.host.orEmpty().endsWith(".googlevideo.com")
        val data = if (pieces) DataSource.Factory { PiecesDataSource(http.createDataSource()) } else http
        val factory = if (part.hls) HlsMediaSource.Factory(http) else ProgressiveMediaSource.Factory(data)
        return factory.createMediaSource(MediaItem.fromUri(uri))
    }

    override fun maybeThrowSourceInfoRefreshError() {
        problem?.let { throw it }
        super.maybeThrowSourceInfoRefreshError()
    }

    // The addresses stay in here. Everyone else sees the item with its title and page.
    override fun onChildSourceInfoRefreshed(id: Unit, mediaSource: MediaSource, timeline: Timeline) =
        refreshSourceInfo(TimelineWithUpdatedMediaItem.create(timeline, shown))

    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        source!!.createPeriod(id, allocator, startPositionUs)

    override fun releasePeriod(mediaPeriod: MediaPeriod) {
        source?.releasePeriod(mediaPeriod)
    }

    override fun releaseSourceInternal() {
        search?.cancel()
        super.releaseSourceInternal()
        source = null
        problem = null
    }
}
