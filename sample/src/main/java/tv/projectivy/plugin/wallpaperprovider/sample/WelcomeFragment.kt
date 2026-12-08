package tv.projectivy.plugin.wallpaperprovider.sample

import android.os.Bundle
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/** Shown once, the first time Projectnativity is opened: three quick steps. */
class WelcomeFragment : PnStepFragment() {

    override fun onCreateGuidance(savedInstanceState: Bundle?): Guidance {
        return Guidance(
            getString(R.string.welcome_title),
            getString(R.string.welcome_guidance),
            "",   // no breadcrumb word on the welcome page
            AppCompatResources.getDrawable(requireActivity(), R.drawable.pn_wreath)
        )
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        val steps = listOf(
            R.string.welcome_step1_title to R.string.welcome_step1,
            R.string.welcome_step2_title to R.string.welcome_step2,
            R.string.welcome_step3_title to R.string.welcome_step3
        )
        steps.forEachIndexed { index, (title, text) ->
            actions.add(
                GuidedAction.Builder(ctx).id(index.toLong())
                    .title(title).description(text).multilineDescription(true).build()
            )
        }
        actions.add(GuidedAction.Builder(ctx).id(BEGIN).title(R.string.welcome_begin).build())
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        if (action.id == BEGIN) parentFragmentManager.popBackStack()
    }

    private companion object {
        const val BEGIN = 99L
    }
}
