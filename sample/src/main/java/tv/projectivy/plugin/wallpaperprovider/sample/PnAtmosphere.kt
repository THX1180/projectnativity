package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The Christmas atmosphere behind the settings: a slow slideshow of the programme's own videos,
 * a dark vignette, and gently falling snow. One light view, about 30 frames a second.
 */
class PnAtmosphereView(context: Context) : View(context) {

    private class Flake(var x: Float, var y: Float, val r: Float, val speed: Float, val phase: Float, val sway: Float)

    private val density = resources.displayMetrics.density
    private val flakes = ArrayList<Flake>()
    private val random = java.util.Random(1225)

    private val slides = ArrayList<Bitmap>()
    private var slideStart = 0L
    private var slideIndex = 0

    private var effectsOn = false
    private var lastFrame = 0L

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scrimPaint = Paint().apply { color = Color.argb(120, 2, 14, 6) }
    private val vignettePaint = Paint()
    private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    private val tick = Runnable { invalidate() }

    // The dark scrim and the vignette never change, so they are painted ONCE into a small picture and then
    // drawn as a single layer, instead of a gradient and a full-screen rectangle on every frame (less work for
    // the box, same look, same snow).
    private var overlayPlain: Bitmap? = null
    private var overlayScrim: Bitmap? = null
    private val overlayPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fullScreen = Rect()

    init {
        isFocusable = false
        isClickable = false
    }

    /** Called on the main thread when another picture is ready. */
    fun addSlide(bitmap: Bitmap) {
        slides.add(bitmap)
        if (slides.size == 1) slideStart = SystemClock.uptimeMillis()
        invalidate()
    }

    val slideCount: Int get() = slides.size

    fun setEffects(on: Boolean) {
        if (on == effectsOn) return
        effectsOn = on
        lastFrame = 0L
        removeCallbacks(tick)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val radius = hypot(w / 2f, h / 2f)
        vignettePaint.shader = RadialGradient(
            w / 2f, h / 2f, radius,
            intArrayOf(Color.TRANSPARENT, Color.argb(40, 2, 14, 6), Color.argb(235, 2, 12, 5)),
            floatArrayOf(0.35f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        fullScreen.set(0, 0, w, h)
        overlayPlain = buildOverlay(w, h, false)
        overlayScrim = buildOverlay(w, h, true)
        flakes.clear()
        repeat(48) {
            val r = (1.2f + random.nextFloat() * 3.2f) * density
            flakes.add(
                Flake(
                    random.nextFloat() * w, random.nextFloat() * h, r,
                    (18f + random.nextFloat() * 38f) * density * (r / (3f * density)).coerceIn(0.6f, 1.4f),
                    random.nextFloat() * 6.28f, (8f + random.nextFloat() * 18f) * density
                )
            )
        }
    }

    private fun buildOverlay(w: Int, h: Int, scrim: Boolean): Bitmap? {
        return try {
            val sw = maxOf(1, w / 4)
            val sh = maxOf(1, h / 4)
            val bmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.scale(sw / w.toFloat(), sh / h.toFloat())
            if (scrim) c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrimPaint)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vignettePaint)
            bmp
        } catch (e: Throwable) {
            null
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (!effectsOn || width == 0) return
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0.033f else ((now - lastFrame) / 1000f).coerceAtMost(0.1f)
        lastFrame = now

        drawSlides(canvas, now)
        val overlay = if (slides.isNotEmpty()) overlayScrim else overlayPlain
        if (overlay != null) canvas.drawBitmap(overlay, null, fullScreen, overlayPaint)
        else canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
        drawSnow(canvas, now, dt)

        removeCallbacks(tick)
        postDelayed(tick, 33)
    }

    private fun drawSlides(canvas: Canvas, now: Long) {
        if (slides.isEmpty()) return
        var elapsed = now - slideStart
        while (elapsed >= SLIDE_MS) {
            slideIndex = (slideIndex + 1) % slides.size
            slideStart += SLIDE_MS
            elapsed -= SLIDE_MS
        }
        val current = slides[slideIndex % slides.size]
        drawOne(canvas, current, 255, 1f + KEN_BURNS * ((elapsed + FADE_MS).toFloat() / (SLIDE_MS + FADE_MS)))
        if (slides.size > 1 && elapsed > SLIDE_MS - FADE_MS) {
            val into = (elapsed - (SLIDE_MS - FADE_MS)).toFloat()
            val next = slides[(slideIndex + 1) % slides.size]
            drawOne(canvas, next, (255 * into / FADE_MS).toInt().coerceIn(0, 255), 1f + KEN_BURNS * (into / (SLIDE_MS + FADE_MS)))
        }
        if (overlayScrim == null) canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
    }

    private fun drawOne(canvas: Canvas, bmp: Bitmap, alpha: Int, zoom: Float) {
        val s = maxOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height) * zoom
        bitmapPaint.alpha = alpha
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(s, s)
        canvas.drawBitmap(bmp, -bmp.width / 2f, -bmp.height / 2f, bitmapPaint)
        canvas.restore()
    }

