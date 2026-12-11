package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.leanback.app.GuidedStepSupportFragment
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperProviderContract

class SettingsActivity : FragmentActivity() {

    private var atmosphere: PnAtmosphereView? = null
    private var slidesRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PnCrashNote.install(this)
        PreferencesManager.init(this)

        if (!packageManager.isApplicationInstalled(PROJECTIVY_PACKAGE_ID)) {
            Toast.makeText(this, R.string.projectivy_not_installed, Toast.LENGTH_LONG).show()
        }

        // Layer one: the snow, slideshow and vignette. Layer two: the settings list on top.
        val root = FrameLayout(this)
        val backdrop = PnAtmosphereView(this)
        atmosphere = backdrop
        root.addView(backdrop, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val container = FrameLayout(this).apply { id = R.id.pn_container }
        root.addView(container, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        // Layer three: the gold frame and the corner decoration (look only, never focused)
        root.addView(PnFrameView(this), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val cornerWidth = PnCorner.widthPx(this)
        root.addView(PnCorner.create(this), FrameLayout.LayoutParams(cornerWidth, PnCorner.heightPx(this)).apply {
            leftMargin = (cornerWidth * 0.03f).toInt()
            topMargin = (cornerWidth * 0.015f).toInt()
        })
        setContentView(root)

        // Only the newest page may be visible; the ones beneath it are hidden so they cannot ghost through
        supportFragmentManager.addOnBackStackChangedListener { root.post { tidyPages() } }

        val fragment: GuidedStepSupportFragment = SettingsFragment()
        if (savedInstanceState == null) {
            GuidedStepSupportFragment.addAsRoot(this, fragment, R.id.pn_container)
            if (!PreferencesManager.welcomed) {
                PreferencesManager.welcomed = true
                root.post { GuidedStepSupportFragment.add(supportFragmentManager, WelcomeFragment(), R.id.pn_container) }
            }
        }
        PnRefreshJob.ensureScheduled(this)
        PnRefreshJob.warmUp(this)   // first start only: starts the first gathering in the background
    }

    /** Hides every settings page except the top one. */
    fun tidyPages() {
        val pages = supportFragmentManager.fragments.filterIsInstance<PnStepFragment>().filter { it.isAdded }
        val top = pages.lastOrNull()
        for (page in pages) {
            page.view?.visibility = if (page === top) android.view.View.VISIBLE else android.view.View.INVISIBLE
        }
    }

    override fun onStart() {
        super.onStart()
        applyAtmosphere()
    }

    /** Switches the snow and slideshow on or off to match the setting. */
    fun applyAtmosphere() {
        val mode = PreferencesManager.atmosphere
        atmosphere?.setEffects(mode > 0)
        if (mode > 0 && !slidesRequested) {
            slidesRequested = true
            PnSlides.load(this) { bitmap -> atmosphere?.addSlide(bitmap) }
        }
    }

    override fun onStop() {
        super.onStop()
        atmosphere?.setEffects(false)
        // When leaving the settings, tell Projectivy to gather videos again if something changed
        if (PreferencesManager.dirty) {
            PreferencesManager.dirty = false
            requestWallpaperUpdate()
        }
    }

    // Tells Projectivy that it needs to request new wallpapers because the settings have changed
    fun requestWallpaperUpdate() {
        val intent = Intent(WallpaperProviderContract.ACTION_WALLPAPER_PROVIDER_UPDATED).apply {
            `package` = PROJECTIVY_PACKAGE_ID
            putExtra(WallpaperProviderContract.EXTRA_PROVIDER_ID, getString(R.string.plugin_uuid))
            putExtra(WallpaperProviderContract.EXTRA_UPDATE_REASON, WallpaperProviderContract.UpdateReason.PREFS_CHANGED)
        }
        sendBroadcast(intent)
    }

    private fun PackageManager.isApplicationInstalled(packageName: String): Boolean {
        return try {
            getApplicationInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    companion object {
        private const val PROJECTIVY_PACKAGE_ID = "com.spocky.projengmenu"
    }
}
