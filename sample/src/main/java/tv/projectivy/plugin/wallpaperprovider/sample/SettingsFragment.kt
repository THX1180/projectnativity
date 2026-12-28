package tv.projectivy.plugin.wallpaperprovider.sample

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.leanback.app.GuidedStepSupportFragment
import androidx.leanback.widget.GuidanceStylist.Guidance
import androidx.leanback.widget.GuidedAction

/** The front page of the settings. */
class SettingsFragment : PnStepFragment() {

    override fun onCreateGuidance(savedInstanceState: Bundle?): Guidance {
        // Short tips fade in and out where the last line of the text used to stand
        (guidanceStylist as? PnGuidanceStylist)?.tips = resources.getStringArray(R.array.front_tips).toList()
        return Guidance(
            getString(R.string.plugin_name),
            "v${BuildConfig.VERSION_NAME}\n\n${getString(R.string.plugin_description)}",
            "",   // no breadcrumb word on the front page
            AppCompatResources.getDrawable(requireActivity(), R.drawable.pn_wreath)
        )
    }

    override fun onCreateActions(actions: MutableList<GuidedAction>, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        PreferencesManager.init(ctx)

        actions.add(
            GuidedAction.Builder(ctx).id(ID_PROGRAMME)
                .title(R.string.stave_programme).description(R.string.stave_programme_desc)
                .hasNext(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_BROWSE)
                .title(R.string.stave_browse).description(R.string.stave_browse_desc)
                .hasNext(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_ADD)
                .title(R.string.stave_add).description(R.string.stave_add_desc)
                .editDescription("")
                .descriptionEditable(true)
                .descriptionInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
                .build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_QUALITY)
                .title(R.string.stave_quality).description(qualityText()).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_ORDER)
                .title(R.string.stave_order).description(orderText()).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_COUNT)
                .title(R.string.stave_count).description(countText()).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_REFRESH)
                .title(R.string.stave_refresh).description(R.string.stave_refresh_desc).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_ATMOS)
                .title(R.string.stave_atmosphere).description(atmosphereText())
                .multilineDescription(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_SKIP)
                .title(R.string.stave_skip).description(skipText())
                .multilineDescription(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_PROBLEMS)
                .title(R.string.stave_problems).description(R.string.stave_problems_desc)
                .hasNext(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_FAQ)
                .title(R.string.stave_faq).description(R.string.stave_faq_desc)
                .hasNext(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_BACKUP)
                .title(R.string.stave_backup).description(R.string.stave_backup_desc)
                .multilineDescription(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_RESTORE)
                .title(R.string.stave_restore).description(R.string.stave_restore_desc)
                .multilineDescription(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_REPORT)
                .title(R.string.stave_report).description(reportText())
                .multilineDescription(true).build()
        )
        actions.add(
            GuidedAction.Builder(ctx).id(ID_CATALOG_URL)
                .title(R.string.stave_catalog)
                .description(PreferencesManager.catalogUrl)
                .editDescription(PreferencesManager.catalogUrl)
                .descriptionEditable(true)
                .descriptionInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
                .build()
        )
    }

    private fun skipText(): CharSequence {
        val s = PreferencesManager.skipIntroSeconds
        return if (s == 0) {
            val v = getString(R.string.skip_off)
            PnLook.highlight(getString(R.string.stave_skip_off, v), v)
        } else {
            val v = getString(R.string.skip_seconds, s)
            PnLook.highlight(getString(R.string.stave_skip_on, v), v)
        }
    }

    private fun qualityText(): CharSequence {
        val v = "${PreferencesManager.maxHeight}p · ${PreferencesManager.maxFps}fps"
        return PnLook.highlight(getString(R.string.stave_quality_desc, v), v)
    }
    private fun countText(): CharSequence {
        val v = PreferencesManager.itemsPerGathering.toString()
        return PnLook.highlight(getString(R.string.stave_count_desc, v), v)
    }

    private fun atmosphereText(): String =
        getString(if (PreferencesManager.atmosphere > 0) R.string.atmosphere_on else R.string.atmosphere_off)

    private fun reportText(): String {
        val report = PreferencesManager.lastReport.ifBlank { getString(R.string.report_none) }
        val crash = PnCrashNote.read(requireContext())
        val wake = PreferencesManager.wakeLog
        val diary = if (wake.isNotBlank()) "Diary: $wake" else null
        return listOfNotNull(crash, diary, report).joinToString("\n")
    }

    private fun orderText(): String =
        getString(if (PreferencesManager.shuffle) R.string.order_shuffle else R.string.order_in_order)

    private fun toast(resId: Int, vararg args: Any) {
        Toast.makeText(requireContext(), getString(resId, *args), Toast.LENGTH_LONG).show()
    }

    private fun updateDescription(id: Long, text: CharSequence) {
        findActionById(id)?.description = text
        val position = findActionPositionById(id)
        if (position >= 0) notifyActionChanged(position)
    }

    override fun onGuidedActionClicked(action: GuidedAction) {
        when (action.id) {
            ID_PROGRAMME -> GuidedStepSupportFragment.add(parentFragmentManager, CategoriesFragment.newInstance(false))
            ID_BROWSE -> GuidedStepSupportFragment.add(parentFragmentManager, CategoriesFragment.newInstance(true))
            ID_FAQ -> GuidedStepSupportFragment.add(parentFragmentManager, FaqFragment())
            ID_PROBLEMS -> GuidedStepSupportFragment.add(parentFragmentManager, ProblemsFragment())
            ID_QUALITY -> {
                val options = listOf(480 to 30, 720 to 30, 720 to 60, 1080 to 30, 1080 to 60)
                val now = PreferencesManager.maxHeight to PreferencesManager.maxFps
                val next = options[(options.indexOf(now) + 1) % options.size]
                PreferencesManager.maxHeight = next.first
                PreferencesManager.maxFps = next.second
                updateDescription(ID_QUALITY, qualityText())
            }
            ID_COUNT -> {
                val options = listOf(6, 10, 20, 30)
                val next = options[(options.indexOf(PreferencesManager.itemsPerGathering) + 1) % options.size]
                PreferencesManager.itemsPerGathering = next
                updateDescription(ID_COUNT, countText())
            }
            ID_SKIP -> {
                val options = listOf(0, 30, 60, 90, 120, 180)
                val at = options.indexOf(PreferencesManager.skipIntroSeconds)
                PreferencesManager.skipIntroSeconds = options[(at + 1) % options.size]
                LinkCache.clear()   // remembered links belong to the old choice
                if (PreferencesManager.skipIntroSeconds == 0) PnHls.clearAll()
                updateDescription(ID_SKIP, skipText())
            }
            ID_ORDER -> {
                PreferencesManager.shuffle = !PreferencesManager.shuffle
                updateDescription(ID_ORDER, orderText())
            }
            ID_ATMOS -> {
                // on <-> off
                PreferencesManager.atmosphere = if (PreferencesManager.atmosphere > 0) 0 else 1
                updateDescription(ID_ATMOS, atmosphereText())
                (activity as? SettingsActivity)?.applyAtmosphere()
            }
            ID_REPORT -> {
                // Forget everything old (failures, pauses, remembered links and batch) and try again from scratch
                val appContext = requireContext().applicationContext
                PnCrashNote.clear(appContext)
                toast(R.string.reset_retry)
                Thread {
                    StreamResolver.resetAll()
                    LinkCache.clear()
                    BatchMemory.clear(appContext)
                    val running = WallpaperProviderService.instance
                    if (running != null) running.refreshInBackground() else PnRefreshJob.kickNow(appContext)
                }.start()
                updateDescription(ID_REPORT, reportText())
            }
            ID_BACKUP -> {
                val appContext = requireContext().applicationContext
                val host = activity
                Thread {
                    val where = PnBackup.save(appContext)
                    host?.runOnUiThread {
                        Toast.makeText(
                            appContext,
                            if (where != null) appContext.getString(R.string.backup_saved, where) else appContext.getString(R.string.backup_failed),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }.start()
            }
            ID_RESTORE -> pickBackupFile()
            ID_REFRESH -> {
                toast(R.string.refreshing)
                val appContext = requireContext().applicationContext
                val host = activity
                Thread {
                    val ok = CatalogRepository.refresh(appContext)
                    if (ok) PreferencesManager.dirty = true
                    host?.runOnUiThread {
                        Toast.makeText(
                            appContext,
                            if (ok) R.string.refreshed else R.string.refresh_failed,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }.start()
            }
        }
    }

    /** Opens the box's file picker; where there is none, the copy the app saved itself is used. */
    @Suppress("DEPRECATION")
    private fun pickBackupFile() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(intent, REQ_RESTORE)
        } catch (e: Exception) {
            restoreFrom(PnBackup.readSaved(requireContext()))
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_RESTORE || resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        val text = try {
            requireContext().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            null
        }
        restoreFrom(text)
    }

    private fun restoreFrom(text: String?) {
        if (text == null) {
            toast(R.string.restore_none)
            return
        }
        if (!PnBackup.restore(text)) {
            toast(R.string.restore_failed)
            return
        }
        updateDescription(ID_QUALITY, qualityText())
        updateDescription(ID_ORDER, orderText())
        updateDescription(ID_COUNT, countText())
        updateDescription(ID_ATMOS, atmosphereText())
        (activity as? SettingsActivity)?.applyAtmosphere()
        toast(R.string.restore_done)
    }

    // Called when the user finishes typing into one of the editable lines
    override fun onGuidedActionEditedAndProceed(action: GuidedAction): Long {
        val typed = action.editDescription?.toString().orEmpty()
        when (action.id) {
            ID_ADD -> {
                action.editDescription = ""
                updateDescription(ID_ADD, getString(R.string.stave_add_desc))
                addFromText(typed)
            }
            ID_CATALOG_URL -> {
                PreferencesManager.catalogUrl = typed
                val shown = PreferencesManager.catalogUrl
                action.editDescription = shown
                updateDescription(ID_CATALOG_URL, shown)
            }
        }
        return GuidedAction.ACTION_ID_CURRENT
    }

    private fun addFromText(typed: String) {
        val item = LinkParser.parse(typed)
        if (item == null) {
            toast(R.string.add_failed)
            return
        }
        if (!PreferencesManager.addUserItem(item)) {
            toast(R.string.add_duplicate)
            return
        }
        toast(R.string.add_done)
        // Look up a friendly title in the background so the list reads nicely
        if (item.title.isBlank()) {
            Thread {
                StreamResolver.fetchTitle(item)?.let { PreferencesManager.setUserItemTitle(item.key(), it) }
            }.start()
        }
    }

    companion object {
        private const val ID_PROGRAMME = 1L
        private const val ID_BROWSE = 2L
        private const val ID_ADD = 3L
        private const val ID_QUALITY = 4L
        private const val ID_COUNT = 5L
        private const val ID_REFRESH = 6L
        private const val ID_CATALOG_URL = 7L
        private const val ID_ORDER = 8L
        private const val ID_SOLO = 9L
        private const val ID_REPORT = 10L
        private const val ID_ATMOS = 11L
        private const val ID_FAQ = 12L
        private const val ID_PROBLEMS = 13L
        private const val ID_BACKUP = 14L
        private const val ID_SKIP = 16L
        private const val ID_RESTORE = 15L
        private const val REQ_RESTORE = 4711
    }
}
