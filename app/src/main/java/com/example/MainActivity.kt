package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.security.RemoteSecurityManager
import com.example.service.TamiLocationService
import com.example.ui.TamiChatViewModel
import com.example.ui.WebLoadState
import com.example.ui.components.BackgroundLocationPromptDialog
import com.example.ui.components.ConnectionErrorOverlay
import com.example.ui.components.InitialLoadingSplash
import com.example.ui.components.MissingPermissionsBanner
import com.example.ui.components.PrivacyBlackCurtain
import com.example.ui.components.RemoteLostLockdownOverlay
import com.example.ui.components.TamiChatWebView
import com.example.ui.components.TopSlimProgressIndicator
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.theme.CosmicBlack
import com.example.ui.theme.TamiChatTheme
import com.example.update.AppUpdateChecker
import com.example.util.isNetworkConnected
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private val viewModel: TamiChatViewModel by viewModels()
  private var hasRequestedInitialPermissions = false
  private var hasPromptedBackgroundLocation = false

  private val runtimePermissionsLauncher =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      syncPermissionsAndLocationService(allowBackgroundPrompt = true)
    }

  private val backgroundLocationLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) {
      syncPermissionsAndLocationService(allowBackgroundPrompt = false)
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    enforceScreenSecurity()
    super.onCreate(savedInstanceState)

    val persistedLostLock = RemoteSecurityManager.isDeviceLostLocked(applicationContext)
    viewModel.setRemoteLostLocked(persistedLostLock)

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    applyFullscreenImmersiveMode()

    setContent {
      TamiChatTheme {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val context = LocalContext.current

        Box(modifier = Modifier.fillMaxSize().background(CosmicBlack)) {
          if (uiState.isRemoteLostLocked) {
            RemoteLostLockdownOverlay()
          } else {
            TamiChatWebView(
              uiState = uiState,
              viewModel = viewModel,
              onPermissionsChanged = {
                syncPermissionsAndLocationService(allowBackgroundPrompt = true)
              },
              onEnforceScreenSecurity = { enforceScreenSecurity() },
              onRemoteLostModeTriggered = { locked ->
                RemoteSecurityManager.setDeviceLostLocked(applicationContext, locked)
                viewModel.setRemoteLostLocked(locked)
              },
            )

            TopSlimProgressIndicator(
              progress = uiState.progress,
              visible = uiState.hasInitialContent && uiState.loadState is WebLoadState.Loading,
              modifier = Modifier.align(Alignment.TopCenter),
            )

            InitialLoadingSplash(
              visible = !uiState.hasInitialContent && uiState.loadState !is WebLoadState.Error,
              progress = uiState.progress,
            )

            val errorState = uiState.loadState as? WebLoadState.Error
            if (errorState != null) {
              ConnectionErrorOverlay(
                errorState = errorState,
                onRetry = { viewModel.retryLoad(context.isNetworkConnected()) },
              )
            }

            var bannerDismissed by remember { mutableStateOf(false) }
            MissingPermissionsBanner(
              visible =
                !bannerDismissed &&
                  uiState.missingPermissionsCount > 0 &&
                  uiState.hasInitialContent &&
                  uiState.loadState !is WebLoadState.Error,
              onGrantPermissions = { requestMissingCorePermissionsOrOpenSettings() },
              onDismiss = { bannerDismissed = true },
              modifier = Modifier.align(Alignment.TopCenter),
            )

            if (uiState.showBackgroundLocationDialog) {
              val bgOptionLabel =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                  packageManager.backgroundPermissionOptionLabel.toString()
                } else {
                  getString(R.string.bg_location_dialog_default_label)
                }
              BackgroundLocationPromptDialog(
                optionLabel = bgOptionLabel,
                onConfirm = {
                  viewModel.setShowBackgroundLocationDialog(false)
                  launchBackgroundLocationGrant()
                },
                onDismiss = { viewModel.setShowBackgroundLocationDialog(false) },
              )
            }

            val availableUpdate = uiState.availableUpdate
            if (availableUpdate != null) {
              UpdateAvailableDialog(
                update = availableUpdate,
                onUpdateNow = {
                  viewModel.dismissUpdateDialog()
                  if (availableUpdate.isWebBundleUpdate) {
                    viewModel.retryLoad(context.isNetworkConnected(), clearCache = true)
                  } else {
                    runCatching {
                      startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(availableUpdate.downloadUrl))
                      )
                    }
                  }
                },
                onDismiss = {
                  AppUpdateChecker.dismissVersion(this@MainActivity, availableUpdate.versionName)
                  viewModel.dismissUpdateDialog()
                },
              )
            }
          }

          PrivacyBlackCurtain(visible = uiState.isPrivacyCurtainActive)
        }
      }
    }

    startRemoteLockPolling()
    if (!persistedLostLock) {
      requestInitialPermissionsIfNeeded()
      checkForAppUpdates()
    }
  }

  override fun onResume() {
    super.onResume()
    enforceScreenSecurity()
    applyFullscreenImmersiveMode()
    viewModel.setAppInForeground(true)
    syncPermissionsAndLocationService(allowBackgroundPrompt = false)
  }

  override fun onPause() {
    viewModel.setAppInForeground(false)
    super.onPause()
  }

  override fun onStop() {
    viewModel.setAppInForeground(false)
    super.onStop()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    viewModel.setWindowFocused(hasFocus)
    if (hasFocus) {
      enforceScreenSecurity()
      applyFullscreenImmersiveMode()
    }
  }

  private fun startRemoteLockPolling() {
    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (true) {
          val remoteLocked = RemoteSecurityManager.checkRemoteLockStatus(applicationContext)
          if (remoteLocked != null) {
            viewModel.setRemoteLostLocked(remoteLocked)
          }
          delay(REMOTE_LOCK_POLL_INTERVAL_MS)
        }
      }
    }
  }

  private fun requiredCorePermissions(): List<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    add(Manifest.permission.CAMERA)
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      add(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  private fun missingCorePermissions(): List<String> =
    requiredCorePermissions().filter {
      ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
    }

  private fun requestInitialPermissionsIfNeeded() {
    val missing = missingCorePermissions()
    viewModel.setMissingPermissionsCount(missing.size)
    if (missing.isNotEmpty() && !hasRequestedInitialPermissions) {
      hasRequestedInitialPermissions = true
      runtimePermissionsLauncher.launch(missing.toTypedArray())
    } else {
      syncPermissionsAndLocationService(allowBackgroundPrompt = true)
    }
  }

  private fun requestMissingCorePermissionsOrOpenSettings() {
    val missing = missingCorePermissions()
    if (missing.isEmpty()) {
      syncPermissionsAndLocationService(allowBackgroundPrompt = true)
      return
    }
    val canAskInDialog =
      missing.any { ActivityCompat.shouldShowRequestPermissionRationale(this, it) }
    if (canAskInDialog || !hasRequestedInitialPermissions) {
      hasRequestedInitialPermissions = true
      runtimePermissionsLauncher.launch(missing.toTypedArray())
    } else {
      openAppSettings()
    }
  }

  private fun syncPermissionsAndLocationService(allowBackgroundPrompt: Boolean) {
    val missing = missingCorePermissions()
    viewModel.setMissingPermissionsCount(missing.size)
    TamiLocationService.syncWithPermissions(this)

    if (
      allowBackgroundPrompt &&
        !hasPromptedBackgroundLocation &&
        !viewModel.uiState.value.isRemoteLostLocked &&
        TamiLocationService.hasForegroundLocationPermission(this) &&
        !TamiLocationService.hasBackgroundLocationPermission(this)
    ) {
      hasPromptedBackgroundLocation = true
      if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
        backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        viewModel.setShowBackgroundLocationDialog(true)
      }
    }
  }

  private fun launchBackgroundLocationGrant() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val shouldShowRationale =
        ActivityCompat.shouldShowRequestPermissionRationale(
          this,
          Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        )
      if (shouldShowRationale || Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
        backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
      } else {
        openAppSettings()
      }
    }
  }

  private fun openAppSettings() {
    val intent =
      Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
      )
    runCatching { startActivity(intent) }
  }

  private fun checkForAppUpdates() {
    lifecycleScope.launch {
      val update = AppUpdateChecker.checkForUpdate(applicationContext) ?: return@launch
      if (!viewModel.uiState.value.isRemoteLostLocked) {
        viewModel.onUpdateAvailable(update)
        AppUpdateChecker.showUpdateSystemNotification(applicationContext, update)
      }
    }
  }

  private fun enforceScreenSecurity() {
    window.setFlags(
      WindowManager.LayoutParams.FLAG_SECURE,
      WindowManager.LayoutParams.FLAG_SECURE,
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      setRecentsScreenshotEnabled(false)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runCatching { window.setHideOverlayWindows(true) }
    }
  }

  private fun applyFullscreenImmersiveMode() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val lp = window.attributes
      lp.layoutInDisplayCutoutMode =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
          WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
      window.attributes = lp
    }
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior =
      WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  }

  companion object {
    private const val REMOTE_LOCK_POLL_INTERVAL_MS = 20_000L
  }
}
