package com.onthecrow.wallper.core.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import timber.log.Timber

/**
 * Whether this device has a decoder for a video, decided as ExoPlayer decides it before it plays one: Media3's own
 * workarounds included (a decoder that takes a size only the other way round, a portrait 2160×3840 one).
 *
 * A device that understates what it can do is told no: the video isn't offered, which is safer than a download
 * that ends on the placeholder.
 */
object VideoDecoders {

    /** [codecs] as RFC 6381 writes them (`avc1.640033`): the codec with its profile and level. */
    @OptIn(UnstableApi::class)
    fun canPlay(context: Context, codecs: String, width: Int, height: Int, frameRate: Float): Boolean {
        val mimeType = MimeTypes.getMediaMimeType(codecs) ?: return false
        val format = Format.Builder()
            .setSampleMimeType(mimeType)
            .setCodecs(codecs)
            .setWidth(width)
            .setHeight(height)
            .setFrameRate(frameRate)
            .build()
        return try {
            MediaCodecUtil.getDecoderInfos(mimeType, /* secure = */ false, /* tunneling = */ false)
                .any { decoder -> decoder.isFormatSupported(context, format) }
        } catch (error: MediaCodecUtil.DecoderQueryException) {
            Timber.w(error, "Can't ask the decoders about %s %dx%d", codecs, width, height)
            false
        }
    }
}
