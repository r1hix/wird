package app.wird.android

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.wird.shared.audio.AyahAudioTrack
import app.wird.shared.audio.LoopMode
import app.wird.shared.audio.PlaybackSpeed
import app.wird.shared.audio.QuranAudioViewModel
import app.wird.shared.audio.Reciter
import app.wird.shared.quran.Surah
import com.google.common.util.concurrent.ListenableFuture
import java.io.File

/**
 * Thin Android bridge between [QuranAudioViewModel] (state/URLs/Okio cache) and
 * the background [WirdAudioService] Media3 session.
 */
class AudioController(
    context: Context,
    val viewModel: QuranAudioViewModel,
) {
    private val appContext = context.applicationContext
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingPlay: Pair<List<AyahAudioTrack>, Int>? = null
    private var lastSurah: Surah? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                viewModel.onStopped()
            } else {
                syncState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncState()
        }

        override fun onPlayerError(error: PlaybackException) {
            viewModel.reportError("Unable to stream audio. Check your connection.")
        }
    }

    init {
        val token = SessionToken(appContext, ComponentName(appContext, WirdAudioService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.getOrNull()?.let { ready ->
                    controller = ready
                    ready.addListener(listener)
                    applyAudioSettings(ready)
                    pendingPlay?.let { (tracks, startAyah) ->
                        pendingPlay = null
                        enqueueAndPlay(ready, tracks, startAyah)
                    } ?: syncState()
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun playSurah(surah: Surah, startAyahNumber: Int) {
        lastSurah = surah
        val tracks = viewModel.preparePlayback(surah, startAyahNumber)
        val ready = controller
        if (ready == null) {
            pendingPlay = tracks to startAyahNumber
        } else {
            enqueueAndPlay(ready, tracks, startAyahNumber)
        }
    }

    fun togglePlayPause() {
        val ready = controller ?: return
        if (ready.isPlaying) {
            ready.pause()
        } else if (ready.mediaItemCount > 0) {
            if (ready.playbackState == Player.STATE_ENDED) {
                ready.seekTo(0, 0L)
            }
            ready.prepare()
            ready.play()
        }
    }

    fun skipPrevious() {
        val ready = controller ?: return
        if (ready.hasPreviousMediaItem()) {
            ready.seekToPreviousMediaItem()
        } else {
            ready.seekTo(0L)
        }
    }

    fun skipNext() {
        val ready = controller ?: return
        if (ready.hasNextMediaItem()) {
            ready.seekToNextMediaItem()
        }
    }

    fun stop() {
        pendingPlay = null
        controller?.let {
            it.stop()
            it.clearMediaItems()
        }
        viewModel.onStopped()
    }

    fun selectReciter(reciter: Reciter) {
        val current = viewModel.uiState.value
        if (current.reciter == reciter) return
        viewModel.setReciter(reciter)
        val surah = lastSurah
        if (current.isActive && surah != null && surah.id == current.currentSurahId) {
            playSurah(surah, current.currentAyahNumber ?: 1)
        }
    }

    fun setPlaybackSpeed(speed: PlaybackSpeed) {
        viewModel.setPlaybackSpeed(speed)
        controller?.setPlaybackSpeed(speed.multiplier)
    }

    fun setLoopMode(mode: LoopMode) {
        viewModel.setLoopMode(mode)
        controller?.repeatMode = mode.toMedia3RepeatMode()
    }

    fun cycleLoopMode() {
        val next = viewModel.cycleLoopMode()
        controller?.repeatMode = next.toMedia3RepeatMode()
    }

    fun clearCache() {
        viewModel.clearCache()
    }

    fun release() {
        pendingPlay = null
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }

    private fun enqueueAndPlay(ready: MediaController, tracks: List<AyahAudioTrack>, startAyahNumber: Int) {
        val items = tracks.map { it.toMediaItem() }
        val startIndex = (startAyahNumber - 1).coerceIn(0, (items.size - 1).coerceAtLeast(0))
        applyAudioSettings(ready)
        ready.setMediaItems(items, startIndex, 0L)
        ready.prepare()
        ready.play()
    }

    private fun applyAudioSettings(ready: MediaController) {
        val state = viewModel.uiState.value
        ready.setPlaybackSpeed(state.playbackSpeed.multiplier)
        ready.repeatMode = state.loopMode.toMedia3RepeatMode()
    }

    private fun LoopMode.toMedia3RepeatMode(): Int = when (this) {
        LoopMode.OFF -> Player.REPEAT_MODE_OFF
        LoopMode.SURAH -> Player.REPEAT_MODE_ALL
        LoopMode.AYAH -> Player.REPEAT_MODE_ONE
    }

    private fun syncState() {
        val ready = controller ?: return
        if (ready.mediaItemCount == 0) return
        val (surahId, ayahNumber) = parseMediaId(ready.currentMediaItem?.mediaId)
        val buffering = ready.playbackState == Player.STATE_BUFFERING
        viewModel.updatePlaybackStatus(
            isPlaying = ready.isPlaying,
            isBuffering = buffering,
            surahId = surahId,
            ayahNumber = ayahNumber,
        )
    }

    private fun AyahAudioTrack.toMediaItem(): MediaItem {
        val uri = if (localPath != null) {
            Uri.fromFile(File(localPath))
        } else {
            Uri.parse(remoteUrl)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle("$surahName · Ayah $ayahNumber")
            .setArtist(reciter.displayName)
            .setAlbumTitle(surahName)
            .build()
        return MediaItem.Builder()
            .setMediaId("$surahId:$ayahNumber")
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun parseMediaId(mediaId: String?): Pair<Int?, Int?> {
        if (mediaId == null) return null to null
        val parts = mediaId.split(':')
        if (parts.size != 2) return null to null
        return parts[0].toIntOrNull() to parts[1].toIntOrNull()
    }
}
