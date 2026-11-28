// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlaybackException

/** Audio decoder failures must never blacklist a video rendition or change its decoder. */
@androidx.media3.common.util.UnstableApi
internal fun isVideoDecoderFailure(error: Throwable?): Boolean =
    error is PlaybackException &&
        error.errorCode in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED &&
        (error !is ExoPlaybackException || error.type == ExoPlaybackException.TYPE_RENDERER &&
            error.rendererFormat?.sampleMimeType?.let(MimeTypes::isVideo) == true)

/** One software retry per episode in this Activity, shared by feed and full-screen playback. */
internal class PlaybackDecoderRecovery {
    private val successful = linkedMapOf<String, String>()

    @Synchronized fun preferred(series: String?): String? = successful[series]

    /** Remember only a decoder that actually rendered a frame, and only for this series. */
    @Synchronized fun remember(series: String?, decoder: ActiveVideoDecoder?) {
        if (series == null || decoder == null) return
        successful[series] = decoder.name
        while (successful.size > 32) successful.remove(successful.keys.first())
    }

    @Synchronized fun clearPreferences() { successful.clear() }

    private val failed = linkedMapOf<String, MutableSet<String>>()

    private fun key(id: String?, format: androidx.media3.common.Format) =
        "$id/${format.sampleMimeType}/${format.codecs}/${format.width}x${format.height}/${format.frameRate}"

    @Synchronized fun excluded(id: String?, format: androidx.media3.common.Format): Set<String> =
        failed[key(id, format)]?.toSet().orEmpty()

    @Synchronized fun rejectInitialization(id: String?, format: androidx.media3.common.Format, names: List<String>) {
        if (id == null || names.isEmpty()) return
        failed.getOrPut(key(id, format)) { linkedSetOf() }.addAll(names)
        while (failed.size > 64) failed.remove(failed.keys.first())
    }

    /** Runtime failures advance within this format; a lower rendition gets its own budget. */
    @androidx.media3.common.util.UnstableApi
    @Synchronized fun tryNext(
        id: String,
        preferred: VideoDecoderMode,
        error: PlaybackException,
        decoder: ActiveVideoDecoder?,
        format: androidx.media3.common.Format?,
    ): Boolean {
        if (!isVideoDecoderFailure(error) || error.errorCode != PlaybackException.ERROR_CODE_DECODING_FAILED ||
            decoder == null || format == null) return false
        val mime = format.sampleMimeType ?: return false
        val candidates = runCatching {
            videoDecoderCandidates(androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT
                .getDecoderInfos(mime, false, false), format, mode(id, preferred)).map { it.name }
        }.getOrDefault(emptyList())
        return advance(id, format, decoder.name, candidates)
    }

    @Synchronized internal fun advance(id: String, format: androidx.media3.common.Format,
        decoder: String, candidates: List<String>): Boolean {
        val rejected = failed.getOrPut(key(id, format)) { linkedSetOf() }
        if (!rejected.add(decoder)) return false
        while (failed.size > 64) failed.remove(failed.keys.first())
        return candidates.any { it !in rejected }
    }

    private val softwareEpisodes = linkedSetOf<String>()

    @Synchronized fun mode(id: String?, preferred: VideoDecoderMode): VideoDecoderMode =
        if (id in softwareEpisodes) VideoDecoderMode.SOFTWARE_ONLY else preferred

    @androidx.media3.common.util.UnstableApi
    @Synchronized fun trySoftware(
        id: String,
        preferred: VideoDecoderMode,
        error: PlaybackException,
        decoder: ActiveVideoDecoder?,
        softwareAvailable: Boolean,
    ): Boolean {
        // Media3 already exhausts decoder initialization candidates. This covers failures AFTER
        // hardware initialization, without retrying network/audio errors or looping on software.
        if (mode(id, preferred) == VideoDecoderMode.SOFTWARE_ONLY || !softwareAvailable ||
            decoder?.hardwareAccelerated != true || decoder.softwareOnly || !isVideoDecoderFailure(error) ||
            error.errorCode != PlaybackException.ERROR_CODE_DECODING_FAILED) return false
        softwareEpisodes += id
        while (softwareEpisodes.size > 16) softwareEpisodes.remove(softwareEpisodes.first())
        return true
    }

    /** Explicit decoder choice starts a new attempt; ordinary recovery does not reset the budget. */
    @Synchronized fun clear(id: String) { softwareEpisodes.remove(id); failed.keys.removeAll { it.startsWith("$id/") } }
}
