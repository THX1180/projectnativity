package tv.projectivy.plugin.wallpaperprovider.sample

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import tv.projectivy.plugin.wallpaperprovider.api.Event
import tv.projectivy.plugin.wallpaperprovider.api.IWallpaperProviderService

/**
 * Every few hours, while the box is online, asks the provider service for a batch exactly like Projectivy does.
 * The service then quietly gathers a fresh batch if the remembered one is getting old,
 * so a complete batch is already waiting the next time Projectivy asks.
 */
class PnRefreshJob : android.app.job.JobService() {

    private var connection: ServiceConnection? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val service = IWallpaperProviderService.Stub.asInterface(binder)
                Thread {
                    try {
                        service.getWallpapers(Event.TimeElapsed)
                        // The box slept, or Projectivy simply has not asked for a long time: its picture may be
                        // stale or frozen. Ask it to fetch the videos again (it then asks us, from memory).
                        PreferencesManager.init(applicationContext)
                        val lastAsk = PreferencesManager.lastProjectivyAsk
                        if (lastAsk > 0L && System.currentTimeMillis() - lastAsk > STALE_MS) {
                            PnWake.tell(applicationContext, "Projectivy had not asked for ${(System.currentTimeMillis() - lastAsk) / 3_600_000L} h")
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Scheduled refresh failed", e)
                    }
                }.start()
                // leave the service running long enough for the quiet gathering to finish
                Handler(Looper.getMainLooper()).postDelayed({ finish(params) }, STAY_MS)
            }

            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        connection = conn
        val intent = Intent(this, WallpaperProviderService::class.java).setAction("tv.projectivy.plugin.WALLPAPER_PROVIDER")
        val ok = try {
            bindService(intent, conn, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            false
        }
        if (!ok) return false
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        release()
        return true   // try again later
    }

    private fun finish(params: JobParameters) {
        release()
        jobFinished(params, false)
    }

    private fun release() {
        connection?.let {
            try { unbindService(it) } catch (_: Exception) {}
        }
        connection = null
    }

    companion object {
        private const val TAG = "PnRefreshJob"
        private const val OLD_JOB_ID = 7301
        private const val JOB_ID = 7302
        private const val STALE_MS = 4L * 60 * 60 * 1000
        private const val STAY_MS = 150_000L
        private const val EVERY_MS = 60L * 60 * 1000

        /**
         * First start only: wakes the provider service for a couple of minutes so it can do its first
         * gathering right away (its own start-up does the work), instead of waiting for Projectivy or the job.
         */
        fun warmUp(context: Context) {
            val app = context.applicationContext
            try {
                PreferencesManager.init(app)
                if (PreferencesManager.initialSyncDone) return
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            try { app.unbindService(this) } catch (_: Exception) {}
                        }, STAY_MS)
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {}
                }
                val intent = Intent(app, WallpaperProviderService::class.java).setAction("tv.projectivy.plugin.WALLPAPER_PROVIDER")
                app.bindService(intent, conn, Context.BIND_AUTO_CREATE)
            } catch (e: Exception) {
                Log.w(TAG, "Could not warm up", e)
            }
        }

        /** Wakes the service for a couple of minutes; its start-up gathers quietly if there is no good batch. */
        fun kickNow(context: Context) {
            val app = context.applicationContext
            try {
                PreferencesManager.init(app)
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            try { app.unbindService(this) } catch (_: Exception) {}
                        }, STAY_MS)
                    }

                    override fun onServiceDisconnected(name: ComponentName?) {}
                }
                val intent = Intent(app, WallpaperProviderService::class.java).setAction("tv.projectivy.plugin.WALLPAPER_PROVIDER")
                app.bindService(intent, conn, Context.BIND_AUTO_CREATE)
            } catch (e: Exception) {
                Log.w(TAG, "Could not start the service", e)
            }
        }

        /** Makes sure the repeating refresh is set up (safe to call as often as you like). */
        fun ensureScheduled(context: Context) {
            try {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                scheduler.cancel(OLD_JOB_ID)   // the old 3-hour job
                if (scheduler.allPendingJobs.any { it.id == JOB_ID }) return
                val job = JobInfo.Builder(JOB_ID, ComponentName(context, PnRefreshJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(EVERY_MS)
                    .setPersisted(true)
                    .build()
                scheduler.schedule(job)
            } catch (e: Exception) {
                Log.w(TAG, "Could not schedule the refresh", e)
            }
        }
    }
}
