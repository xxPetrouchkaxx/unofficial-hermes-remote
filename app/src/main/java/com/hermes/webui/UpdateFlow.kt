package com.hermes.webui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.util.concurrent.Executor

/** Asks GitHub for a newer release, shows the dialogs, downloads, verifies and hands the APK to the installer. */
class UpdateFlow(private val activity: AppCompatActivity, private val executor: Executor) {

    companion object {
        private const val PREFS = "updates"
        private const val KEY_AUTO = "auto"
        private const val KEY_LAST = "last_check"
        private const val DAY_MS = 24L * 60 * 60 * 1000

        /** A debug build cannot update from a release (different signing key), unless it is pointed at a test server. */
        val available: Boolean get() = !BuildConfig.DEBUG || BuildConfig.UPDATE_URL != Updater.DEFAULT_API_URL

        /** Real downloads must come from the project's own release page; only a debug test server may differ. */
        private val restrictHosts: Boolean get() = !BuildConfig.DEBUG

        private val userAgent get() = "UnofficialHermesRemote/${BuildConfig.VERSION_NAME}"

        fun autoEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO, true)

        fun setAutoEnabled(context: Context, on: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO, on).apply()
        }

        fun updatesDir(context: Context) = File(context.cacheDir, "updates")
    }

    private val main = Handler(Looper.getMainLooper())
    private val prefs get() = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    @Volatile private var cancelled = false
    private var progressDialog: AlertDialog? = null

    private fun alive() = !activity.isFinishing && !activity.isDestroyed

    /** At most once a day, only when the user left automatic checks on, and silent unless a new version exists. */
    fun autoCheck() {
        if (!available || !autoEnabled(activity)) return
        if (System.currentTimeMillis() - prefs.getLong(KEY_LAST, 0) < DAY_MS) return
        check(manual = false) { }
    }

    /** [report] gets a one-line status for the settings screen (manual checks only). */
    fun check(manual: Boolean, report: (String) -> Unit) {
        if (!available) { report(activity.getString(R.string.update_uptodate, BuildConfig.VERSION_NAME)); return }
        if (manual) report(activity.getString(R.string.test_running))
        executor.execute {
            val result = try {
                Result.success(Updater.fetchLatest(BuildConfig.UPDATE_URL, userAgent, restrictHosts))
            } catch (e: IOException) {
                Result.failure(e)
            }
            main.post {
                if (!alive()) return@post
                result.onSuccess { release ->
                    prefs.edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
                    if (release != null && Updater.isNewer(release.version, BuildConfig.VERSION_NAME)) {
                        if (manual) report("")
                        offer(release)
                    } else if (manual) {
                        report(activity.getString(R.string.update_uptodate, BuildConfig.VERSION_NAME))
                    }
                }.onFailure {
                    if (manual) report(activity.getString(R.string.update_err_network))
                }
            }
        }
    }

    private fun offer(release: Updater.Release) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.update_title)
            .setMessage(activity.getString(R.string.update_message, release.version, BuildConfig.VERSION_NAME))
            .setNegativeButton(R.string.update_later, null)
            .setPositiveButton(R.string.update_download) { _, _ -> start(release) }
            .show()
    }

    private fun start(release: Updater.Release) {
        // Before Android 8 "unknown sources" is one global switch the system installer handles itself.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            // Android asks once per app: "Install unknown apps". Send the user there, then they tap again.
            AlertDialog.Builder(activity)
                .setMessage(R.string.update_permission)
                .setNegativeButton(R.string.update_later, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    activity.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                    )
                }
                .show()
            return
        }
        cancelled = false
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.update_title)
            .setMessage(activity.getString(R.string.update_downloading, 0))
            .setCancelable(false)
            .setNegativeButton(android.R.string.cancel) { _, _ -> cancelled = true }
            .show()
        progressDialog = dialog
        executor.execute {
            val outcome = try {
                val apk = Updater.download(release, updatesDir(activity), userAgent, restrictHosts, { cancelled }) { pct ->
                    main.post { if (alive()) dialog.setMessage(activity.getString(R.string.update_downloading, pct)) }
                }
                checkIsOurApp(apk)
                Result.success(apk)
            } catch (e: Exception) {
                Result.failure(e)
            }
            main.post {
                dialog.dismiss()
                progressDialog = null
                if (!alive() || cancelled) return@post
                outcome.onSuccess { install(it) }.onFailure { e ->
                    updatesDir(activity).listFiles()?.forEach { it.delete() }
                    val msg = if (e is Updater.VerifyException) R.string.update_err_verify else R.string.update_err_network
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /** Belt and braces: the file must be this very app and newer, whatever the checksum said. */
    private fun checkIsOurApp(apk: File) {
        val info = activity.packageManager.getPackageArchiveInfo(apk.path, 0)
            ?: throw Updater.VerifyException("not an apk")
        if (info.packageName != activity.packageName) throw Updater.VerifyException("wrong package")
        val current = PackageInfoCompat.getLongVersionCode(activity.packageManager.getPackageInfo(activity.packageName, 0))
        if (PackageInfoCompat.getLongVersionCode(info) <= current) throw Updater.VerifyException("not newer")
    }

    private fun install(apk: File) {
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.updates", apk)
        activity.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    fun dismiss() {
        cancelled = true
        progressDialog?.dismiss()
        main.removeCallbacksAndMessages(null)
    }
}
