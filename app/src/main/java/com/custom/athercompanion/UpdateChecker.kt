package com.custom.athercompanion

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Lightweight GitHub Releases update checker using only platform APIs (zero AndroidX/OkHttp).
 */
object UpdateChecker {
    private const val RELEASES_API = "https://api.github.com/repos/VHARD6/Pillion/releases/latest"
    private const val PREFS_NAME = "ather_companion"
    private const val PREF_SKIPPED_TAG = "skipped_release_tag"

    @Volatile
    private var checkedThisSession = false

    fun checkForUpdates(activity: Activity, manualCheck: Boolean = false) {
        if (!manualCheck && checkedThisSession) return
        checkedThisSession = true

        thread(name = "pillion-update-check", isDaemon = true) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Pillion-Android")
                }

                if (conn.responseCode != 200) {
                    if (manualCheck) {
                        activity.runOnUiThread {
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                android.widget.Toast.makeText(activity, "Could not check updates right now", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    return@thread
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
                    if (manualCheck) {
                        activity.runOnUiThread {
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                android.widget.Toast.makeText(activity, "You're on the latest version", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    return@thread
                }
                val latestTag = json.optString("tag_name", "").trim()
                if (latestTag.isEmpty()) return@thread

                val releaseNotes = json.optString("body", "Bug fixes and improvements.").trim()
                val htmlUrl = json.optString("html_url", "")
                var apkDownloadUrl = htmlUrl
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkDownloadUrl = asset.optString("browser_download_url", htmlUrl)
                            break
                        }
                    }
                }

                val currentVer = getInstalledVersionName(activity)
                if (currentVer.isEmpty() || !isNewerVersion(latestTag, currentVer)) {
                    if (manualCheck) {
                        activity.runOnUiThread {
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                android.widget.Toast.makeText(activity, "You're up to date (v$currentVer)", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    return@thread
                }

                val prefs = activity.getSharedPreferences(PREFS_NAME, Activity.MODE_PRIVATE)
                val skippedTag = prefs.getString(PREF_SKIPPED_TAG, "")
                if (!manualCheck && skippedTag == latestTag) return@thread

                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    showUpdateDialog(activity, latestTag, currentVer, releaseNotes, apkDownloadUrl)
                }
            } catch (_: Exception) {
                if (manualCheck) {
                    activity.runOnUiThread {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            android.widget.Toast.makeText(activity, "Could not check updates (check internet)", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledVersionName(activity: Activity): String {
        return try {
            val pm = activity.packageManager
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(activity.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                pm.getPackageInfo(activity.packageName, 0)
            }
            info.versionName?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun showUpdateDialog(
        activity: Activity,
        latestTag: String,
        currentVer: String,
        changelog: String,
        downloadUrl: String
    ) {
        AlertDialog.Builder(activity)
            .setTitle("Update Available ($latestTag)")
            .setMessage("You are on v$currentVer.\n\nWhat's new:\n$changelog")
            .setPositiveButton("Download APK") { _, _ ->
                if (downloadUrl.isNotEmpty()) {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                }
            }
            .setNegativeButton("Later", null)
            .setNeutralButton("Skip") { _, _ ->
                activity.getSharedPreferences(PREFS_NAME, Activity.MODE_PRIVATE)
                    .edit()
                    .putString(PREF_SKIPPED_TAG, latestTag)
                    .apply()
            }
            .show()
    }

    /**
     * Compares semantic versions like "v2.1.0-lite" vs "2.1-lite".
     * Only parses the leading numeric dotted prefix so suffix digits (e.g. "-rc2")
     * never cause false-positive update alerts.
     */
    fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
        val remoteParts = extractVersionNumbers(remoteTag)
        val localParts = extractVersionNumbers(localVersion)
        if (remoteParts.isEmpty() || localParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun extractVersionNumbers(ver: String): List<Int> {
        val core = Regex("""^[vV]*(\d+(?:\.\d+)*)""").find(ver.trim())?.groupValues?.get(1) ?: return emptyList()
        return core.split(".").mapNotNull { it.toIntOrNull() }
    }
}
