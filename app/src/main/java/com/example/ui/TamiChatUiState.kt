package com.example.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.example.security.RemoteSecurityManager
import com.example.update.AppUpdateInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface WebLoadState {
  data object Loading : WebLoadState

  data object Ready : WebLoadState

  data class Error(val isOffline: Boolean, val errorCode: Int = 0) : WebLoadState
}

@Immutable
data class TamiChatUiState(
  val loadState: WebLoadState = WebLoadState.Loading,
  val progress: Int = 0,
  val hasInitialContent: Boolean = false,
  val canGoBack: Boolean = false,
  val isWindowFocused: Boolean = true,
  val isAppInForeground: Boolean = true,
  val isRemoteLostLocked: Boolean = false,
  val isSensitiveRouteActive: Boolean = true,
  val currentUrl: String = TamiChatViewModel.TAMI_CHAT_URL,
  val reloadTrigger: Int = 0,
  val clearCacheOnReload: Boolean = false,
  val availableUpdate: AppUpdateInfo? = null,
  val showBackgroundLocationDialog: Boolean = false,
  val missingPermissionsCount: Int = 0,
) {
  val isPrivacyCurtainActive: Boolean
    get() = !isWindowFocused || !isAppInForeground
}

class TamiChatViewModel : ViewModel() {
  private val _uiState = MutableStateFlow(TamiChatUiState())
  val uiState: StateFlow<TamiChatUiState> = _uiState.asStateFlow()

  fun onProgressChanged(newProgress: Int) {
    _uiState.update { state ->
      val contentVisible = state.hasInitialContent || newProgress >= 75
      val nextLoadState =
        if (state.loadState is WebLoadState.Error) {
          state.loadState
        } else if (newProgress >= 100) {
          WebLoadState.Ready
        } else {
          WebLoadState.Loading
        }
      state.copy(
        progress = newProgress.coerceIn(0, 100),
        hasInitialContent = contentVisible,
        loadState = nextLoadState,
      )
    }
  }

  fun onPageStarted(url: String?, isNetworkAvailable: Boolean) {
    _uiState.update { state ->
      val sensitive = RemoteSecurityManager.isSensitiveRoute(url)
      if (!isNetworkAvailable && !state.hasInitialContent) {
        state.copy(
          loadState = WebLoadState.Error(isOffline = true),
          currentUrl = url ?: state.currentUrl,
          isSensitiveRouteActive = sensitive,
        )
      } else {
        state.copy(
          loadState = WebLoadState.Loading,
          currentUrl = url ?: state.currentUrl,
          isSensitiveRouteActive = sensitive,
        )
      }
    }
  }

  fun onPageCommitVisible(url: String?) {
    _uiState.update { state ->
      state.copy(
        hasInitialContent = true,
        currentUrl = url ?: state.currentUrl,
        isSensitiveRouteActive = RemoteSecurityManager.isSensitiveRoute(url),
      )
    }
  }

  fun onPageFinished(url: String?, canGoBack: Boolean) {
    _uiState.update { state ->
      val nextLoadState =
        if (state.loadState is WebLoadState.Error) {
          state.loadState
        } else {
          WebLoadState.Ready
        }
      state.copy(
        loadState = nextLoadState,
        progress = 100,
        hasInitialContent = true,
        canGoBack = canGoBack,
        currentUrl = url ?: state.currentUrl,
        isSensitiveRouteActive = RemoteSecurityManager.isSensitiveRoute(url),
      )
    }
  }

  fun onWebRouteChanged(url: String?) {
    _uiState.update { state ->
      state.copy(
        currentUrl = url ?: state.currentUrl,
        isSensitiveRouteActive = RemoteSecurityManager.isSensitiveRoute(url),
      )
    }
  }

  fun onMainFrameError(isOffline: Boolean, errorCode: Int) {
    _uiState.update { state ->
      state.copy(
        loadState = WebLoadState.Error(isOffline = isOffline, errorCode = errorCode),
        progress = 0,
      )
    }
  }

  fun updateCanGoBack(canGoBack: Boolean) {
    _uiState.update { it.copy(canGoBack = canGoBack) }
  }

  fun retryLoad(isNetworkAvailable: Boolean, clearCache: Boolean = false) {
    _uiState.update { state ->
      if (!isNetworkAvailable) {
        state.copy(loadState = WebLoadState.Error(isOffline = true))
      } else {
        state.copy(
          loadState = WebLoadState.Loading,
          progress = 10,
          clearCacheOnReload = clearCache,
          reloadTrigger = state.reloadTrigger + 1,
        )
      }
    }
  }

  fun onCacheReloadConsumed() {
    _uiState.update { it.copy(clearCacheOnReload = false) }
  }

  fun setWindowFocused(focused: Boolean) {
    _uiState.update { it.copy(isWindowFocused = focused) }
  }

  fun setAppInForeground(inForeground: Boolean) {
    _uiState.update { it.copy(isAppInForeground = inForeground) }
  }

  fun setRemoteLostLocked(locked: Boolean) {
    _uiState.update { it.copy(isRemoteLostLocked = locked) }
  }

  fun onUpdateAvailable(update: AppUpdateInfo?) {
    _uiState.update { it.copy(availableUpdate = update) }
  }

  fun dismissUpdateDialog() {
    _uiState.update { it.copy(availableUpdate = null) }
  }

  fun setShowBackgroundLocationDialog(show: Boolean) {
    _uiState.update { it.copy(showBackgroundLocationDialog = show) }
  }

  fun setMissingPermissionsCount(count: Int) {
    _uiState.update { it.copy(missingPermissionsCount = count) }
  }

  companion object {
    const val TAMI_CHAT_URL = "https://tami-chat.vercel.app/"
  }
}
