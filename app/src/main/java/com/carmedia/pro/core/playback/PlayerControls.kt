package com.carmedia.pro.core.playback

import androidx.media3.common.Player

/** Hay reproducción en marcha o cargando: el botón debe ofrecer "Pausa". */
fun Player.isActivelyPlaying(): Boolean =
    playWhenReady &&
        (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) &&
        playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE

/**
 * Reproduce aunque el reproductor esté detenido por un error o porque terminó el contenido.
 * play() por sí solo no hace nada en esos estados: hay que volver a preparar.
 */
fun Player.resumePlayback(isLive: Boolean = isCurrentMediaItemLive) {
    when (playbackState) {
        Player.STATE_IDLE -> {
            if (isLive) seekToDefaultPosition()
            prepare()
        }
        Player.STATE_ENDED -> {
            stop() // descarta lo ya descargado: en una emisora se repetiría el último tramo
            seekToDefaultPosition()
            prepare()
        }
        else -> Unit
    }
    play()
}

fun Player.togglePlayback(isLive: Boolean = isCurrentMediaItemLive) {
    if (isActivelyPlaying()) pause() else resumePlayback(isLive)
}
