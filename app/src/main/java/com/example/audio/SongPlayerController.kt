package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build

/**
 * Wraps Android MediaPlayer for synchronized song playback alongside extracted chord timelines,
 * supporting seek and 0.75x / 1.0x practice speed control.
 */
class SongPlayerController {
  private var mediaPlayer: MediaPlayer? = null
  private var currentSpeed: Float = 1.0f
  private var onCompleteCallback: (() -> Unit)? = null

  fun prepare(
    context: Context,
    uri: Uri,
    onCompletion: () -> Unit,
  ) {
    release()
    onCompleteCallback = onCompletion
    val mp = MediaPlayer().apply {
      setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build(),
      )
      setDataSource(context, uri)
      prepare()
      setOnCompletionListener {
        onCompleteCallback?.invoke()
      }
    }
    mediaPlayer = mp
    applySpeed(currentSpeed)
  }

  fun play() {
    val mp = mediaPlayer ?: return
    if (!mp.isPlaying) {
      applySpeed(currentSpeed)
      mp.start()
    }
  }

  fun pause() {
    val mp = mediaPlayer ?: return
    if (mp.isPlaying) {
      mp.pause()
    }
  }

  fun seekTo(ms: Long) {
    val mp = mediaPlayer ?: return
    val clamped = ms.coerceIn(0L, mp.duration.toLong().coerceAtLeast(0L))
    mp.seekTo(clamped.toInt())
  }

  fun setSpeed(speed: Float) {
    currentSpeed = speed
    applySpeed(speed)
  }

  private fun applySpeed(speed: Float) {
    val mp = mediaPlayer ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      try {
        val wasPlaying = mp.isPlaying
        mp.playbackParams = mp.playbackParams.setSpeed(speed)
        if (!wasPlaying && mp.isPlaying) {
          mp.pause()
        }
      } catch (_: Throwable) {
      }
    }
  }

  fun currentPositionMs(): Long {
    return try {
      mediaPlayer?.currentPosition?.toLong() ?: 0L
    } catch (_: IllegalStateException) {
      0L
    }
  }

  fun isPlaying(): Boolean {
    return try {
      mediaPlayer?.isPlaying == true
    } catch (_: IllegalStateException) {
      false
    }
  }

  fun release() {
    try {
      mediaPlayer?.stop()
    } catch (_: Throwable) {
    }
    try {
      mediaPlayer?.release()
    } catch (_: Throwable) {
    }
    mediaPlayer = null
    onCompleteCallback = null
  }
}
