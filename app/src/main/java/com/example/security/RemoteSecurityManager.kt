package com.example.security

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object RemoteSecurityManager {
  private const val PREFS_NAME = "tami_security_prefs"
  private const val KEY_REMOTE_LOST_LOCKED = "remote_lost_locked"

  private val STATUS_ENDPOINTS =
    listOf(
      "https://tami-chat.vercel.app/app-status.json",
      "https://tami-chat.vercel.app/device-lock.json",
      "https://tami-chat.vercel.app/app-version.json",
    )

  private val SENSITIVE_ROUTE_SEGMENTS =
    listOf(
      "/chat",
      "/message",
      "/messages",
      "/dm",
      "/room",
      "/inbox",
      "/conversation",
      "/profile",
      "/user",
      "/account",
      "/me",
      "/settings",
      "/trang-ca-nhan",
    )

  private val LOCKDOWN_ROUTE_TRIGGERS =
    listOf(
      "/lost-mode",
      "/device-locked",
      "/t2727",
      "lostmode=1",
      "lostmode=true",
      "lock=t2727",
    )

  fun isDeviceLostLocked(context: Context): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_REMOTE_LOST_LOCKED, false)

  fun setDeviceLostLocked(context: Context, locked: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_REMOTE_LOST_LOCKED, locked)
      .apply()
  }

  fun isSensitiveRoute(url: String?): Boolean {
    if (url.isNullOrBlank()) return true
    val lower = url.lowercase()
    return SENSITIVE_ROUTE_SEGMENTS.any { lower.contains(it) }
  }

  fun isLockdownTriggerUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.lowercase()
    return LOCKDOWN_ROUTE_TRIGGERS.any { lower.contains(it) }
  }

  /**
   * Polls remote security endpoints.
   * Returns:
   * - true if remote lost-device lockdown is active
   * - false ONLY when an endpoint explicitly responds 200 OK with lock disabled
   * - null if unreachable / 404 / no lock field present (preserves existing persisted lock state)
   */
  suspend fun checkRemoteLockStatus(context: Context): Boolean? =
    withContext(Dispatchers.IO) {
      for (endpoint in STATUS_ENDPOINTS) {
        val body = fetchJson(endpoint) ?: continue
        val parsed = parseRemoteLockJson(body)
        if (parsed != null) {
          setDeviceLostLocked(context, parsed)
          return@withContext parsed
        }
      }
      null
    }

  internal fun parseRemoteLockJson(jsonText: String): Boolean? {
    val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
    val errorCode = obj.optString("errorCode", "").trim()
    if (errorCode.equals("T2727", ignoreCase = true)) {
      return true
    }
    val keys = listOf("lostMode", "remoteLock", "deviceLost", "locked", "unavailable")
    for (key in keys) {
      if (obj.has(key)) {
        return obj.optBoolean(key, false)
      }
    }
    return null
  }

  private fun fetchJson(urlString: String): String? {
    var conn: HttpURLConnection? = null
    return runCatching {
      conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 5_000
        readTimeout = 5_000
        setRequestProperty("Accept", "application/json")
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
