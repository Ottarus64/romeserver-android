// Übernommen aus der bisherigen Romeserver-App (RsDolbyVision, jellyfin-android, GPL-2.0-or-later).
package at.romeserver.nativ.player

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.media.MediaFormat
import androidx.media3.common.ColorInfo
import android.os.Build
import android.os.Handler
import android.view.Display
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import timber.log.Timber

/**
 * Romeserver: Dolby Vision Profil 7 (UHD-Blu-ray, auch 7.6 – Basisschicht + Erweiterungsschicht in einer Spur).
 *
 * ExoPlayer spielt Profil 7 nur mit einem Dolby-Vision-Decoder, der es ausdrücklich kann – das können praktisch keine
 * Handys; dann gab es keinen Decoder für die Bildspur und nur Ton (schwarzes Bild). Die Basisschicht von Profil 7 ist
 * aber ganz normales HEVC Main10 mit HDR10; die Zusatzdaten (Erweiterungsschicht, RPU) stecken in NAL-Einheiten, die
 * jeder HEVC-Decoder überspringt. Also: Profil 7 → als HEVC/HDR10 abspielen (wie Kodi, Plex & Co.), außer Gerät und
 * Bildschirm können echtes Dolby Vision Profil 7.
 */
object DolbyVision {
    private const val PROFILE_DVHE_DTB = 0x20 // MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDtb (Profil 7)

    /** Dolby-Vision-Profil aus "dvhe.07.06" / "dvh1.08.06" … (oder -1) */
    fun profileOf(format: Format): Int {
        if (format.sampleMimeType != MimeTypes.VIDEO_DOLBY_VISION) return -1
        val parts = format.codecs?.split('.') ?: return -1
        return parts.getOrNull(1)?.toIntOrNull() ?: -1
    }

    @Volatile private var nativeP7: Boolean? = null

