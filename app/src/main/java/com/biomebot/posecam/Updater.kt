package com.biomebot.posecam

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import android.widget.ProgressBar
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.preference.PreferenceManager
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Checks GitHub Releases for a newer signed APK. Android always shows its own install confirmation:
 * the app can download and open the installer, but it can never install silently.
 */
class Updater(private val act: Activity) {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(act)

    data class Release(val tag: String, val code: Int, val notes: String, val apkUrl: String)

    fun check(manual: Boolean) {
        if (!online()) { if (manual) toast("No network connection"); return }
        thread {
            val r = try { latest() } catch (e: RateLimited) {
                if (manual) toast("GitHub rate limit reached, try again in an hour"); return@thread
            } catch (e: Exception) {
                if (manual) toast("Update check failed: ${e.message}"); return@thread
            }
            val skipped = prefs.getString("skipVersion", null)
            when {
                r == null -> if (manual) toast("No releases yet")
                r.code <= BuildConfig.VERSION_CODE -> if (manual) toast("You have the latest version (${BuildConfig.VERSION_NAME})")
                !manual && r.tag == skipped -> {}
                else -> act.runOnUiThread { prompt(r) }
            }
        }
    }

    private fun latest(): Release? {
        val c = URL("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest").openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.connectTimeout = 8000; c.readTimeout = 8000
        when (c.responseCode) {
            404 -> return null
            403, 429 -> if (c.getHeaderField("X-RateLimit-Remaining") == "0" || c.responseCode == 429) throw RateLimited()
        }
        if (c.responseCode != 200) throw Exception("HTTP ${c.responseCode}")
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        val tag = j.getString("tag_name")
        val assets = j.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
        return Release(tag, code(tag), j.optString("body", ""), apk.getString("browser_download_url"))
    }

    private fun prompt(r: Release) {
        AlertDialog.Builder(act)
            .setTitle("Update ${r.tag} available")
            .setMessage(r.notes.ifBlank { "No changelog." })
            .setPositiveButton("Update") { _, _ -> download(r) }
            .setNeutralButton("Skip this version") { _, _ -> prefs.edit().putString("skipVersion", r.tag).apply() }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun download(r: Release) {
        if (!act.packageManager.canRequestPackageInstalls()) {
            toast("Allow PoseCam to install apps, then press Update again")
            act.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${act.packageName}")))
            return
        }
        val bar = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; setPadding(48, 24, 48, 24) }
        val dlg = AlertDialog.Builder(act).setTitle("Downloading ${r.tag}").setView(bar).setCancelable(false).show()
        thread {
            try {
                val dir = File(act.cacheDir, "updates").apply { mkdirs() }
                val f = File(dir, "posecam.apk")
                val c = URL(r.apkUrl).openConnection() as HttpURLConnection   // follows GitHub's redirect to the asset host
                val total = c.contentLengthLong
                c.inputStream.use { inp -> f.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L; var n: Int
                    while (inp.read(buf).also { n = it } > 0) {
                        out.write(buf, 0, n); done += n
                        if (total > 0) act.runOnUiThread { bar.progress = (done * 100 / total).toInt() }
                    }
                } }
                act.runOnUiThread {
                    dlg.dismiss()
                    val uri = FileProvider.getUriForFile(act, "${act.packageName}.files", f)
                    act.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } catch (e: Exception) {
                act.runOnUiThread { dlg.dismiss(); toast("Download failed: ${e.message}") }
            }
        }
    }

    private fun online(): Boolean {
        val cm = act.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private fun toast(s: String) = act.runOnUiThread { Toast.makeText(act, s, Toast.LENGTH_LONG).show() }

    private class RateLimited : Exception()

    companion object {
        /** "v1.2.3" -> 1002003, the same formula as versionCode in build.gradle.kts */
        fun code(tag: String): Int = tag.trimStart('v').split(".").map { it.toIntOrNull() ?: 0 }.let {
            it.getOrElse(0) { 0 } * 1_000_000 + it.getOrElse(1) { 0 } * 1_000 + it.getOrElse(2) { 0 }
        }
    }
}
