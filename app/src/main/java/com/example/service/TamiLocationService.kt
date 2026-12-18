package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class TamiLocationService : Service(), LocationListener {

  private var locationManager: LocationManager? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (!hasForegroundLocationPermission(this)) {
      stopSelf()
      return START_NOT_STICKY
    }

    val notification = buildOngoingNotification()
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
    }.onFailure {
      stopSelf()
      return START_NOT_STICKY
    }

    startLocationUpdates()
    return START_STICKY
  }

  override fun onDestroy() {
    runCatching { locationManager?.removeUpdates(this) }
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onLocationChanged(location: Location) {
    lastKnownLocation = location
  }

  private fun startLocationUpdates() {
    val manager = locationManager ?: return
    if (!hasForegroundLocationPermission(this)) return

    val providers =
      listOfNotNull(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.GPS_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
      )

    for (provider in providers) {
      val enabled = runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
      if (!enabled) continue
      runCatching {
        manager.requestLocationUpdates(
          provider,
          MIN_UPDATE_INTERVAL_MS,
          MIN_UPDATE_DISTANCE_M,
          this,
          Looper.getMainLooper(),
        )
      }
    }
  }

  private fun buildOngoingNotification(): Notification {
    val launchIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val logoBitmap = runCatching {
      BitmapFactory.decodeResource(resources, R.drawable.ic_tami_logo)
    }.getOrNull()

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_tami)
      .setLargeIcon(logoBitmap)
      .setContentTitle(getString(R.string.location_service_notif_title))
      .setContentText(getString(R.string.location_service_notif_text))
      .setOngoing(true)
      .setSilent(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setContentIntent(pendingIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.location_service_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.location_service_channel_desc)
          setShowBadge(false)
        }
      manager.createNotificationChannel(channel)
    }
  }

  companion object {
    private const val CHANNEL_ID = "tami_background_location"
    private const val NOTIFICATION_ID = 2701
    private const val MIN_UPDATE_INTERVAL_MS = 60_000L
    private const val MIN_UPDATE_DISTANCE_M = 50f

    @Volatile var lastKnownLocation: Location? = null
      private set

    fun hasForegroundLocationPermission(context: Context): Boolean {
      val fine =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
          PackageManager.PERMISSION_GRANTED
      val coarse =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
          PackageManager.PERMISSION_GRANTED
      return fine || coarse
    }

    fun hasBackgroundLocationPermission(context: Context): Boolean {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return hasForegroundLocationPermission(context)
      return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED
    }

    fun syncWithPermissions(context: Context) {
      val serviceIntent = Intent(context, TamiLocationService::class.java)
      if (hasForegroundLocationPermission(context)) {
        runCatching {
          ContextCompat.startForegroundService(context, serviceIntent)
        }
      } else {
        runCatching { context.stopService(serviceIntent) }
      }
    }
  }
}