    /** Kann dieses Gerät Profil 7 wirklich als Dolby Vision (Decoder meldet Profil 7 und Bildschirm kann DV)? */
    private fun nativeProfile7(context: Context): Boolean = nativeP7 ?: run {
        val ok = try {
            val decoder = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                val type = info.supportedTypes.firstOrNull { it.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true) }
                !info.isEncoder && type != null && info.getCapabilitiesForType(type).profileLevels.any { it.profile == PROFILE_DVHE_DTB }
            }
            decoder && displaySupportsDolbyVision(context)
        } catch (e: RuntimeException) {
            Timber.d(e, "Romeserver: Dolby-Vision-Prüfung fehlgeschlagen")
            false
        }
        nativeP7 = ok
        ok
    }

    @Volatile private var hdrPanel: Boolean? = null

    /** Kann der Bildschirm HDR (HDR10, HLG oder Dolby Vision)? Dann bleibt HDR HDR – wie bei Jellyfin, Plex, VLC & Co. */
    @Suppress("DEPRECATION")
    fun displaySupportsHdr(context: Context): Boolean = hdrPanel ?: run {
        val ok = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && runCatching {
            context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.hdrCapabilities?.supportedHdrTypes?.isNotEmpty() == true
        }.getOrDefault(false)
        hdrPanel = ok
        ok
    }

    @Suppress("DEPRECATION")
    private fun displaySupportsDolbyVision(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return false
        return display.hdrCapabilities?.supportedHdrTypes?.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION) == true
    }

    /**
     * Profil 7 ohne echten DV-Weg → dasselbe Video als HEVC (Basisschicht, HDR10-Farbinfos bleiben erhalten).
     * Profil 8 (DV mit HDR10-/HLG-Rückfall) bleibt Dolby Vision: hat das Gerät keinen DV-Decoder, nimmt Media3 von selbst
     * HEVC – als HDR, ohne Umrechnung (die kostete auf schwächeren Handys wie dem Galaxy A36 so viel, dass es ruckelte).
     */
    fun adapt(context: Context, format: Format): Format {
        val p = profileOf(format)
        if (!(p == 7 && !nativeProfile7(context))) return format
        return format.buildUpon()
            .setSampleMimeType(MimeTypes.VIDEO_H265)
            .setCodecs(null) // (Profil/Stufe nicht aus dem DV-Kennzeichen ableiten – die Basisschicht ist HEVC Main10)
            .build()
    }

    /** HDR-Bild? (PQ/HLG laut Farbangaben, oder Dolby Vision) */
    private fun isDv(f: Format) = f.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || f.codecs.orEmpty().startsWith("dvh") || f.codecs.orEmpty().startsWith("dva")

    private fun isHdr(f: Format) = ColorInfo.isTransferHdr(f.colorInfo) || f.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION ||
        f.codecs.orEmpty().startsWith("dvh") || f.codecs.orEmpty().startsWith("dva")

    /**
     * Bildspur-Renderer: Profil 7 als HEVC (Auswahl des Decoders, Prüfung, Einrichtung) und – wenn gewünscht – HDR im
     * Decoder auf SDR umrechnen lassen (Android 12+, MediaFormat.KEY_COLOR_TRANSFER_REQUEST). Ohne das zeigt das Handy
     * HDR mit fester Helligkeit: in dunklen Szenen viel zu dunkel, und der Regler hellt nur die Bedienung auf. Kann der
     * Decoder es nicht, bleibt es einfach HDR (kein Fehler).
     */
    class VideoRenderer(
        private val ctx: Context, builder: MediaCodecVideoRenderer.Builder, private val toSdr: () -> Boolean,
        private val onSdr: (Boolean) -> Unit = {},
    ) : MediaCodecVideoRenderer(builder) {
        override fun supportsFormat(mediaCodecSelector: MediaCodecSelector, format: Format): Int =
            super.supportsFormat(mediaCodecSelector, adapt(ctx, format))

        override fun getDecoderInfos(
            mediaCodecSelector: MediaCodecSelector,
            format: Format,
            requiresSecureDecoder: Boolean,
        ): List<MediaCodecInfo> = super.getDecoderInfos(mediaCodecSelector, adapt(ctx, format), requiresSecureDecoder)

        // HDR-Kennzeichen der Originalspur (nach dem Umschreiben auf HEVC fehlt bei manchen Dateien sonst der Hinweis)
        private var hdrInput = false
        // Dolby Vision (auch mit HDR10-Rückfall) wird nie auf SDR umgerechnet – es läuft als HDR
        private var dvInput = false

        override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
            formatHolder.format?.let { f -> hdrInput = isHdr(f); dvInput = isDv(f); formatHolder.format = adapt(ctx, f) }
            return super.onInputFormatChanged(formatHolder)
        }

        override fun getMediaFormat(
            format: Format,
            codecMimeType: String,
            codecMaxValues: CodecMaxValues,
            codecOperatingRate: Float,
            deviceNeedsNoPostProcessWorkaround: Boolean,
            tunnelingAudioSessionId: Int,
        ): MediaFormat {
            val mf = super.getMediaFormat(format, codecMimeType, codecMaxValues, codecOperatingRate, deviceNeedsNoPostProcessWorkaround, tunnelingAudioSessionId)
            sdrAsked = Build.VERSION.SDK_INT >= 31 && toSdr() && (hdrInput || isHdr(format)) && !dvInput && !isDv(format)
            if (sdrAsked) {
                mf.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                Timber.i("HDR → SDR im Decoder angefordert (%s)", codecMimeType)
            }
            return mf
        }

        private var sdrAsked = false

        // hat der Decoder umgerechnet? (meldet er keine Übertragung, gilt die Bitte als erfüllt)
        override fun onOutputFormatChanged(format: Format, mediaFormat: MediaFormat?) {
            super.onOutputFormatChanged(format, mediaFormat)
            val ok = sdrAsked && (mediaFormat == null || !mediaFormat.containsKey(MediaFormat.KEY_COLOR_TRANSFER) ||
                mediaFormat.getInteger(MediaFormat.KEY_COLOR_TRANSFER) == MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            onSdr(ok)
        }
    }

    /** Standard-Renderer, nur die Bildspur (MediaCodec) durch [VideoRenderer] ersetzt */
    open class RenderersFactory(context: Context, private val toSdr: () -> Boolean = { false }, private val onSdr: (Boolean) -> Unit = {}) : DefaultRenderersFactory(context) {
        override fun buildVideoRenderers(
            context: Context,
            extensionRendererMode: Int,
            mediaCodecSelector: MediaCodecSelector,
            enableDecoderFallback: Boolean,
            eventHandler: Handler,
            eventListener: VideoRendererEventListener,
            allowedVideoJoiningTimeMs: Long,
            out: ArrayList<Renderer>,
        ) {
            val built = ArrayList<Renderer>()
            super.buildVideoRenderers(
                context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback,
                eventHandler, eventListener, allowedVideoJoiningTimeMs, built,
            )
            for (i in built.indices) {
                if (built[i]::class.java != MediaCodecVideoRenderer::class.java) continue
                built[i] = VideoRenderer(
                    context,
                    MediaCodecVideoRenderer.Builder(context)
                        .setCodecAdapterFactory(getCodecAdapterFactory())
                        .setMediaCodecSelector(mediaCodecSelector)
                        .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                        .setEnableDecoderFallback(enableDecoderFallback)
                        .setEventHandler(eventHandler)
                        .setEventListener(eventListener)
                        .setMaxDroppedFramesToNotify(DefaultRenderersFactory.MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY),
                    toSdr, onSdr,
                )
            }
            out.addAll(built)
        }
    }
}
