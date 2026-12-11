package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import android.widget.TextView
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.res.ResourcesCompat
import androidx.leanback.app.GuidedStepSupportFragment
import androidx.leanback.widget.GuidanceStylist
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction
import androidx.leanback.widget.GuidedActionsStylist

/** The Dickensian palette: candle gold, warm parchment and holly red. */
object PnLook {
    val GOLD: Int = Color.parseColor("#F2CF7A")
    val PARCHMENT: Int = Color.parseColor("#F4E9CD")
    val HOLLY_RED: Int = Color.parseColor("#E5534B")
    val SERIF: Typeface = Typeface.create("serif", Typeface.NORMAL)
    val SERIF_BOLD: Typeface = Typeface.create("serif", Typeface.BOLD)
    val SERIF_ITALIC: Typeface = Typeface.create("serif", Typeface.ITALIC)

    /**
     * Optional storybook fonts. Put font files named pn_title.ttf, pn_body.ttf and pn_body_italic.ttf
     * in sample/src/main/res/font/ and they are used automatically; without them the plain serif is used.
     */
    private fun font(context: Context, name: String, fallback: Typeface): Typeface {
        return try {
            val id = context.resources.getIdentifier(name, "font", context.packageName)
            if (id == 0) fallback else (ResourcesCompat.getFont(context, id) ?: fallback)
        } catch (e: Exception) {
            fallback
        }
    }

    @Volatile private var cache: Triple<Typeface, Typeface, Typeface>? = null
    private fun fonts(context: Context): Triple<Typeface, Typeface, Typeface> {
        cache?.let { return it }
        val app = context.applicationContext
        val made = Triple(
            font(app, "pn_title", SERIF_BOLD),
            font(app, "pn_body", SERIF),
            font(app, "pn_body_italic", SERIF_ITALIC)
        )
        cache = made
        return made
    }
    fun title(context: Context): Typeface = fonts(context).first
    fun body(context: Context): Typeface = fonts(context).second
    fun bodyItalic(context: Context): Typeface = fonts(context).third

