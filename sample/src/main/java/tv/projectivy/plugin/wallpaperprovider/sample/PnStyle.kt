package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.graphics.Typeface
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
}

class PnGuidanceStylist : GuidanceStylist() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, guidance: Guidance): View {
        val view = super.onCreateView(inflater, container, guidance)
        val ctx = inflater.context
        titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.title(ctx)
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

class PnActionsStylist : GuidedActionsStylist() {
    override fun onBindViewHolder(vh: GuidedActionsStylist.ViewHolder, action: GuidedAction) {
        super.onBindViewHolder(vh, action)
        vh.titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.title(vh.itemView.context)
        }
        vh.descriptionView?.let {
            it.setTextColor(PnLook.PARCHMENT)
            it.typeface = PnLook.bodyItalic(vh.itemView.context)
        }
        // The golden glow that follows the selection
        vh.itemView.background = PnGlisten(vh.itemView.resources.displayMetrics.density)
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
