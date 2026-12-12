package com.geodash.oss

import android.content.Context
import android.media.MediaPlayer

/** Pemutar musik latar (loop). Aman dipanggil dari thread game maupun thread utama. */
class MusicPlayer(private val context: Context) {

    private var player: MediaPlayer? = null
    private var playing = false

    private fun ensure(): MediaPlayer? {
        player?.let { return it }
        val p = MediaPlayer.create(context, R.raw.music_loop) ?: return null
        p.isLooping = true
        p.setVolume(0.8f, 0.8f)
        player = p
        return p
    }

    /** Lanjut/mulai memutar bila belum berjalan. */
    @Synchronized
    fun play() {
        if (playing) return
        ensure()?.start()
        playing = true
    }

    /** Putar dari awal (dipakai setiap percobaan baru). */
    @Synchronized
    fun restart() {
        val p = ensure() ?: return
        p.seekTo(0)
        p.start()
        playing = true
    }

    @Synchronized
    fun pause() {
        player?.let { if (it.isPlaying) it.pause() }
        playing = false
    }

    @Synchronized
    fun release() {
        player?.release()
        player = null
        playing = false
    }
}
