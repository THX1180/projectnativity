package tv.projectivy.plugin.wallpaperprovider.sample

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.sin

/**
 * The golden glow behind the option you are on: a warm gold wash, a bright edge,
 * a sheen of light that sweeps across now and then, and a few twinkling glints.
 * Invisible until the row has focus. With the atmosphere switched off it is a plain gold wash.
 */
class PnGlisten(private val density: Float) : Drawable() {

    private var focused = false
    private var start = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val rect = RectF()
    private val clip = Path()
    private val matrix = Matrix()

    private val washPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(160, 4, 30, 14) }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PnLook.GOLD }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFF6D0")
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.6f * density
    }
    private var sheenShader: Shader? = null
    private var sheenWidth = 0f

    private val glints = floatArrayOf(0.18f, 0.42f, 0.67f, 0.88f)
    private val glintPhase = floatArrayOf(0f, 1.7f, 3.1f, 4.6f)

    private val tick = object : Runnable {
        override fun run() {
            if (!focused || callback == null) return
            invalidateSelf()
            handler.postDelayed(this, 40)
        }
    }

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        val nowFocused = state.contains(android.R.attr.state_focused)
        if (nowFocused == focused) return false
        focused = nowFocused
        if (focused) {
            start = SystemClock.uptimeMillis()
            handler.removeCallbacks(tick)
            if (fancy()) handler.post(tick)
        } else {
            handler.removeCallbacks(tick)
        }
        invalidateSelf()
        return true
    }

    private fun fancy(): Boolean = try {
        PreferencesManager.atmosphere > 0
    } catch (e: Exception) {
        true
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        rect.set(bounds)
        val radius = max(6f * density, bounds.height() * 0.12f)
        clip.reset()
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
        washPaint.shader = LinearGradient(
            rect.left, 0f, rect.right, 0f,
            intArrayOf(Color.argb(70, 242, 207, 122), Color.argb(34, 242, 207, 122), Color.argb(10, 242, 207, 122)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        sheenWidth = max(60f * density, rect.width() * 0.22f)
        sheenShader = LinearGradient(
            0f, 0f, sheenWidth, 0f,
            intArrayOf(Color.TRANSPARENT, Color.argb(120, 255, 244, 200), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        sheenPaint.shader = sheenShader
    }

    override fun draw(canvas: Canvas) {
        if (!focused || rect.isEmpty) return
        val radius = max(6f * density, rect.height() * 0.12f)
        canvas.drawRoundRect(rect, radius, radius, basePaint)
        canvas.drawRoundRect(rect, radius, radius, washPaint)
        // bright gold edge on the left
        canvas.drawRoundRect(rect.left, rect.top + 3 * density, rect.left + 3.5f * density, rect.bottom - 3 * density, 2f * density, 2f * density, edgePaint)
        if (!fancy()) return

        val t = (SystemClock.uptimeMillis() - start) / 1000f
        // a sheen of light that sweeps across, then rests, then sweeps again
        val cycle = (t % 3.2f) / 1.1f
        if (cycle in 0f..1f) {
            val x = rect.left - sheenWidth + cycle * (rect.width() + sheenWidth)
            matrix.setTranslate(x, 0f)
            sheenShader?.setLocalMatrix(matrix)
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawRect(rect, sheenPaint)
            canvas.restore()
        }
        // twinkling glints
        for (i in glints.indices) {
            val a = (sin(t * 2.4f + glintPhase[i]) + 1f) / 2f
            if (a < 0.35f) continue
            val cx = rect.left + rect.width() * glints[i]
            val cy = rect.top + rect.height() * (0.3f + 0.4f * ((i * 37) % 10) / 10f)
            val size = (2f + 5f * a) * density
            glintPaint.alpha = (60 + 190 * a).toInt().coerceIn(0, 255)
            canvas.drawLine(cx - size, cy, cx + size, cy, glintPaint)
            canvas.drawLine(cx, cy - size, cx, cy + size, glintPaint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
