package tv.projectivy.plugin.wallpaperprovider.sample

import android.os.Bundle
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/** Questions and answers on how to use Projectnativity. Scroll with the arrow keys; nothing to change here. */
class FaqFragment : PnStepFragment() {

    override fun onCreateActionsStylist(): androidx.leanback.widget.GuidedActionsStylist = PnActionsStylist(wrapTitles = true)

    override fun onCreateGuidance(savedInstanceState: Bundle?): Guidance {
        return Guidance(
            getString(R.string.faq_title),
            getString(R.string.faq_guidance),
            getString(R.string.settings),
            AppCompatResources.getDrawable(requireActivity(), R.drawable.pn_wreath)
        )
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        val questions = resources.getStringArray(R.array.faq_questions)
        val answers = resources.getStringArray(R.array.faq_answers)
        questions.forEachIndexed { index, question ->
            actions.add(
                GuidedAction.Builder(ctx)
                    .id(index.toLong())
                    .title(question)
                    .description(answers.getOrElse(index) { "" })
                    .multilineDescription(true)
                    .build()
            )
        }
    }
}
