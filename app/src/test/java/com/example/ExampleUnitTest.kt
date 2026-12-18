package com.example

import com.example.security.RemoteSecurityManager
import com.example.ui.TamiChatViewModel
import com.example.ui.WebLoadState
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun `default url points to tami chat`() {
    val viewModel = TamiChatViewModel()
    assertEquals("https://tami-chat.vercel.app/", viewModel.uiState.value.currentUrl)
  }

  @Test
  fun `privacy curtain activates when unfocused or backgrounded`() {
    val viewModel = TamiChatViewModel()
    assertFalse(viewModel.uiState.value.isPrivacyCurtainActive)

    viewModel.setWindowFocused(false)
    assertTrue(viewModel.uiState.value.isPrivacyCurtainActive)

    viewModel.setWindowFocused(true)
    assertFalse(viewModel.uiState.value.isPrivacyCurtainActive)

    viewModel.setAppInForeground(false)
    assertTrue(viewModel.uiState.value.isPrivacyCurtainActive)

    viewModel.setAppInForeground(true)
    assertFalse(viewModel.uiState.value.isPrivacyCurtainActive)
  }

  @Test
  fun `error and retry transitions work cleanly`() {
    val viewModel = TamiChatViewModel()
    viewModel.onMainFrameError(isOffline = true, errorCode = -2)
    assertTrue(viewModel.uiState.value.loadState is WebLoadState.Error)

    viewModel.retryLoad(isNetworkAvailable = true, clearCache = true)
    assertTrue(viewModel.uiState.value.loadState is WebLoadState.Loading)
    assertTrue(viewModel.uiState.value.clearCacheOnReload)
    assertEquals(1, viewModel.uiState.value.reloadTrigger)
  }

  @Test
  fun `version comparison detects newer semantic versions`() {
    assertTrue(AppUpdateChecker.compareVersions("27.1", "27.0") > 0)
    assertTrue(AppUpdateChecker.compareVersions("28.0.0", "27.0") > 0)
    assertEquals(0, AppUpdateChecker.compareVersions("27.0", "27.0.0"))
    assertTrue(AppUpdateChecker.compareVersions("26.11.12", "27.0") < 0)
  }

  @Test
  fun `extracts main bundle hash from live HTML`() {
    val html = """<script type="module" crossorigin src="/assets/index-SbzpQNmd.js"></script>"""
    assertEquals("SbzpQNmd", AppUpdateChecker.extractMainBundleToken(html))
  }

  @Test
  fun `update dialog state stores and clears update info`() {
    val viewModel = TamiChatViewModel()
    val update =
      AppUpdateInfo(
        versionName = "27.1",
        versionCode = 270100,
        features = listOf("Tăng tốc tải tin nhắn", "Nâng cấp gọi video HD"),
        downloadUrl = "https://tami-chat.vercel.app/",
      )
    viewModel.onUpdateAvailable(update)
    assertEquals("27.1", viewModel.uiState.value.availableUpdate?.versionName)

    viewModel.dismissUpdateDialog()
    assertNull(viewModel.uiState.value.availableUpdate)
  }

  @Test
  fun `sensitive chat and profile routes are detected`() {
    assertTrue(RemoteSecurityManager.isSensitiveRoute("https://tami-chat.vercel.app/chat/room-1"))
    assertTrue(RemoteSecurityManager.isSensitiveRoute("https://tami-chat.vercel.app/profile/me"))
    assertTrue(RemoteSecurityManager.isSensitiveRoute("https://tami-chat.vercel.app/messages"))
    assertFalse(RemoteSecurityManager.isSensitiveRoute("https://tami-chat.vercel.app/about"))
  }

  @Test
  fun `remote lost mode trigger urls and viewmodel state work`() {
    assertTrue(RemoteSecurityManager.isLockdownTriggerUrl("https://tami-chat.vercel.app/lost-mode"))
    assertTrue(RemoteSecurityManager.isLockdownTriggerUrl("https://tami-chat.vercel.app/?lock=T2727"))
    assertFalse(RemoteSecurityManager.isLockdownTriggerUrl("https://tami-chat.vercel.app/chat"))

    val viewModel = TamiChatViewModel()
    assertFalse(viewModel.uiState.value.isRemoteLostLocked)
    viewModel.setRemoteLostLocked(true)
    assertTrue(viewModel.uiState.value.isRemoteLostLocked)
  }
}
