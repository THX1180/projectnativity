package tv.projectivy.plugin.wallpaperprovider.sample

import android.graphics.Color
import android.os.Build
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
}

class PnGuidanceStylist : GuidanceStylist() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, guidance: Guidance): View {
        val view = super.onCreateView(inflater, container, guidance)
        titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.SERIF_BOLD
        }
        descriptionView?.let {
            it.setTextColor(PnLook.PARCHMENT)
            it.typeface = PnLook.SERIF_ITALIC
            // never cut the text short with "..."
            it.maxLines = 12
            it.ellipsize = null
        }
        breadcrumbView?.let {
            it.setTextColor(PnLook.HOLLY_RED)
            it.typeface = PnLook.SERIF_BOLD
        }
        return view
    }
}

class PnActionsStylist : GuidedActionsStylist() {
    override fun onBindViewHolder(vh: GuidedActionsStylist.ViewHolder, action: GuidedAction) {
        super.onBindViewHolder(vh, action)
        vh.titleView?.let {
            it.setTextColor(PnLook.GOLD)
            it.typeface = PnLook.SERIF_BOLD
        }
        vh.descriptionView?.let {
            it.setTextColor(PnLook.PARCHMENT)
            it.typeface = PnLook.SERIF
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
