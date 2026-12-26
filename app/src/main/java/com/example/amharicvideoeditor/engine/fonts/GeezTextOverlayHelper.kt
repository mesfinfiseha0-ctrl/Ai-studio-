package com.example.amharicvideoeditor.engine.fonts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import com.example.R
import com.google.common.collect.ImmutableList
import kotlin.math.ceil

/**
 * Singleton cache providing the EXACT bundled static NotoSansEthiopic Regular & Bold Typeface
 * instances so both Compose preview and Media3 BitmapOverlay render identical Ge'ez glyphs
 * with zero missing-glyph boxes on any Android device.
 */
object GeezFontProvider {
    @Volatile
    private var regularTypeface: Typeface? = null

    @Volatile
    private var boldTypeface: Typeface? = null

    fun getTypeface(context: Context, isBold: Boolean): Typeface {
        val appContext = context.applicationContext
        return if (isBold) {
            boldTypeface ?: synchronized(this) {
                boldTypeface ?: (ResourcesCompat.getFont(appContext, R.font.noto_sans_ethiopic_bold)
                    ?: Typeface.DEFAULT_BOLD).also { boldTypeface = it }
            }
        } else {
            regularTypeface ?: synchronized(this) {
                regularTypeface ?: (ResourcesCompat.getFont(appContext, R.font.noto_sans_ethiopic_regular)
                    ?: Typeface.DEFAULT).also { regularTypeface = it }
            }
        }
    }
}

/**
 * Renders Amharic (Ge'ez) text captions and sticker badges into padded high-clarity
 * StaticLayout Bitmaps wrapped as Media3 BitmapOverlays.
 * Using StaticLayout with our exact bundled NotoSansEthiopic Typeface prevents clipping
 * of Ethiopic ascenders/descenders and guarantees HarfBuzz Fidel shaping in exported MP4s.
 */
@UnstableApi
class GeezTextOverlayHelper(private val context: Context) {

    data class Config(
        val text: String,
        val isBold: Boolean = true,
        val textSizePx: Int = 56,
        val textColor: Int = Color.WHITE,
        val anchorX: Float = 0f,
        val anchorY: Float = -0.64f,
        val alpha: Float = 1f,
        val showBackdrop: Boolean = true,
    )

    data class StickerConfig(
        val glyph: String,
        val sizePx: Int = 88,
        val anchorX: Float = 0.68f,
        val anchorY: Float = 0.65f,
        val alpha: Float = 1f,
    )

    /**
     * Builds a padded ARGB_8888 Bitmap for Ge'ez text using StaticLayout so multi-line
     * Amharic text never clips on left/right/top/bottom edges.
     */
    fun renderTextBitmap(config: Config, maxVideoWidth: Int): Bitmap {
        val typeface = GeezFontProvider.getTypeface(context, config.isBold)
        val scaledFontPx = (config.textSizePx * (maxVideoWidth / 720f)).coerceIn(28f, 128f)
        val padH = (scaledFontPx * 0.55f).toInt().coerceAtLeast(18)
        val padV = (scaledFontPx * 0.35f).toInt().coerceAtLeast(14)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.typeface = typeface
            textSize = scaledFontPx
            color = config.textColor
            isLinearText = true
            if (!config.showBackdrop) {
                setShadowLayer(6f, 0f, 3f, Color.argb(200, 0, 0, 0))
            }
        }

        val maxLayoutWidth = (maxVideoWidth * 0.86f).toInt().coerceAtLeast(240)
        val layout = StaticLayout.Builder
            .obtain(config.text, 0, config.text.length, paint, maxLayoutWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(true)
            .setLineSpacing(4f, 1.12f)
            .build()

        var maxLineWidth = 0f
        for (i in 0 until layout.lineCount) {
            maxLineWidth = maxOf(maxLineWidth, layout.getLineWidth(i))
        }

        val contentWidth = ceil(maxLineWidth).toInt().coerceIn(1, maxLayoutWidth)
        val contentHeight = layout.height.coerceAtLeast(1)

        // Re-layout tightly centered around actual measured width to avoid huge empty margins
        val tightLayout = StaticLayout.Builder
            .obtain(config.text, 0, config.text.length, paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(true)
            .setLineSpacing(4f, 1.12f)
            .build()

        val bitmapWidth = (contentWidth + padH * 2).coerceAtLeast(2)
        val bitmapHeight = (tightLayout.height + padV * 2).coerceAtLeast(2)

        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (config.showBackdrop) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(182, 16, 14, 22)
                style = Paint.Style.FILL
            }
            val radius = (scaledFontPx * 0.34f).coerceAtLeast(12f)
            canvas.drawRoundRect(
                RectF(0f, 0f, bitmapWidth.toFloat(), bitmapHeight.toFloat()),
                radius,
                radius,
                bgPaint,
            )
        }

        canvas.save()
        canvas.translate(padH.toFloat(), padV.toFloat())
        tightLayout.draw(canvas)
        canvas.restore()

        return bitmap
    }

    fun renderStickerBitmap(config: StickerConfig, maxVideoWidth: Int): Bitmap {
        val scaledPx = (config.sizePx * (maxVideoWidth / 720f)).coerceIn(48f, 160f)
        val padding = (scaledPx * 0.28f).toInt().coerceAtLeast(12)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = scaledPx
            textAlign = Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        val textHeight = ceil(fm.descent - fm.ascent).toInt().coerceAtLeast(1)
        val textWidth = ceil(paint.measureText(config.glyph)).toInt().coerceAtLeast(1)
        val size = maxOf(textWidth, textHeight) + padding * 2

        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val baseline = size / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(config.glyph, size / 2f, baseline, paint)
        return bitmap
    }

    fun createOverlayEffect(
        configs: List<Config>,
        sticker: StickerConfig?,
        videoWidth: Int,
    ): Pair<OverlayEffect, List<Bitmap>> {
        val overlays = mutableListOf<TextureOverlay>()
        val bitmaps = mutableListOf<Bitmap>()

        configs.filter { it.text.isNotBlank() }.forEach { cfg ->
            val bitmap = renderTextBitmap(cfg, videoWidth)
            bitmaps.add(bitmap)
            val settings = StaticOverlaySettings.Builder()
                .setAlphaScale(cfg.alpha)
                .setOverlayFrameAnchor(cfg.anchorX, cfg.anchorY)
                .setBackgroundFrameAnchor(cfg.anchorX, cfg.anchorY)
                .build()
            overlays.add(BitmapOverlay.createStaticBitmapOverlay(bitmap, settings))
        }

        if (sticker != null && sticker.glyph.isNotBlank()) {
            val stickerBmp = renderStickerBitmap(sticker, videoWidth)
            bitmaps.add(stickerBmp)
            val settings = StaticOverlaySettings.Builder()
                .setAlphaScale(sticker.alpha)
                .setOverlayFrameAnchor(sticker.anchorX, sticker.anchorY)
                .setBackgroundFrameAnchor(sticker.anchorX, sticker.anchorY)
                .build()
            overlays.add(BitmapOverlay.createStaticBitmapOverlay(stickerBmp, settings))
        }

        return OverlayEffect(ImmutableList.copyOf(overlays)) to bitmaps
    }
}
