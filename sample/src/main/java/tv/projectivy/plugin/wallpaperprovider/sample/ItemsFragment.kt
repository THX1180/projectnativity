package tv.projectivy.plugin.wallpaperprovider.sample

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/** The individual videos of one collection. Untick to hide; in "My Collection", select to remove. */
class ItemsFragment : PnStepFragment() {

    private var category = CatalogCategory()
    private var openMode = false              // OK opens the video instead of hiding or removing it
    private var pendingKey: String? = null     // in "My Collection": the video waiting for a second tap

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

    override fun onCreateActionsStylist(): androidx.leanback.widget.GuidedActionsStylist = PnActionsStylist(bigTitles = true, thumbId = { action ->
            category.items.getOrNull(action.id.toInt())?.takeIf { it.type == "video" }?.id
        })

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

    private fun describe(item: CatalogItem): String =
        if (isMine) "${typeLabel(item)} · ${getString(R.string.tap_to_delete)}" else typeLabel(item)

    private fun setDescription(index: Int, text: String) {
        val action = actions.firstOrNull { it.id == index.toLong() } ?: return
        action.description = text
        val position = actions.indexOf(action)
        if (position >= 0) notifyActionChanged(position)
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        PreferencesManager.init(ctx)
        val hidden = PreferencesManager.hiddenItems

        if (category.items.isNotEmpty()) {
            actions.add(
                GuidedAction.Builder(ctx).id(ID_MODE)
                    .title(R.string.ok_mode).description(modeText()).build()
            )
        }

        category.items.forEachIndexed { index, item ->
            val title = item.title.ifBlank { item.id }
            val builder = GuidedAction.Builder(ctx)
                .id(index.toLong())
                .title(title)
                .description(describe(item))
            if (!isMine) {
                builder.checkSetId(GuidedAction.CHECKBOX_CHECK_SET_ID)
                    .checked(item.key() !in hidden)
            }
            actions.add(builder.build())
        }
    }

    private fun modeText(): String = getString(
        when {
            openMode -> R.string.ok_mode_open
            isMine -> R.string.ok_mode_remove
            else -> R.string.ok_mode_hide
        }
    )

    override fun onGuidedActionClicked(action: GuidedAction) {
        if (action.id == ID_MODE) {
            openMode = !openMode
            // forget a half-finished removal
            val waiting = pendingKey?.let { key -> category.items.indexOfFirst { it.key() == key } } ?: -1
            pendingKey = null
            if (waiting >= 0) setDescription(waiting, describe(category.items[waiting]))
            setDescription(ID_MODE.toInt(), modeText())
            return
        }
        val item = category.items.getOrNull(action.id.toInt()) ?: return
        if (openMode) {
            if (!isMine) {
                // the tick has already flipped on screen: put it back
                action.isChecked = !action.isChecked
                notifyActionChanged(actions.indexOf(action))
            }
            PnOpen.choose(requireContext(), item)
            return
        }
        if (isMine) {
            if (pendingKey == item.key()) {
                // Second tap on the same video: remove it for good
                pendingKey = null
                PreferencesManager.removeUserItem(item.key())
                Toast.makeText(requireContext(), R.string.removed, Toast.LENGTH_SHORT).show()
                actions = actions.filter { it.id != action.id }
            } else {
                // First tap: warn, and reset any other video that was waiting
                val previous = pendingKey?.let { key -> category.items.indexOfFirst { it.key() == key } } ?: -1
                if (previous >= 0) setDescription(previous, describe(category.items[previous]))
                pendingKey = item.key()
                setDescription(action.id.toInt(), getString(R.string.tap_again_to_delete))
            }
        } else {
            val set = PreferencesManager.hiddenItems.toMutableSet()
            if (action.isChecked) set.remove(item.key()) else set.add(item.key())
            PreferencesManager.hiddenItems = set
        }
    }

    companion object {
        private const val ID_MODE = -2L
        private const val ARG_CATEGORY = "category"

        fun newInstance(categoryId: String) = ItemsFragment().apply {
            arguments = Bundle().apply { putString(ARG_CATEGORY, categoryId) }
        }
    }
}
