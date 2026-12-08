package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.ImageView

/** The thin double gold frame around the whole screen. It never takes focus or touches. */
class PnFrameView(context: Context) : View(context) {
    private val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = PnLook.GOLD; alpha = 215 }
    private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = PnLook.GOLD; alpha = 125 }

    init {
        isFocusable = false
        isClickable = false
        setLayerType(LAYER_TYPE_HARDWARE, null)   // drawn once, then reused
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        if (w <= 0f) return
        val u = w / 1280f   // the design was drawn on 1280 wide
        outer.strokeWidth = (2f * u).coerceAtLeast(1.5f)
        inner.strokeWidth = (1f * u).coerceAtLeast(1f)
        canvas.drawRoundRect(RectF(18f * u, 18f * u, w - 18f * u, height - 18f * u), 6f * u, 6f * u, outer)
        canvas.drawRoundRect(RectF(26f * u, 26f * u, w - 26f * u, height - 26f * u), 4f * u, 4f * u, inner)
    }
}

/** The bells, bow and holly in the top-left corner. */
object PnCorner {
    /** Width as a share of the screen width (290 of 1280 in the design). */
    const val WIDTH_SHARE = 0.2266f
    /** The picture is about this much taller than wide... measured: 605 / 640 */
    const val ASPECT = 0.945f

    fun create(context: Context): ImageView {
        return ImageView(context).apply {
            setImageResource(R.drawable.pn_corner)
            scaleType = ImageView.ScaleType.FIT_START
            adjustViewBounds = true
            isFocusable = false
            isClickable = false
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    fun widthPx(context: Context): Int = (context.resources.displayMetrics.widthPixels * WIDTH_SHARE).toInt()
    fun heightPx(context: Context): Int = (widthPx(context) * ASPECT).toInt()
}
