package tv.projectivy.plugin.wallpaperprovider.sample

import android.os.Bundle
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.app.GuidedStepSupportFragment
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/**
 * Two uses, one screen:
 *  - "The Programme": tick or untick whole collections
 *  - "Browse & Tidy": pick a collection to look at its individual films
 */
class CategoriesFragment : PnStepFragment() {

    private var browse = false
    private var categories: List<CatalogCategory> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be read BEFORE super.onCreate: the base class builds the action list inside it
        browse = arguments?.getBoolean(ARG_BROWSE) ?: false
        super.onCreate(savedInstanceState)
    }

    override fun onCreateGuidance(savedInstanceState: Bundle?): Guidance {
        return Guidance(
            getString(if (browse) R.string.stave_browse else R.string.stave_programme),
            getString(if (browse) R.string.browse_guidance else R.string.programme_guidance),
            getString(R.string.settings),
            AppCompatResources.getDrawable(requireActivity(), R.drawable.pn_wreath)
        )
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        PreferencesManager.init(ctx)
        categories = CatalogRepository.categories(ctx, allowNetwork = false)
        val disabled = PreferencesManager.disabledCategories

        categories.forEachIndexed { index, category ->
            val films = getString(R.string.film_count, category.items.size)
            val description = if (category.description.isBlank()) films else "$films · ${category.description}"
            val builder = GuidedAction.Builder(ctx)
                .id(index.toLong())
                .title(category.name)
                .description(description)
            if (browse) {
                builder.hasNext(true)
            } else {
                builder.checkSetId(GuidedAction.CHECKBOX_CHECK_SET_ID)
                    .checked(category.id !in disabled)
            }
            actions.add(builder.build())
        }
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        val category = categories.getOrNull(action.id.toInt()) ?: return
        if (browse) {
            GuidedStepSupportFragment.add(parentFragmentManager, ItemsFragment.newInstance(category.id))
        } else {
            // The tick on screen has already flipped; save whatever it now shows
            val set = PreferencesManager.disabledCategories.toMutableSet()
            if (action.isChecked) set.remove(category.id) else set.add(category.id)
            PreferencesManager.disabledCategories = set
        }
    }

    companion object {
        private const val ARG_BROWSE = "browse"

        fun newInstance(browse: Boolean) = CategoriesFragment().apply {
            arguments = Bundle().apply { putBoolean(ARG_BROWSE, browse) }
        }
    }
}