    /** The part of a line that is a setting value: gold (same as the staves) and bold. */
    fun highlight(text: String, part: String): CharSequence {
        val s = android.text.SpannableString(text)
        val i = text.indexOf(part)
        if (i >= 0) {
            val end = i + part.length
            s.setSpan(android.text.style.ForegroundColorSpan(GOLD), i, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(android.text.style.StyleSpan(Typeface.BOLD), i, end, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return s
    }
}

/** Keeps a one-line title on one line by shrinking its text only when it would not fit. */
object PnFit {
    private val bases = java.util.WeakHashMap<TextView, Float>()
    private val measurer = TextPaint()   // one reusable paint (main thread only) instead of a new one per row

    /** Only ever shrinks: the size the view had when first seen stays the maximum. */
    fun install(tv: TextView) {
        val firstTime = bases[tv] == null
        if (firstTime) bases[tv] = tv.textSize
        tv.maxLines = 1
        tv.ellipsize = null
        if (firstTime) {
            tv.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> fit(v as TextView) }
        }
        fit(tv)
        tv.post { fit(tv) }
    }

    private fun fit(tv: TextView) {
        val base = bases[tv] ?: return
        val avail = tv.width - tv.compoundPaddingLeft - tv.compoundPaddingRight
        if (avail <= 0) return
        val paint = measurer.apply { set(tv.paint); textSize = base; typeface = tv.typeface }
        val w = paint.measureText(tv.text?.toString() ?: "")
        val target = if (w > avail) base * avail / w * 0.96f else base
        if (kotlin.math.abs(tv.textSize - target) > 0.5f) tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, target)
    }
}

class PnGuidanceStylist : GuidanceStylist() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, guidance: Guidance): View {
        val view = super.onCreateView(inflater, container, guidance)
        val ctx = inflater.context
        titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.title(ctx)
            PnFit.install(it)   // "Projectnativity" must stay on one line
        }
        descriptionView?.let {
            it.setTextColor(PnLook.PARCHMENT)
            it.typeface = PnLook.bodyItalic(ctx)
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            // never cut the text short with "..."
            it.maxLines = 12
            it.ellipsize = null
        }
        breadcrumbView?.let {
            it.setTextColor(PnLook.HOLLY_RED)
            it.typeface = PnLook.title(ctx)
        }
        keepBelowCorner(view)
        return view
    }

    /**
     * The bells-and-bow corner sits over the top-left of the screen. Once the left panel is laid out,
     * slide it down just far enough to clear the corner, but never so far that its end leaves the screen.
     */
    private fun keepBelowCorner(view: View) {
        view.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or2: Int, ob: Int) {
                val ctx = v.context
                val screenH = ctx.resources.displayMetrics.heightPixels
                // Where the real content (breadcrumb, wreath, title, text) starts and ends, ignoring empty space
                val parts = listOfNotNull(breadcrumbView, iconView, titleView, descriptionView).filter { it.visibility == View.VISIBLE && it.height > 0 }
                if (parts.isEmpty()) return
                val pos = IntArray(2)
                var top = Int.MAX_VALUE
                var bottom = Int.MIN_VALUE
                for (p in parts) {
                    p.getLocationOnScreen(pos)
                    top = minOf(top, pos[1])
                    bottom = maxOf(bottom, pos[1] + p.height)
                }
                val shifted = v.translationY.toInt()
                top -= shifted
                bottom -= shifted
                val clearTo = (PnCorner.heightPx(ctx) * 0.82f).toInt()   // the corner's lower leaves reach about here
                val wanted = clearTo - top
                val room = screenH - (screenH * 0.04f).toInt() - bottom
                val shift = wanted.coerceAtLeast(0).coerceAtMost(room.coerceAtLeast(0)).toFloat()
                if (kotlin.math.abs(v.translationY - shift) > 1f) v.translationY = shift
            }
        })
    }
}

class PnActionsStylist(private val bigTitles: Boolean = false) : GuidedActionsStylist() {
    private companion object {
        const val BIG_TITLE_SP = 17f          // video list titles; raise or lower here
        const val SCROLL_DELAY_MS = 1800L     // wait before a selected title starts to scroll
        const val SCROLL_DP_PER_SEC = 70f     // how fast it glides
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup): View {
        val view = super.onCreateView(inflater, container)
        // Keep the rows inside the golden frame: they are cut off at its inner edge while scrolling
        val screenH = inflater.context.resources.displayMetrics.heightPixels
        actionsGridView?.let { grid ->
            val pad = (screenH * 0.06f).toInt()
            grid.setPadding(grid.paddingLeft, pad, grid.paddingRight, pad)
            grid.clipToPadding = true
            grid.setItemViewCacheSize(12)   // keeps a few more rows ready while scrolling
        }
        return view
    }

    // Per row: the waiting start and the running scroll. Kept apart from the text view's own marquee on purpose.
    private val pending = java.util.WeakHashMap<View, Runnable>()
    private val scrolls = java.util.WeakHashMap<View, android.animation.ValueAnimator>()

    private fun stopScroll(row: View, title: TextView) {
        try {
            pending.remove(row)?.let { title.removeCallbacks(it) }
            val running = scrolls.remove(row)
            running?.cancel()
            if (running != null || title.scrollX != 0) title.scrollTo(0, 0)
            if (running != null) title.setHorizontallyScrolling(false)
            if (title.ellipsize != android.text.TextUtils.TruncateAt.END) title.ellipsize = android.text.TextUtils.TruncateAt.END
        } catch (e: Exception) {
            android.util.Log.w("PnStyle", "stopScroll", e)
        }
    }

