package com.mist.upilauncher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionTag: String,
    val apkUrl: String,
    val releaseNotes: String,
    val htmlUrl: String
)

object UpdateManager {
    private const val GITHUB_USER = "arusss-15"
    private const val GITHUB_REPO = "MistUpiLauncher"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/$GITHUB_USER/$GITHUB_REPO/releases/latest"

    /**
     * Checks GitHub Releases API for a newer version than BuildConfig.VERSION_NAME.
     * Returns ReleaseInfo if an update is available, or null if up-to-date / unreachable.
     */
    suspend fun checkForUpdate(): ReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "$GITHUB_REPO/${BuildConfig.VERSION_NAME}")
                connectTimeout = 7000
                readTimeout = 7000
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val json = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val obj = JSONObject(json)
            val tagName = obj.optString("tag_name", "").trim()
            if (tagName.isBlank()) return@withContext null

            if (!isNewerVersion(remote = tagName, local = BuildConfig.VERSION_NAME)) {
                return@withContext null
            }

            val assets = obj.optJSONArray("assets")
            var apkUrl = ""
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }

            ReleaseInfo(
                versionTag = tagName,
                apkUrl = apkUrl,
                releaseNotes = obj.optString("body", "Bug fixes and improvements.").ifBlank {
                    "Bug fixes and improvements."
                },
                htmlUrl = obj.optString(
                    "html_url",
                    "https://github.com/$GITHUB_USER/$GITHUB_REPO/releases/latest"
                )
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Compares semantic versions like "v1.1.0" vs "1.0.0".
     */
    private fun isNewerVersion(remote: String, local: String): Boolean {
        val cleanRemote = remote.removePrefix("v").removePrefix("V").split(".").mapNotNull { it.toIntOrNull() }
        val cleanLocal = local.removePrefix("v").removePrefix("V").split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(cleanRemote.size, cleanLocal.size)
        for (i in 0 until maxLen) {
            val r = cleanRemote.getOrElse(i) { 0 }
            val l = cleanLocal.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    /**
     * Downloads the release APK into cache/updates/ and reports progress (0f..1f).
     */
    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "Mist-Upi-Launcher-update.apk")

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10000
                readTimeout = 20000
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val totalBytes = conn.contentLength.toLong()
            conn.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            conn.disconnect()
            apkFile
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Launches the Android package installer for the downloaded APK,
     * or opens the "Install unknown apps" permission screen if needed on Android 8+.
     */
    fun installApk(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    fun openReleasePage(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
