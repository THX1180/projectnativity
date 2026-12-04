package tv.projectivy.plugin.wallpaperprovider.sample

import android.os.Bundle
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/** Videos that could not be played lately, with the reason. Select one to hide it. */
class ProblemsFragment : PnStepFragment() {

    override fun onCreateGuidance(savedInstanceState: Bundle?): Guidance {
        return Guidance(
            getString(R.string.problems_title),
            getString(R.string.problems_guidance),
            getString(R.string.settings),
            AppCompatResources.getDrawable(requireActivity(), R.drawable.pn_wreath)
        )
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        val known = CatalogRepository.categories(ctx, false).flatMap { it.items }.associateBy { it.id }
        val failed = StreamResolver.failedVideos()
        if (failed.isEmpty()) {
            actions.add(
                GuidedAction.Builder(ctx).id(-1L)
                    .title(R.string.problems_none).description(R.string.problems_none_desc)
                    .multilineDescription(true).build()
            )
            return
        }
        failed.forEachIndexed { index, (id, reason) ->
            val title = known[id]?.title?.takeIf { it.isNotBlank() } ?: "Video $id"
            actions.add(
                GuidedAction.Builder(ctx).id(index.toLong())
                    .title(title)
                    .description("$reason  ·  ${getString(R.string.problems_hide_hint)}")
                    .multilineDescription(true)
                    .build()
            )
        }
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        if (action.id < 0) return
        val failed = StreamResolver.failedVideos()
        val id = failed.getOrNull(action.id.toInt())?.first ?: return
        val ctx = requireContext()
        val item = CatalogRepository.categories(ctx, false).flatMap { it.items }.firstOrNull { it.id == id }
        val key = item?.key() ?: "video:$id"
        PreferencesManager.hiddenItems = PreferencesManager.hiddenItems + key
        // take it off the list
        val remaining = actions.filter { it.id != action.id }
        if (remaining.isEmpty()) {
            actions = listOf(
                GuidedAction.Builder(ctx).id(-1L)
                    .title(R.string.problems_none).description(R.string.problems_hidden_all)
                    .multilineDescription(true).build()
            )
        } else {
            actions = remaining
        }
    }
}
