package com.motionforge.infrastructure.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.motionforge.domain.model.*
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Factory for creating layer-specific renderers.
 * M4: Layer System
 */
class LayerRendererFactory {
    companion object {
        private val logger = Logger.getLogger(LayerRendererFactory::class.java.name)
    }

    fun createRenderer(layer: Layer): LayerRenderer {
        return when (layer) {
            is VideoLayer -> VideoLayerRenderer()
            is ImageLayer -> ImageLayerRenderer()
            is TextLayer -> TextLayerRenderer()
            is ShapeLayer -> ShapeLayerRenderer()
            is AudioLayer -> AudioLayerRenderer()
        }.also {
            logger.log(Level.FINE, "LayerRendererFactory: created renderer for ${layer::class.java.simpleName}")
        }
    }
}

/**
 * Interface for all layer renderers.
 */
interface LayerRenderer {
    /**
     * Render the layer onto the canvas at the given time.
     * @param canvas Target canvas
     * @param layer The layer to render
     * @param currentMs Current playhead time in milliseconds
     * @param canvasWidth Canvas width in pixels
     * @param canvasHeight Canvas height in pixels
     */
    fun render(
        canvas: Canvas,
        layer: Layer,
        currentMs: Long,
        canvasWidth: Int,
        canvasHeight: Int
    )
}

/**
 * Video layer renderer — draws the current video frame.
 * Uses the proxy path from M1 if available.
 */
class VideoLayerRenderer : LayerRenderer {
    private val logger = Logger.getLogger(VideoLayerRenderer::class.java.name)
    private var lastBitmap: Bitmap? = null

    override fun render(
        canvas: Canvas,
        layer: Layer,
        currentMs: Long,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        if (layer !is VideoLayer) return
        if (!layer.visible) return

        // Check if current time is within layer bounds
        if (currentMs < layer.startMs || currentMs >= layer.startMs + layer.durationMs) return

        // For now, draw a placeholder rectangle with video icon color
        // Real video frame rendering would use MediaMetadataRetriever or texture binding
        val paint = Paint().apply {
            color = 0xFF4CAF50.toInt()
            alpha = 255
            isAntiAlias = true
        }

        val rect = RectF(
            0f,
            0f,
            canvasWidth.toFloat(),
            canvasHeight.toFloat()
        )
        canvas.drawRect(rect, paint)

        // Draw "VIDEO" label
        val textPaint = Paint().apply {
            color = 0xFFFFFFFF.toInt()
            textSize = (canvasHeight / 10).toFloat().coerceAtLeast(24f)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(
            layer.name,
            canvasWidth / 2f,
            canvasHeight / 2f,
            textPaint
        )
        logger.log(Level.FINE, "VideoLayerRenderer: rendered frame at ${currentMs}ms")
    }

    fun release() {
        lastBitmap?.recycle()
        lastBitmap = null
    }
}

/**
 * Image layer renderer — draws the image at center, scaled to fit.
 */
class ImageLayerRenderer : LayerRenderer {
    private val logger = Logger.getLogger(ImageLayerRenderer::class.java.name)
    private var cachedBitmap: Bitmap? = null

    override fun render(
        canvas: Canvas,
        layer: Layer,
        currentMs: Long,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        if (layer !is ImageLayer) return
        if (!layer.visible) return
        if (currentMs < layer.startMs || currentMs >= layer.startMs + layer.durationMs) return

        val paint = Paint().apply {
            alpha = (layer.opacity * 255).toInt().coerceIn(0, 255)
            isAntiAlias = true
        }

        canvas.save()

        // Apply transforms
        canvas.translate(canvasWidth / 2f + layer.positionX, canvasHeight / 2f + layer.positionY)
        canvas.rotate(layer.rotation)
        canvas.scale(layer.scale, layer.scale)

        val halfW = canvasWidth / 2f
        val halfH = canvasHeight / 2f
        val rect = RectF(-halfW, -halfH, halfW, halfH)
        canvas.drawRect(rect, paint)

        // Draw placeholder image label
        val textPaint = Paint().apply {
            color = 0xFFFFFFFF.toInt()
            textSize = (canvasHeight / 12).toFloat().coerceAtLeast(20f)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        canvas.drawText(layer.name, 0f, 0f, textPaint)

        canvas.restore()
        logger.log(Level.FINE, "ImageLayerRenderer: rendered '${layer.name}'")
    }

    fun release() {
        cachedBitmap?.recycle()
        cachedBitmap = null
    }
}

/**
 * Text layer renderer — draws text using Canvas.drawText().
 */
class TextLayerRenderer : LayerRenderer {
    private val logger = Logger.getLogger(TextLayerRenderer::class.java.name)

