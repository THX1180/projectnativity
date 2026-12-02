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
        setContentView(root)

        val fragment: GuidedStepSupportFragment = SettingsFragment()
        if (savedInstanceState == null) {
            GuidedStepSupportFragment.addAsRoot(this, fragment, R.id.pn_container)
        }
    }

    override fun onStart() {
        super.onStart()
        applyAtmosphere()
    }

    /** Switches the snow, slideshow and music on or off to match the setting. */
    fun applyAtmosphere() {
        val mode = PreferencesManager.atmosphere
        atmosphere?.setEffects(mode > 0)
        if (mode > 0 && !slidesRequested) {
            slidesRequested = true
            PnSlides.load(this) { bitmap -> atmosphere?.addSlide(bitmap) }
        }
        if (mode >= 2) PnMusic.start(this) else PnMusic.stop()
    }

    override fun onStop() {
        super.onStop()
        PnMusic.stop()
        atmosphere?.setEffects(false)
        // When leaving the settings, tell Projectivy to gather films again if something changed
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
