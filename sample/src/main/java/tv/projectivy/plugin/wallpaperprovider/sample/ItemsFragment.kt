package tv.projectivy.plugin.wallpaperprovider.sample

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/** The individual films of one collection. Untick to hide; in "My Collection", select to remove. */
class ItemsFragment : PnStepFragment() {

    private var category = CatalogCategory()

    private val isMine: Boolean
        get() = category.id == CatalogRepository.MINE_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must be done BEFORE super.onCreate: the base class builds the action list inside it
        PreferencesManager.init(requireContext())
        val id = arguments?.getString(ARG_CATEGORY)
        category = CatalogRepository.categories(requireContext(), allowNetwork = false)
            .firstOrNull { it.id == id } ?: CatalogCategory()
        super.onCreate(savedInstanceState)
    }

    override fun onCreateGuidance(savedInstanceState: Bundle?): Guidance {
        return Guidance(
            category.name,
            getString(if (isMine) R.string.mine_guidance else R.string.items_guidance),
            getString(R.string.stave_browse),
            AppCompatResources.getDrawable(requireActivity(), R.drawable.pn_wreath)
        )
    }

    private fun typeLabel(item: CatalogItem): String = getString(
        when (item.type) {
            "playlist" -> R.string.type_playlist
            "search" -> R.string.type_search
            else -> R.string.type_video
        }
    )

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        PreferencesManager.init(ctx)
        val hidden = PreferencesManager.hiddenItems

        category.items.forEachIndexed { index, item ->
            val title = item.title.ifBlank { item.id }
            val builder = GuidedAction.Builder(ctx)
                .id(index.toLong())
                .title(title)
                .description(typeLabel(item))
            if (!isMine) {
                builder.checkSetId(GuidedAction.CHECKBOX_CHECK_SET_ID)
                    .checked(item.key() !in hidden)
            }
            actions.add(builder.build())
        }
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        val item = category.items.getOrNull(action.id.toInt()) ?: return
        if (isMine) {
            PreferencesManager.removeUserItem(item.key())
            Toast.makeText(requireContext(), R.string.removed, Toast.LENGTH_SHORT).show()
            actions = actions.filter { it.id != action.id }
        } else {
            val set = PreferencesManager.hiddenItems.toMutableSet()
            if (action.isChecked) set.remove(item.key()) else set.add(item.key())
            PreferencesManager.hiddenItems = set
        }
    }

    companion object {
        private const val ARG_CATEGORY = "category"

        fun newInstance(categoryId: String) = ItemsFragment().apply {
            arguments = Bundle().apply { putString(ARG_CATEGORY, categoryId) }
        }
    }
}
