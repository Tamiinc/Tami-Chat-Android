package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.security.RemoteSecurityManager
import com.example.service.TamiLocationService
import com.example.ui.TamiChatUiState
import com.example.ui.TamiChatViewModel
import com.example.util.isNetworkConnected

private val IN_APP_HOSTS =
  setOf(
    "tami-chat.vercel.app",
    "accounts.google.com",
    "appleid.apple.com",
    "github.com",
    "vercel.com",
  )

private const val SPA_ROUTE_OBSERVER_JS =
  """
  (function() {
    if (window.__tamiRouteHookInstalled) return;
    window.__tamiRouteHookInstalled = true;
    var notify = function() {
      try {
        if (window.TamiAndroidSecurity && window.TamiAndroidSecurity.onRouteChanged) {
          window.TamiAndroidSecurity.onRouteChanged(window.location.href);
        }
      } catch (e) {}
    };
    var wrap = function(fnName) {
      var orig = history[fnName];
      history[fnName] = function() {
        var res = orig.apply(this, arguments);
        notify();
        return res;
      };
    };
    wrap('pushState');
    wrap('replaceState');
    window.addEventListener('popstate', notify);
    window.addEventListener('hashchange', notify);
    notify();
  })();
  """

private class TamiSecurityBridge(
  private val onRouteUpdate: (String?) -> Unit,
  private val onLostDeviceToggle: (Boolean) -> Unit,
) {
  private val mainHandler = Handler(Looper.getMainLooper())

  @JavascriptInterface
  fun onRouteChanged(url: String?) {
    mainHandler.post { onRouteUpdate(url) }
  }

  @JavascriptInterface
  fun setLostDeviceMode(enabled: Boolean) {
    mainHandler.post { onLostDeviceToggle(enabled) }
  }

  @JavascriptInterface
  fun isScreenProtected(): Boolean = true
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun TamiChatWebView(
  uiState: TamiChatUiState,
  viewModel: TamiChatViewModel,
  onPermissionsChanged: () -> Unit,
  onEnforceScreenSecurity: () -> Unit,
  onRemoteLostModeTriggered: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  var pendingWebPermissionRequest by remember { mutableStateOf<PermissionRequest?>(null) }
  var pendingGeolocationOrigin by remember { mutableStateOf<String?>(null) }
  var pendingGeolocationCallback by remember {
    mutableStateOf<GeolocationPermissions.Callback?>(null)
  }

  fun handleRouteSecurity(url: String?) {
    onEnforceScreenSecurity()
    viewModel.onWebRouteChanged(url)
    if (RemoteSecurityManager.isLockdownTriggerUrl(url)) {
      onRemoteLostModeTriggered(true)
    }
  }

  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val callback = pendingFileCallback
      pendingFileCallback = null
      if (callback == null) return@rememberLauncherForActivityResult

      val uris: Array<Uri>? =
        if (result.resultCode == Activity.RESULT_OK) {
          val data = result.data
          val clipData = data?.clipData
          when {
            clipData != null && clipData.itemCount > 0 ->
              Array(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
            data?.data != null -> arrayOf(data.data!!)
            else -> WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
          }
        } else {
          null
        }
      callback.onReceiveValue(uris)
    }

  val webPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      onPermissionsChanged()
      val req = pendingWebPermissionRequest
      pendingWebPermissionRequest = null
      if (req != null) {
        val grantedResources =
          req.resources.filter { resource ->
            when (resource) {
              PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                  PackageManager.PERMISSION_GRANTED
              PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                  PackageManager.PERMISSION_GRANTED
              else -> true
            }
          }
        if (grantedResources.isNotEmpty()) {
          req.grant(grantedResources.toTypedArray())
        } else {
          req.deny()
        }
      }
    }

  val geoPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      onPermissionsChanged()
      val origin = pendingGeolocationOrigin
      val callback = pendingGeolocationCallback
      pendingGeolocationOrigin = null
      pendingGeolocationCallback = null
      if (origin != null && callback != null) {
        val granted = TamiLocationService.hasForegroundLocationPermission(context)
        callback.invoke(origin, granted, granted)
      }
    }

  BackHandler(enabled = uiState.canGoBack && !uiState.isRemoteLostLocked) {
    val webView = webViewRef
    if (webView != null && webView.canGoBack()) {
      webView.goBack()
      viewModel.updateCanGoBack(webView.canGoBack())
    }
  }

  LaunchedEffect(uiState.reloadTrigger) {
    if (uiState.reloadTrigger > 0) {
      val webView = webViewRef ?: return@LaunchedEffect
      if (uiState.clearCacheOnReload) {
        webView.clearCache(true)
        viewModel.onCacheReloadConsumed()
      }
      val target = webView.url ?: TamiChatViewModel.TAMI_CHAT_URL
      webView.loadUrl(target)
    }
  }

  DisposableEffect(lifecycleOwner, webViewRef) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
        Lifecycle.Event.ON_PAUSE -> {
          webViewRef?.onPause()
          runCatching { CookieManager.getInstance().flush() }
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  DisposableEffect(Unit) {
    onDispose {
      pendingFileCallback?.onReceiveValue(null)
      pendingFileCallback = null
      pendingWebPermissionRequest?.deny()
      pendingWebPermissionRequest = null
      pendingGeolocationCallback = null
      pendingGeolocationOrigin = null
      webViewRef?.apply {
        stopLoading()
        removeJavascriptInterface("TamiAndroidSecurity")
        webChromeClient = null
        destroy()
      }
      webViewRef = null
    }
  }

  AndroidView(
    modifier = modifier.fillMaxSize().imePadding().testTag("tami_chat_webview"),
    factory = { ctx ->
      WebView(ctx).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        setBackgroundColor(Color.parseColor("#14161D"))
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false

        val webView = this
        CookieManager.getInstance().apply {
          setAcceptCookie(true)
          setAcceptThirdPartyCookies(webView, true)
        }

        addJavascriptInterface(
          TamiSecurityBridge(
            onRouteUpdate = { url -> handleRouteSecurity(url) },
            onLostDeviceToggle = { enabled -> onRemoteLostModeTriggered(enabled) },
          ),
          "TamiAndroidSecurity",
        )

        settings.apply {
          javaScriptEnabled = true
          domStorageEnabled = true
          databaseEnabled = true
          cacheMode = WebSettings.LOAD_DEFAULT
          useWideViewPort = true
          loadWithOverviewMode = true
          setGeolocationEnabled(true)
          setSupportZoom(false)
          builtInZoomControls = false
          displayZoomControls = false
          mediaPlaybackRequiresUserGesture = false
          allowFileAccess = false
          allowContentAccess = true
          mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
          setSupportMultipleWindows(false)
          offscreenPreRaster = true
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            safeBrowsingEnabled = true
          }
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isAlgorithmicDarkeningAllowed = false
          }
        }

        setDownloadListener { url, _, _, _, _ ->
          if (!url.isNullOrBlank()) {
            runCatching {
              ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              )
            }
          }
        }

        webChromeClient =
          object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
              viewModel.onProgressChanged(newProgress)
            }

            override fun onGeolocationPermissionsShowPrompt(
              origin: String?,
              callback: GeolocationPermissions.Callback?,
            ) {
              if (origin == null || callback == null) return
              if (TamiLocationService.hasForegroundLocationPermission(ctx)) {
                callback.invoke(origin, true, true)
              } else {
                pendingGeolocationOrigin = origin
                pendingGeolocationCallback = callback
                geoPermissionLauncher.launch(
                  arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                  )
                )
              }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
              if (request == null) return
              val neededAndroidPermissions = buildList {
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources) {
                  if (
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) !=
                      PackageManager.PERMISSION_GRANTED
                  ) {
                    add(Manifest.permission.CAMERA)
                  }
                }
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources) {
                  if (
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) !=
                      PackageManager.PERMISSION_GRANTED
                  ) {
                    add(Manifest.permission.RECORD_AUDIO)
                  }
                }
              }

              if (neededAndroidPermissions.isEmpty()) {
                request.grant(request.resources)
              } else {
                pendingWebPermissionRequest?.deny()
                pendingWebPermissionRequest = request
                webPermissionLauncher.launch(neededAndroidPermissions.toTypedArray())
              }
            }

            override fun onShowFileChooser(
              webView: WebView?,
              filePathCallback: ValueCallback<Array<Uri>>?,
              fileChooserParams: FileChooserParams?,
            ): Boolean {
              pendingFileCallback?.onReceiveValue(null)
              pendingFileCallback = filePathCallback
              val intent =
                runCatching { fileChooserParams?.createIntent() }.getOrNull()
                  ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                  }
              return runCatching {
                filePickerLauncher.launch(intent)
                true
              }.getOrElse {
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = null
                false
              }
            }
          }

        webViewClient =
          object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest?,
            ): Boolean {
              val uri = request?.url ?: return false
              val scheme = uri.scheme?.lowercase().orEmpty()
              val host = uri.host?.lowercase().orEmpty()

              if (scheme == "https" || scheme == "http") {
                if (
                  host in IN_APP_HOSTS ||
                    host.endsWith(".tami-chat.vercel.app") ||
                    host.endsWith(".vercel.app")
                ) {
                  handleRouteSecurity(uri.toString())
                  return false
                }
                return runCatching {
                  ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  )
                  true
                }.getOrDefault(false)
              }

              if (scheme == "tel" || scheme == "mailto" || scheme == "sms") {
                runCatching {
                  ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  )
                }
                return true
              }

              return true
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
              super.doUpdateVisitedHistory(view, url, isReload)
              handleRouteSecurity(url)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
              onEnforceScreenSecurity()
              viewModel.onPageStarted(url, ctx.isNetworkConnected())
              if (RemoteSecurityManager.isLockdownTriggerUrl(url)) {
                onRemoteLostModeTriggered(true)
              }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
              onEnforceScreenSecurity()
              viewModel.onPageCommitVisible(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              onEnforceScreenSecurity()
              viewModel.onPageFinished(url, view?.canGoBack() == true)
              view?.evaluateJavascript(SPA_ROUTE_OBSERVER_JS, null)
            }

            override fun onReceivedError(
              view: WebView?,
              request: WebResourceRequest?,
              error: WebResourceError?,
            ) {
              if (request?.isForMainFrame == true) {
                val offline = !ctx.isNetworkConnected()
                viewModel.onMainFrameError(
                  isOffline = offline,
                  errorCode = error?.errorCode ?: -1,
                )
              }
            }

            override fun onRenderProcessGone(
              view: WebView?,
              detail: RenderProcessGoneDetail?,
            ): Boolean {
              viewModel.retryLoad(ctx.isNetworkConnected(), clearCache = false)
              return true
            }
          }

        webViewRef = this
        if (ctx.isNetworkConnected()) {
          loadUrl(TamiChatViewModel.TAMI_CHAT_URL)
        } else {
          viewModel.onMainFrameError(isOffline = true, errorCode = -1)
        }
      }
    },
    update = { view -> viewModel.updateCanGoBack(view.canGoBack()) },
  )
}