    override fun render(
        canvas: Canvas,
        layer: Layer,
        currentMs: Long,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        if (layer !is TextLayer) return
        if (!layer.visible) return
        if (currentMs < layer.startMs || currentMs >= layer.startMs + layer.durationMs) return

        val paint = Paint().apply {
            color = layer.textColor
            alpha = (layer.opacity * 255).toInt().coerceIn(0, 255)
            textSize = layer.fontSize.coerceIn(8f, 200f)
            isAntiAlias = true
        }

        canvas.save()

        // Position at center by default
        val x = canvasWidth / 2f
        val y = canvasHeight / 2f
        canvas.translate(x, y)
        canvas.rotate(layer.rotation)

        // Draw text centered
        val textWidth = paint.measureText(layer.content)
        canvas.drawText(
            layer.content,
            -textWidth / 2f,
            paint.textSize / 3f,
            paint
        )

        canvas.restore()
        logger.log(Level.FINE, "TextLayerRenderer: rendered '${layer.content}' at ${layer.fontSize}sp")
    }
}

/**
 * Shape layer renderer — draws Rectangle, Circle, Line via Canvas.
 */
class ShapeLayerRenderer : LayerRenderer {
    private val logger = Logger.getLogger(ShapeLayerRenderer::class.java.name)

    override fun render(
        canvas: Canvas,
        layer: Layer,
        currentMs: Long,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        if (layer !is ShapeLayer) return
        if (!layer.visible) return
        if (currentMs < layer.startMs || currentMs >= layer.startMs + layer.durationMs) return

        canvas.save()

        // Translate to center + position offset
        val shapeLayer = layer as ShapeLayer
        canvas.translate(canvasWidth / 2f + shapeLayer.positionX, canvasHeight / 2f + shapeLayer.positionY)
        canvas.rotate(shapeLayer.rotation)

        val halfW = canvasWidth / 3f
        val halfH = canvasHeight / 3f

        val fillPaint = Paint().apply {
            color = shapeLayer.fillColor
            alpha = (shapeLayer.opacity * 255).toInt().coerceIn(0, 255)
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        val strokePaint = Paint().apply {
            color = shapeLayer.strokeColor
            alpha = (shapeLayer.opacity * 255).toInt().coerceIn(0, 255)
            style = Paint.Style.STROKE
            strokeWidth = shapeLayer.strokeWidth
            isAntiAlias = true
        }

        when (shapeLayer.shapeType) {
            ShapeType.RECTANGLE -> {
                val rect = RectF(-halfW, -halfH, halfW, halfH)
                canvas.drawRoundRect(rect, shapeLayer.cornerRadius, shapeLayer.cornerRadius, fillPaint)
                if (shapeLayer.strokeWidth > 0) {
                    canvas.drawRoundRect(rect, shapeLayer.cornerRadius, shapeLayer.cornerRadius, strokePaint)
                }
            }
            ShapeType.CIRCLE -> {
                val radius = minOf(halfW, halfH)
                canvas.drawCircle(0f, 0f, radius, fillPaint)
                if (shapeLayer.strokeWidth > 0) {
                    canvas.drawCircle(0f, 0f, radius, strokePaint)
                }
            }
            ShapeType.LINE -> {
                canvas.drawLine(-halfW, 0f, halfW, 0f, strokePaint)
            }
        }

        canvas.restore()
        logger.log(Level.FINE, "ShapeLayerRenderer: rendered ${layer.shapeType} shape")
    }
}

/**
 * Audio layer renderer — no visual output (audio is played, not drawn).
 * This renderer handles the audio playback state management.
 */
class AudioLayerRenderer : LayerRenderer {
    private val logger = Logger.getLogger(AudioLayerRenderer::class.java.name)

    override fun render(
        canvas: Canvas,
        layer: Layer,
        currentMs: Long,
        canvasWidth: Int,
        canvasHeight: Int
    ) {
        if (layer !is AudioLayer) return
        if (!layer.visible) return
        // Audio is not visually rendered on the canvas
        // Audio playback is handled by AudioLayerPlayer
        logger.log(Level.FINE, "AudioLayerRenderer: audio layer '${layer.name}' active at ${currentMs}ms")
    }
}
