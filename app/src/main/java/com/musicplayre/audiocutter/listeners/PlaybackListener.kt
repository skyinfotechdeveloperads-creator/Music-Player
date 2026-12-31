package com.musicplayre.audiocutter.listeners

interface PlaybackListener {
    fun onPlaybackChanged()
    fun onPlaybackProgress(progress: Float) {}
    fun onPlaybackError() {}
    /** Called when the playback position jumps or the track length becomes known. */
    fun onPlaybackSeek() {}
}
