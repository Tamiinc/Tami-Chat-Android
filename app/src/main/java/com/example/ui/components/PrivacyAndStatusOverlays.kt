package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.WebLoadState
import com.example.ui.theme.CosmicBlack
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.GlassOutline
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.QuicksandFontFamily
import com.example.ui.theme.TamiAmber
import com.example.update.AppUpdateInfo

@Composable
fun TopSlimProgressIndicator(
  progress: Int,
  visible: Boolean,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = visible && progress in 1..99,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier.fillMaxWidth(),
  ) {
    LinearProgressIndicator(
      progress = { progress / 100f },
      modifier = Modifier.fillMaxWidth().height(2.5.dp).testTag("top_progress_bar"),
      color = TamiAmber,
      trackColor = DeepNavy.copy(alpha = 0.5f),
    )
  }
}

@Composable
fun InitialLoadingSplash(
  visible: Boolean,
  progress: Int,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier.fillMaxSize(),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(DeepNavy, CosmicBlack),
            )
          )
          .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_tami_logo),
          contentDescription = stringResource(R.string.cd_app_logo),
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)),
        )

        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )

        Surface(
          shape = CircleShape,
          color = GlassSurface.copy(alpha = 0.9f),
          border = BorderStroke(1.dp, GlassOutline),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = stringResource(R.string.cd_secure_badge),
              tint = TamiAmber,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = stringResource(R.string.build_version_label),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LinearProgressIndicator(
          progress = { (progress.coerceAtLeast(8)) / 100f },
          modifier =
            Modifier.widthIn(max = 180.dp)
              .fillMaxWidth()
              .height(4.dp)
              .clip(CircleShape)
              .testTag("splash_progress_indicator"),
          color = TamiAmber,
          trackColor = GlassSurface,
        )
      }
    }
  }
}

@Composable
fun ConnectionErrorOverlay(
  errorState: WebLoadState.Error,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(DeepNavy, CosmicBlack),
          )
        )
        .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = GlassSurface,
      border = BorderStroke(1.dp, GlassOutline),
      tonalElevation = 4.dp,
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = TamiAmber.copy(alpha = 0.16f),
          modifier = Modifier.size(56.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Warning,
              contentDescription = stringResource(R.string.cd_offline_icon),
              tint = TamiAmber,
              modifier = Modifier.size(28.dp),
            )
          }
        }

        Text(
          text =
            stringResource(
              if (errorState.isOffline) {
                R.string.error_no_connection_title
              } else {
                R.string.error_load_failed_title
              }
            ),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )

        Text(
          text =
            stringResource(
              if (errorState.isOffline) {
                R.string.error_no_connection_message
              } else {
                R.string.error_load_failed_message
              }
            ),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(4.dp))

        Button(
          onClick = onRetry,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("retry_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = TamiAmber,
              contentColor = CosmicBlack,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(R.string.action_retry),
            style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}

@Composable
fun MissingPermissionsBanner(
  visible: Boolean,
  onGrantPermissions: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(),
    exit = fadeOut(),
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
  ) {
    Surface(
      modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
      shape = RoundedCornerShape(18.dp),
      color = GlassSurface.copy(alpha = 0.96f),
      border = BorderStroke(1.dp, TamiAmber.copy(alpha = 0.55f)),
      tonalElevation = 6.dp,
    ) {
      Row(
        modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Notifications,
          contentDescription = null,
          tint = TamiAmber,
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.permission_banner_title),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.permission_banner_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = onGrantPermissions,
          modifier = Modifier.heightIn(min = 48.dp).testTag("grant_permissions_button"),
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = TamiAmber,
              contentColor = CosmicBlack,
            ),
        ) {
          Text(
            text = stringResource(R.string.permission_grant_action),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          )
        }
        androidx.compose.material3.IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("dismiss_permissions_banner_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.update_action_later),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun BackgroundLocationPromptDialog(
  optionLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      color = GlassSurface,
      border = BorderStroke(1.dp, GlassOutline),
      tonalElevation = 6.dp,
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = NeonCyan.copy(alpha = 0.14f),
          modifier = Modifier.size(56.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.LocationOn,
              contentDescription = null,
              tint = NeonCyan,
              modifier = Modifier.size(28.dp),
            )
          }
        }

        Text(
          text = stringResource(R.string.bg_location_dialog_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )

        Text(
          text = stringResource(R.string.bg_location_dialog_message, optionLabel),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier =
              Modifier.weight(1f).heightIn(min = 48.dp).testTag("bg_location_later_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, GlassOutline),
          ) {
            Text(
              text = stringResource(R.string.bg_location_later),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Button(
            onClick = onConfirm,
            modifier =
              Modifier.weight(1f).heightIn(min = 48.dp).testTag("bg_location_confirm_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = NeonCyan,
                contentColor = CosmicBlack,
              ),
          ) {
            Text(
              text = stringResource(R.string.bg_location_confirm),
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}

@Composable
fun UpdateAvailableDialog(
  update: AppUpdateInfo,
  onUpdateNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.padding(24.dp).widthIn(max = 440.dp).fillMaxWidth(),
      shape = RoundedCornerShape(26.dp),
      color = GlassSurface,
      border = BorderStroke(1.dp, TamiAmber.copy(alpha = 0.6f)),
      tonalElevation = 8.dp,
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_tami_logo),
          contentDescription = stringResource(R.string.cd_app_logo),
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(68.dp).clip(RoundedCornerShape(18.dp)),
        )

        Text(
          text = stringResource(R.string.update_dialog_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )

        Surface(
          shape = CircleShape,
          color = TamiAmber.copy(alpha = 0.16f),
          border = BorderStroke(1.dp, TamiAmber.copy(alpha = 0.5f)),
        ) {
          Text(
            text = stringResource(R.string.update_version_badge, update.versionName),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TamiAmber,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }

        if (update.features.isNotEmpty()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = DeepNavy,
            border = BorderStroke(1.dp, GlassOutline),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = stringResource(R.string.update_features_header),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = NeonCyan,
              )
              update.features.forEach { feature ->
                Row(
                  verticalAlignment = Alignment.Top,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = TamiAmber,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp),
                  )
                  Text(
                    text = feature,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("update_later_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, GlassOutline),
          ) {
            Text(
              text = stringResource(R.string.update_action_later),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          Button(
            onClick = onUpdateNow,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("update_now_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = TamiAmber,
                contentColor = CosmicBlack,
              ),
          ) {
            Text(
              text = stringResource(R.string.update_action_now),
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}

@Composable
fun PrivacyBlackCurtain(
  visible: Boolean,
  modifier: Modifier = Modifier,
) {
  if (visible) {
    Box(
      modifier = modifier.fillMaxSize().background(CosmicBlack).testTag("privacy_black_curtain")
    )
  }
}

@Composable
fun RemoteLostLockdownOverlay(modifier: Modifier = Modifier) {
  BackHandler(enabled = true) {
    // Impenetrable lockdown: consume all back presses.
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(CosmicBlack)
        .pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent()
            }
          }
        }
        .padding(horizontal = 20.dp)
        .testTag("remote_lost_lockdown_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Text(
        text = "!",
        style =
          MaterialTheme.typography.headlineSmall.copy(
            fontFamily = QuicksandFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 46.sp,
          ),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("lost_device_exclamation"),
      )

      Text(
        text = stringResource(R.string.lost_device_unavailable_message),
        style =
          MaterialTheme.typography.bodyMedium.copy(
            fontFamily = QuicksandFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
          ),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier = Modifier.testTag("lost_device_message"),
      )
    }
  }
}
