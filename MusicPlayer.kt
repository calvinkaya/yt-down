package com.example.ytdownloader.media

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Single app-wide MP3 player. It lives outside any screen, so playback keeps
 * running when the user switches tabs (fixes "music stops when switching
 * tabs"). Created lazily with the application context; only released on app
 * teardown. The screens bind their controls to this object.
 */
object MusicPlayer {

    private val lock = Any()
    private var exo: ExoPlayer? = null

    /** Play/pause state, kept up to date by a Player.Listener. */
    val isPlaying = MutableStateFlow(false)

    private fun ensure(context: Context): ExoPlayer {
        exo?.let { return it }
        synchronized(lock) {
            exo?.let { return it }
            // Capture before entering the ExoPlayer receiver scope below — Player
            // also exposes an `isPlaying: Boolean` that would shadow this flow.
            val playingFlow = isPlaying
            val player = ExoPlayer.Builder(context.applicationContext).build().apply {
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        playingFlow.value = playing
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) playingFlow.value = false
                    }
                })
            }
            exo = player
            return player
        }
    }

    /** Start playing [path] from the beginning (prepares + plays). */
    fun playFile(context: Context, path: String) {
        val player = ensure(context)
        player.setMediaItem(MediaItem.fromUri(path))
        player.prepare()
        player.playWhenReady = true
    }

    fun toggle(context: Context) {
        val player = ensure(context)
        if (player.isPlaying) player.pause() else player.play()
    }

    fun pause() {
        exo?.pause()
    }

    /** Stop and forget the current track (mirrors the old Stop button). */
    fun stopAndClear() {
        exo?.stop()
        exo?.clearMediaItems()
        isPlaying.value = false
    }

    fun positionMs(): Long = exo?.currentPosition ?: 0L

    fun durationMs(): Long = exo?.duration?.takeIf { it > 0 } ?: 0L

    fun seekTo(ms: Long) {
        exo?.seekTo(ms)
    }

    fun release() {
        synchronized(lock) {
            exo?.release()
            exo = null
            isPlaying.value = false
        }
    }
}
