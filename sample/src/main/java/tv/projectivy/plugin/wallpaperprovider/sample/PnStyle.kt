package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.graphics.Typeface
import android.text.TextPaint
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import androidx.recyclerview.widget.RecyclerView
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

    /** Makes one part of a text (a setting's value, such as "720p · 60fps" or "20") stand out in gold. */
    fun emphasise(full: String, part: String): CharSequence {
        val start = full.indexOf(part)
        if (part.isEmpty() || start < 0) return full
        val end = start + part.length
        val spannable = SpannableString(full)
        spannable.setSpan(ForegroundColorSpan(GOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        spannable.setSpan(StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        spannable.setSpan(RelativeSizeSpan(1.15f), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        return spannable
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
}

/** Keeps a one-line title on one line by shrinking its text only when it would not fit. */
object PnFit {
    private val bases = java.util.WeakHashMap<TextView, Float>()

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
        val paint = TextPaint(tv.paint).apply { textSize = base; typeface = tv.typeface }
        val w = paint.measureText(tv.text?.toString() ?: "")
        val target = if (w > avail) base * avail / w * 0.96f else base
        if (kotlin.math.abs(tv.textSize - target) > 0.5f) tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, target)
    }
}

/** Practical tips that fade in and out in one place, one after the other. */
class PnTipRotator(private val view: TextView, private val tips: List<String>) {
    private val handler = Handler(Looper.getMainLooper())
    private var index = 0
    private var running = false

    private val next = object : Runnable {
        override fun run() {
            if (!running) return
            view.animate().alpha(0f).setDuration(500).withEndAction {
                if (!running) return@withEndAction
                view.text = tips[index % tips.size]
                index++
                view.animate().alpha(1f).setDuration(500).start()
            }.start()
            handler.postDelayed(this, 8000L)
        }
    }

    fun start() {
        if (running || tips.isEmpty()) return
        running = true
        view.text = tips[0]
        view.alpha = 1f
        index = 1
        handler.postDelayed(next, 8000L)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(next)
        view.animate().cancel()
    }
}

class PnGuidanceStylist(private val withTips: Boolean = false) : GuidanceStylist() {
    private var tipView: TextView? = null

    override fun onProvideLayoutId(): Int = R.layout.pn_guidance

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, guidance: Guidance): View {
        val view = super.onCreateView(inflater, container, guidance)
        val ctx = inflater.context
        tipView = view.findViewById(R.id.pn_tip)
        scaleToScreen(view, ctx)
        tipView?.let { tip ->
            if (!withTips) {
                tip.visibility = View.GONE
            } else {
                tip.setTextColor(PnLook.GOLD)
                tip.typeface = PnLook.bodyItalic(ctx)
                val rotator = PnTipRotator(tip, ctx.resources.getStringArray(R.array.pn_tips).toList())
                tip.text = ctx.resources.getStringArray(R.array.pn_tips).firstOrNull() ?: ""
                view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) = rotator.start()
                    override fun onViewDetachedFromWindow(v: View) = rotator.stop()
                })
            }
        }
        titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.title(ctx)
            PnFit.install(it)   // "Projectnativity" must stay on one line
        }
        descriptionView?.let {
            it.setTextColor(PnLook.PARCHMENT)
            it.typeface = PnLook.bodyItalic(ctx)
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
     * Sizes follow the width of the screen (the design was drawn on a 2000 px wide tablet), so the wreath,
     * title, version and quote keep the same proportions and alignment on a TV as on the tablet.
     */
    private fun scaleToScreen(root: View, ctx: Context) {
        val dm = ctx.resources.displayMetrics
        val u = minOf(dm.widthPixels / 2000f, dm.heightPixels / 1125f)
        fun px(v: Float) = (v * u).toInt()
        root.setPaddingRelative(px(85f), 0, px(30f), px(20f))
        iconView?.let { icon ->
            (icon.layoutParams as? ViewGroup.LayoutParams)?.let { lp -> lp.width = px(205f); lp.height = px(205f); icon.layoutParams = lp }
        }
        root.findViewById<View>(R.id.pn_text_column)?.let { col ->
            (col.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp -> lp.marginStart = px(40f); lp.topMargin = px(44f); col.layoutParams = lp }
        }
        titleView?.setTextSize(TypedValue.COMPLEX_UNIT_PX, 54f * u)
        breadcrumbView?.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24f * u)
        descriptionView?.let { it.setTextSize(TypedValue.COMPLEX_UNIT_PX, 29f * u); it.setLineSpacing(10f * u, 1f) }
        tipView?.let { tip ->
            tip.setTextSize(TypedValue.COMPLEX_UNIT_PX, 26f * u)
            tip.setLineSpacing(8f * u, 1f)
            (tip.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp -> lp.topMargin = px(36f); tip.layoutParams = lp }
        }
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
                val parts = listOfNotNull(breadcrumbView, iconView, titleView, descriptionView, tipView).filter { it.visibility == View.VISIBLE && it.height > 0 }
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

class PnActionsStylist(private val marquee: Boolean = false) : GuidedActionsStylist() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup): View {
        val view = super.onCreateView(inflater, container)
        // Keep the rows inside the golden frame: they are cut off at its inner edge while scrolling
        val screenH = inflater.context.resources.displayMetrics.heightPixels
        actionsGridView?.let { grid ->
            val pad = (screenH * 0.06f).toInt()
            grid.setPadding(grid.paddingLeft, pad, grid.paddingRight, pad)
            grid.clipToPadding = true
            grid.itemAnimator = null
        }
        return view
    }

    /** On the long video lists the selected title scrolls from right to left so the whole title can be read. */
    override fun onAnimateItemFocused(vh: GuidedActionsStylist.ViewHolder, focused: Boolean) {
        super.onAnimateItemFocused(vh, focused)
        if (!marquee) return
        vh.titleView?.let { t ->
            if (focused) {
                t.ellipsize = TextUtils.TruncateAt.MARQUEE
                t.marqueeRepeatLimit = -1
                t.isSelected = true
            } else {
                t.isSelected = false
                t.ellipsize = TextUtils.TruncateAt.END
            }
        }
    }

    override fun onBindViewHolder(vh: GuidedActionsStylist.ViewHolder, action: GuidedAction) {
        super.onBindViewHolder(vh, action)
        vh.titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.title(vh.itemView.context)
            if (marquee) {
                it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)   // long video titles: clear size, scrolling when selected
                it.setSingleLine(true)
                it.ellipsize = TextUtils.TruncateAt.END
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
        vh.itemView.background = PnGlisten(vh.itemView.resources.displayMetrics.density)
        // Leanback paints a pale white wash over the focused row; remove it so the text stays readable
        if (Build.VERSION.SDK_INT >= 23) vh.itemView.foreground = null
    }
}

/** Base for every screen of the settings: same Christmas styling everywhere. */
open class PnStepFragment : GuidedStepSupportFragment() {
    /** Front page only: practical tips that fade in and out under the quote. */
    open val showTips: Boolean = false
    /** Long video lists: bigger titles that scroll sideways when selected. */
    open val marqueeTitles: Boolean = false

    override fun onCreateGuidanceStylist(): GuidanceStylist = PnGuidanceStylist(showTips)
    override fun onCreateActionsStylist(): GuidedActionsStylist = PnActionsStylist(marqueeTitles)

    // Instant cuts between pages: the sliding transition made two pages ghost over each other
    override fun onProvideFragmentTransitions() {}

    override fun onResume() {
        super.onResume()
        (activity as? SettingsActivity)?.tidyPages()
    }
}
