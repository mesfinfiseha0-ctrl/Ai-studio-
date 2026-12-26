package com.example.amharicvideoeditor.engine

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.amharicvideoeditor.domain.ExportConfig
import com.example.amharicvideoeditor.domain.VideoFilter
import com.example.amharicvideoeditor.engine.fonts.GeezTextOverlayHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import kotlin.coroutines.resume

/**
 * Reliable, hardware-accelerated MediaCodec export engine powered by AndroidX Media3 Transformer.
 * Exports standard H.264 video + AAC audio MP4 files at 720p or 1080p, 30 fps.
 * Supports trim/split, speed, basic filters, Ge'ez text & sticker BitmapOverlays, and audio mixing.
 */
@UnstableApi
class Media3ExportEngine(
    private val context: Context,
) : ExportEngine {

    private val overlayHelper = GeezTextOverlayHelper(context)

    override suspend fun export(
        config: ExportConfig,
        outputFile: File,
        onProgress: suspend (Float) -> Unit,
    ): Result<File> {
        if (config.clips.isEmpty()) {
            return Result.failure(IllegalArgumentException("No video clips selected for export."))
        }

        // Verify all input URIs are readable before allocating hardware MediaCodec encoders
        val readabilityError = validateInputs(config)
        if (readabilityError != null) {
            return Result.failure(readabilityError)
        }

        val mainHandler = Handler(Looper.getMainLooper())
        val progressScope = CoroutineScope(Dispatchers.Main.immediate)

        return withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                var progressJob: Job? = null
                val allocatedBitmaps = mutableListOf<Bitmap>()

                fun recycleOverlayBitmaps() {
                    allocatedBitmaps.forEach { bmp ->
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                    allocatedBitmaps.clear()
                }

                val videoEffects = buildList<Effect> {
                    add(
                        Presentation.createForWidthAndHeight(
                            config.width,
                            config.height,
                            Presentation.LAYOUT_SCALE_TO_FIT,
                        )
                    )
                    buildFilterEffects(config.filter).forEach { add(it) }

                    if (kotlin.math.abs(config.speed - 1f) > 0.02f) {
                        add(SpeedChangeEffect(config.speed.coerceIn(0.25f, 4.0f)))
                    }

                    val captionConfigs = config.captions
                        .filter { it.text.isNotBlank() }
                        .map {
                            GeezTextOverlayHelper.Config(
                                text = it.text,
                                isBold = it.isBold,
                                textSizePx = it.textSizePx,
                                textColor = it.textColor,
                                anchorX = it.anchorX,
                                anchorY = it.anchorY,
                                alpha = it.alpha,
                                showBackdrop = it.showBackdrop,
                            )
                        }
                    val stickerConfig = config.sticker?.let {
                        GeezTextOverlayHelper.StickerConfig(
                            glyph = it.glyph,
                            sizePx = it.sizePx,
                            anchorX = it.anchorX,
                            anchorY = it.anchorY,
                            alpha = it.alpha,
                        )
                    }
                    if (captionConfigs.isNotEmpty() || stickerConfig != null) {
                        val (overlayEffect, bitmaps) = overlayHelper.createOverlayEffect(
                            configs = captionConfigs,
                            sticker = stickerConfig,
                            videoWidth = config.width,
                        )
                        allocatedBitmaps.addAll(bitmaps)
                        add(overlayEffect)
                    }
                }

                val originalAudioProcessors = buildGainProcessors(config.audioMix.originalVolume)

                val editedItems = config.clips.map { clip ->
                    val mediaItemBuilder = MediaItem.Builder().setUri(clip.uri)
                    val shouldClip = clip.startMs > 0L || (clip.endMs != null && clip.endMs < clip.durationMs)
                    if (shouldClip) {
                        val clipping = MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.startMs.coerceAtLeast(0L))
                            .apply {
                                val end = clip.endMs
                                if (end != null && end > clip.startMs) {
                                    setEndPositionMs(end)
                                }
                            }
                            .build()
                        mediaItemBuilder.setClippingConfiguration(clipping)
                    }

                    EditedMediaItem.Builder(mediaItemBuilder.build())
                        .setRemoveAudio(clip.muted || config.audioMix.originalVolume <= 0.01f)
                        .setEffects(Effects(originalAudioProcessors, videoEffects))
                        .build()
                }

                val sequences = mutableListOf(
                    EditedMediaItemSequence.withAudioAndVideoFrom(editedItems)
                )

                val musicUri = config.audioMix.musicUri
                if (musicUri != null && config.audioMix.musicVolume > 0.01f) {
                    val musicProcessors = buildGainProcessors(config.audioMix.musicVolume)
                    val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(musicUri))
                        .setEffects(Effects(musicProcessors, emptyList()))
                        .build()
                    val musicSequence = EditedMediaItemSequence.withAudioFrom(listOf(musicItem))
                        .buildUpon()
                        .setIsLooping(true)
                        .build()
                    sequences.add(musicSequence)
                }

                val composition = Composition.Builder(sequences).build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(
                        object : Transformer.Listener {
                            override fun onCompleted(
                                composition: Composition,
                                exportResult: ExportResult,
                            ) {
                                progressJob?.cancel()
                                recycleOverlayBitmaps()
                                if (continuation.isActive) {
                                    continuation.resume(Result.success(outputFile))
                                }
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException,
                            ) {
                                progressJob?.cancel()
                                recycleOverlayBitmaps()
                                if (continuation.isActive) {
                                    val friendly = mapExportError(exportException)
                                    continuation.resume(Result.failure(RuntimeException(friendly, exportException)))
                                }
                            }
                        }
                    )
                    .build()

                continuation.invokeOnCancellation {
                    progressJob?.cancel()
                    mainHandler.post {
                        transformer.cancel()
                        recycleOverlayBitmaps()
                    }
                }

                try {
                    transformer.start(composition, outputFile.absolutePath)
                } catch (e: Exception) {
                    progressJob?.cancel()
                    recycleOverlayBitmaps()
                    if (continuation.isActive) {
                        continuation.resume(
                            Result.failure(RuntimeException("Unable to start hardware encoder: ${e.localizedMessage}", e))
                        )
                    }
                    return@suspendCancellableCoroutine
                }

                val progressHolder = ProgressHolder()
                progressJob = progressScope.launch {
                    while (isActive && continuation.isActive) {
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((progressHolder.progress / 100f).coerceIn(0f, 1f))
                        }
                        delay(200L)
                    }
                }
            }
        }
    }

    private fun validateInputs(config: ExportConfig): Throwable? {
        for (clip in config.clips) {
            try {
                val afd = context.contentResolver.openAssetFileDescriptor(clip.uri, "r")
                    ?: return FileNotFoundException("Clip '${clip.displayName}' is no longer accessible.")
                afd.close()
            } catch (e: Exception) {
                return RuntimeException(
                    "Clip '${clip.displayName}' is missing or cannot be read. Please re-import it.",
                    e,
                )
            }
        }
        val musicUri = config.audioMix.musicUri
        if (musicUri != null) {
            try {
                val afd = context.contentResolver.openAssetFileDescriptor(musicUri, "r")
                    ?: return FileNotFoundException("Selected background music file is missing.")
                afd.close()
            } catch (e: Exception) {
                return RuntimeException(
                    "Background music file cannot be read. Please choose another audio track.",
                    e,
                )
            }
        }
        return null
    }

    private fun buildFilterEffects(filter: VideoFilter): List<Effect> = when (filter) {
        VideoFilter.ORIGINAL -> emptyList()
        VideoFilter.WARM_GOLD -> listOf(
            RgbAdjustment.Builder()
                .setRedScale(1.12f)
                .setGreenScale(1.03f)
                .setBlueScale(0.86f)
                .build(),
            Contrast(0.10f),
        )
        VideoFilter.HIGH_CONTRAST -> listOf(
            Contrast(0.28f),
        )
        VideoFilter.NOIR_BW -> listOf(
            RgbFilter.createGrayscaleFilter(),
            Contrast(0.18f),
        )
        VideoFilter.VINTAGE -> listOf(
            RgbAdjustment.Builder()
                .setRedScale(1.08f)
                .setGreenScale(0.98f)
                .setBlueScale(0.78f)
                .build(),
            Contrast(-0.08f),
        )
    }

    private fun buildGainProcessors(volume: Float): List<AudioProcessor> {
        val gain = volume.coerceIn(0f, 1.5f)
        if (kotlin.math.abs(gain - 1f) < 0.02f) return emptyList()
        val mixer = ChannelMixingAudioProcessor()
        // Cover mono (1ch) and stereo (2ch) phone recordings so UnhandledAudioFormatException never happens
        mixer.putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(1, 1).scaleBy(gain))
        mixer.putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(1, 2).scaleBy(gain))
        mixer.putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(2, 2).scaleBy(gain))
        mixer.putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(2, 1).scaleBy(gain))
        return listOf(mixer)
    }

    private fun mapExportError(error: ExportException): String = when (error.errorCode) {
        ExportException.ERROR_CODE_IO_FILE_NOT_FOUND,
        ExportException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        -> "A selected media file could not be read or moved. Please re-import the clip."
        ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
        ExportException.ERROR_CODE_ENCODING_FAILED,
        -> "Device hardware encoder declined this setting. Retrying at 720p H.264 usually fixes it."
        ExportException.ERROR_CODE_DECODER_INIT_FAILED,
        ExportException.ERROR_CODE_DECODING_FAILED,
        -> "One of your video clips uses an unsupported or damaged codec."
        else -> "Export failed: ${error.localizedMessage ?: "Please try 720p mode or a shorter clip."}"
    }
}