    private fun drawSnow(canvas: Canvas, now: Long, dt: Float) {
        val seconds = now / 1000f
        for (f in flakes) {
            f.y += f.speed * dt
            if (f.y - f.r > height) {
                f.y = -f.r
                f.x = random.nextFloat() * width
            }
            val x = f.x + sin(seconds * 0.7f + f.phase) * f.sway
            snowPaint.alpha = (110 + (f.r / (4.4f * density)) * 120).toInt().coerceIn(90, 230)
            canvas.drawCircle(x, f.y, f.r, snowPaint)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    companion object {
        private const val SLIDE_MS = 9000L
        private const val FADE_MS = 1800L
        private const val KEN_BURNS = 0.09f
    }
}

/** Fetches a handful of the programme's own video pictures, and keeps them for next time. */
object PnSlides {
    private const val TAG = "PnSlides"
    private val NO_PICTURE = setOf("sjaEjQBJTlg", "j1NXMwV7Dj0", "LQUp0kIabuI", "JmRuJ6MSm-k", "-WtyH9BqSJs")
    @Volatile
    private var running = false

    fun load(context: Context, onSlide: (Bitmap) -> Unit) {
        if (running) return
        running = true
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        Thread {
            try {
                val dir = File(app.filesDir, "slides").apply { mkdirs() }
                val ids = CatalogRepository.categories(app, allowNetwork = false)
                    .flatMap { it.items }
                    .filter { it.type == "video" }
                    // pictures with "4K" printed on them look wrong in the slideshow
                    .filter { !it.title.contains("4k", ignoreCase = true) && it.id !in NO_PICTURE }
                    .map { it.id }
                    .distinct()
                    .shuffled()
                    .take(10)
                for (id in ids) {
                    val file = File(dir, "$id.jpg")
                    val bitmap = (if (file.exists()) BitmapFactory.decodeFile(file.path) else null)
                        ?: download(id, file)
                    if (bitmap != null) main.post { onSlide(bitmap) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Slideshow pictures could not be loaded", e)
            } finally {
                running = false
            }
        }.also {
            it.priority = Thread.MIN_PRIORITY
            it.start()
        }
    }

    private fun download(id: String, file: File): Bitmap? {
        // The big picture if it exists, otherwise the common one with its black bars cropped away
        for ((name, crop) in listOf("maxresdefault" to false, "hqdefault" to true)) {
            try {
                val request = Request.Builder().url("https://i.ytimg.com/vi/$id/$name.jpg").build()
                val bytes = Http.client.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) null else r.body?.bytes()
                } ?: continue
                var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                if (crop && bmp.height > 100) {
                    val bar = bmp.height / 8
                    bmp = Bitmap.createBitmap(bmp, 0, bar, bmp.width, bmp.height - 2 * bar)
                }
                if (bmp.width > 960) {
                    bmp = Bitmap.createScaledBitmap(bmp, 960, bmp.height * 960 / bmp.width, true)
                }
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                return bmp
            } catch (e: Exception) {
                Log.w(TAG, "Picture for $id failed", e)
            }
        }
        return null
    }
}
