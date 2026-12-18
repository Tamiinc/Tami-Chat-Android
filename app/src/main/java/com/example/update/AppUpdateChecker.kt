package com.example.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Immutable
data class AppUpdateInfo(
  val versionName: String,
  val versionCode: Int,
  val features: List<String>,
  val downloadUrl: String,
  val isWebBundleUpdate: Boolean = false,
)

object AppUpdateChecker {
  private const val PREFS_NAME = "tami_update_prefs"
  private const val KEY_LAST_WEB_BUNDLE = "last_web_bundle_hash"
  private const val KEY_DISMISSED_VERSION = "dismissed_update_version"
  private const val UPDATE_CHANNEL_ID = "tami_app_updates"
  private const val UPDATE_NOTIFICATION_ID = 2702

  private val UPDATE_ENDPOINTS =
    listOf(
      "https://tami-chat.vercel.app/app-version.json",
      "https://tami-chat.vercel.app/version.json",
    )

  private const val WEB_APP_URL = "https://tami-chat.vercel.app/"

  suspend fun checkForUpdate(context: Context): AppUpdateInfo? =
    withContext(Dispatchers.IO) {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val dismissedVersion = prefs.getString(KEY_DISMISSED_VERSION, null)

      for (endpoint in UPDATE_ENDPOINTS) {
        val jsonText = fetchText(endpoint) ?: continue
        val parsed =
          parseUpdateJson(
            jsonText = jsonText,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
          )
        if (parsed != null && parsed.versionName != dismissedVersion) {
          return@withContext parsed
        }
      }

      // Fallback: detect if the live Vercel web bundle updated since last recorded build.
      val html = fetchText(WEB_APP_URL) ?: return@withContext null
      val bundleHash = extractMainBundleToken(html) ?: return@withContext null
      val previousBundle = prefs.getString(KEY_LAST_WEB_BUNDLE, null)
      if (previousBundle == null) {
        prefs.edit().putString(KEY_LAST_WEB_BUNDLE, bundleHash).apply()
        return@withContext null
      }
      if (previousBundle != bundleHash) {
        prefs.edit().putString(KEY_LAST_WEB_BUNDLE, bundleHash).apply()
        val webTag = "Web-${bundleHash.take(6)}"
        if (webTag != dismissedVersion) {
          return@withContext AppUpdateInfo(
            versionName = webTag,
            versionCode = BuildConfig.VERSION_CODE + 1,
            features =
              listOf(
                "Cập nhật giao diện và tính năng mới từ máy chủ Tami Chat",
                "Tối ưu hiệu năng hiển thị mượt mà và ổn định kết nối",
              ),
            downloadUrl = WEB_APP_URL,
            isWebBundleUpdate = true,
          )
        }
      }

      null
    }

  fun dismissVersion(context: Context, versionName: String) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_DISMISSED_VERSION, versionName)
      .apply()
  }

  fun showUpdateSystemNotification(context: Context, update: AppUpdateInfo) {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      return
    }

    val manager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          UPDATE_CHANNEL_ID,
          context.getString(R.string.update_channel_name),
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = context.getString(R.string.update_channel_desc)
        }
      manager.createNotificationChannel(channel)
    }

    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        1,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val logoBitmap = runCatching {
      BitmapFactory.decodeResource(context.resources, R.drawable.ic_tami_logo)
    }.getOrNull()

    val title = "${context.getString(R.string.update_dialog_title)} (${update.versionName})"
    val summary =
      if (update.features.isNotEmpty()) {
        update.features.joinToString("\n") { "• $it" }
      } else {
        context.getString(R.string.update_channel_desc)
      }

    val notification =
      NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_tami)
        .setLargeIcon(logoBitmap)
        .setContentTitle(title)
        .setContentText(update.features.firstOrNull() ?: summary)
        .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    manager.notify(UPDATE_NOTIFICATION_ID, notification)
  }

  internal fun parseUpdateJson(
    jsonText: String,
    currentVersionCode: Int,
    currentVersionName: String,
  ): AppUpdateInfo? {
    val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
    val remoteVersionName = obj.optString("versionName", "").trim()
    val remoteVersionCode = obj.optInt("versionCode", 0)
    if (remoteVersionName.isEmpty() && remoteVersionCode <= 0) return null

    val isNewer =
      (remoteVersionCode > currentVersionCode) ||
        (remoteVersionName.isNotEmpty() &&
          compareVersions(remoteVersionName, currentVersionName) > 0)
    if (!isNewer) return null

    val featuresArray = obj.optJSONArray("features") ?: obj.optJSONArray("changelog")
    val features = buildList {
      if (featuresArray != null) {
        for (i in 0 until featuresArray.length()) {
          val item = featuresArray.optString(i).trim()
          if (item.isNotEmpty()) add(item)
        }
      }
    }

    val downloadUrl = obj.optString("downloadUrl", WEB_APP_URL).ifBlank { WEB_APP_URL }
    return AppUpdateInfo(
      versionName = remoteVersionName.ifEmpty { remoteVersionCode.toString() },
      versionCode = remoteVersionCode,
      features = features,
      downloadUrl = downloadUrl,
      isWebBundleUpdate = false,
    )
  }

  internal fun compareVersions(remote: String, current: String): Int {
    val rParts = remote.trim().trimStart('v', 'V').split('.').mapNotNull { it.toIntOrNull() }
    val cParts = current.trim().trimStart('v', 'V').split('.').mapNotNull { it.toIntOrNull() }
    val maxLen = maxOf(rParts.size, cParts.size)
    for (i in 0 until maxLen) {
      val r = rParts.getOrElse(i) { 0 }
      val c = cParts.getOrElse(i) { 0 }
      if (r != c) return r.compareTo(c)
    }
    return 0
  }

  internal fun extractMainBundleToken(html: String): String? {
    val regex = Regex("""/assets/index-([A-Za-z0-9_-]+)\.js""")
    return regex.find(html)?.groupValues?.getOrNull(1)
  }

  private fun fetchText(urlString: String): String? {
    var conn: HttpURLConnection? = null
    return runCatching {
      conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 6_000
        readTimeout = 6_000
        setRequestProperty("Accept", "application/json, text/html")
        setRequestProperty("Cache-Control", "no-cache")
      }
      if (conn!!.responseCode in 200..299) {
        conn!!.inputStream.bufferedReader().use { it.readText() }
      } else {
        null
      }
    }.getOrNull().also {
      conn?.disconnect()
    }
  }
}