    private fun startScroll(row: View, title: TextView) {
        try {
            val text = title.text?.toString().orEmpty()
            val avail = title.width - title.compoundPaddingLeft - title.compoundPaddingRight
            if (text.isEmpty() || avail <= 0) return
            val textWidth = title.paint.measureText(text)
            val distance = textWidth - avail
            if (distance <= 0f) return                    // it fits: nothing to scroll
            title.ellipsize = null                        // show the whole line, the view clips it
            title.setHorizontallyScrolling(true)
            val density = title.resources.displayMetrics.density
            val travelMs = (distance / (SCROLL_DP_PER_SEC * density) * 1000f).toLong().coerceAtLeast(800L)
            // a short rest at each end, a steady right-to-left glide in between
            val total = (travelMs / 0.7f).toLong()
            val animator = android.animation.ValueAnimator.ofFloat(0f, distance).apply {
                duration = total
                repeatCount = android.animation.ValueAnimator.INFINITE
                interpolator = android.animation.TimeInterpolator { t -> ((t - 0.15f) / 0.7f).coerceIn(0f, 1f) }
                addUpdateListener { title.scrollTo((it.animatedValue as Float).toInt(), 0) }
            }
            scrolls[row] = animator
            animator.start()
        } catch (e: Exception) {
            android.util.Log.w("PnStyle", "startScroll", e)
        }
    }

    /**
     * Video lists: once a row has been selected for a moment, its title glides from right to left
     * so the whole title can be read; when the selection moves on it goes back to "...".
     */
    override fun onAnimateItemFocused(vh: GuidedActionsStylist.ViewHolder, focused: Boolean) {
        super.onAnimateItemFocused(vh, focused)
        if (!bigTitles) return
        try {
            val title = vh.titleView ?: return
            val row = vh.itemView
            stopScroll(row, title)
            if (focused) {
                val start = Runnable { startScroll(row, title) }
                pending[row] = start
                title.postDelayed(start, SCROLL_DELAY_MS)
            }
        } catch (e: Exception) {
            android.util.Log.w("PnStyle", "focus", e)
        }
    }

    override fun onBindViewHolder(vh: GuidedActionsStylist.ViewHolder, action: GuidedAction) {
        super.onBindViewHolder(vh, action)
        vh.titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.title(vh.itemView.context)
            if (bigTitles) {
                // Video lists: long titles get two lines at a comfortable size instead of shrinking
                it.setTextSize(TypedValue.COMPLEX_UNIT_SP, BIG_TITLE_SP)
                it.maxLines = 1
                stopScroll(vh.itemView, it)   // a recycled row starts quiet: cut off with "..." until it is selected
            } else {
                PnFit.install(it)   // long titles shrink a little instead of being cut off
            }
        }
        vh.descriptionView?.let {
            it.setTextColor(PnLook.PARCHMENT)
            it.typeface = PnLook.bodyItalic(vh.itemView.context)
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)   // bigger for reading from the sofa
        }
        // The golden glow that follows the selection
        // (made once per row and reused, so scrolling does not build a new one for every row it shows)
        if (vh.itemView.background !is PnGlisten) {
            vh.itemView.background = PnGlisten(vh.itemView.resources.displayMetrics.density)
        }
        // Leanback paints a pale white wash over the focused row; remove it so the text stays readable
        if (Build.VERSION.SDK_INT >= 23) vh.itemView.foreground = null
    }
}

/** Base for every screen of the settings: same Christmas styling everywhere. */
open class PnStepFragment : GuidedStepSupportFragment() {
    override fun onCreateGuidanceStylist(): GuidanceStylist = PnGuidanceStylist()
    override fun onCreateActionsStylist(): GuidedActionsStylist = PnActionsStylist()

    // Instant cuts between pages: the sliding transition made two pages ghost over each other
    override fun onProvideFragmentTransitions() {}

    override fun onResume() {
        super.onResume()
        (activity as? SettingsActivity)?.tidyPages()
    }
}
