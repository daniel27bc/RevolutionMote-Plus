package dev.pepotech.pepomote.server.remote

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pepotech.pepomote.R
import dev.pepotech.pepomote.server.ServerCard
import dev.pepotech.pepomote.server.ServerForegroundService
import dev.pepotech.pepomote.ui.theme.PepoColors

/**
 * Tarjeta en el Modo Servidor para preparar el control por Wi-Fi de ratón
 * (Servicio de accesibilidad), teclado (IME remoto) y pantalla compartida
 * opcional sin usar Bluetooth.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun RemoteInputCard(resumeVersion: Int, onError: (String) -> Unit) {
    val context = LocalContext.current
    val status by RemoteInputHub.status.collectAsState()
    val screenSharing by ScreenCaptureHub.active.collectAsState()

    val screenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ServerForegroundService.startScreenShare(context, result.resultCode, data)
        }
    }

    LaunchedEffect(resumeVersion) {
        RemoteInputHub.refreshStatus(context)
    }

    fun openIntent(intent: Intent, fallbackMsg: Int) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            onError(context.getString(fallbackMsg))
        }
    }

    ServerCard {
        Text(stringResource(R.string.server_wifi_kbm_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.server_wifi_kbm_intro), style = MaterialTheme.typography.bodyMedium)

        // 1. Ratón y gestos (Accesibilidad)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(if (status.accessibilityActive) PepoColors.Ok else PepoColors.Warn, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.server_remote_mouse_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(
                        if (status.accessibilityActive) R.string.server_remote_state_ready
                        else R.string.server_remote_state_pending
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (status.accessibilityActive) PepoColors.Ok else PepoColors.Warn
                )
            }
            Text(stringResource(R.string.server_remote_mouse_hint), style = MaterialTheme.typography.bodySmall, color = PepoColors.TextDim)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    openIntent(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), R.string.server_app_info_missing)
                }) {
                    Text(stringResource(R.string.server_remote_mouse_action))
                }
                if (!status.accessibilityActive && Build.VERSION.SDK_INT >= 33) {
                    OutlinedButton(onClick = {
                        openIntent(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                            R.string.server_app_info_missing
                        )
                    }) {
                        Text(stringResource(R.string.server_remote_restricted_action), color = PepoColors.Blue)
                    }
                }
            }
            if (!status.accessibilityActive && Build.VERSION.SDK_INT >= 33) {
                Text(
                    stringResource(R.string.server_remote_restricted_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = PepoColors.TextDim
                )
            }
        }

        HorizontalDivider(color = PepoColors.CardBorder)

        // 2. Teclado Wi-Fi (IME remoto)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val kbColor = when {
                status.keyboardReady -> PepoColors.Ok
                status.imeEnabled -> PepoColors.Blue
                else -> PepoColors.Warn
            }
            val kbState = when {
                status.keyboardReady -> R.string.server_remote_kb_selected
                status.imeEnabled -> R.string.server_remote_kb_enabled
                else -> R.string.server_remote_state_pending
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(kbColor, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.server_remote_kb_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(stringResource(kbState), style = MaterialTheme.typography.labelMedium, color = kbColor)
            }
            Text(stringResource(R.string.server_remote_kb_hint), style = MaterialTheme.typography.bodySmall, color = PepoColors.TextDim)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!status.imeEnabled) {
                    Button(onClick = {
                        openIntent(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS), R.string.server_app_info_missing)
                    }) {
                        Text(stringResource(R.string.server_remote_kb_enable))
                    }
                } else {
                    OutlinedButton(onClick = {
                        openIntent(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS), R.string.server_app_info_missing)
                    }) {
                        Text(stringResource(R.string.server_remote_kb_enable), color = PepoColors.Blue)
                    }
                }
                Button(
                    enabled = status.imeEnabled,
                    onClick = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showInputMethodPicker()
                    }
                ) {
                    Text(stringResource(R.string.server_remote_kb_pick))
                }
            }
        }

        HorizontalDivider(color = PepoColors.CardBorder)

        // 3. Pantalla compartida opcional (táctil directo desde el otro móvil)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .background(if (screenSharing) PepoColors.Ok else PepoColors.TextDim, CircleShape)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.server_screen_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(
                        if (screenSharing) R.string.server_screen_state_on
                        else R.string.server_screen_state_off
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (screenSharing) PepoColors.Ok else PepoColors.TextDim
                )
            }
            Text(stringResource(R.string.server_screen_hint), style = MaterialTheme.typography.bodySmall, color = PepoColors.TextDim)
            if (screenSharing) {
                OutlinedButton(onClick = { ServerForegroundService.stopScreenShare(context) }) {
                    Text(stringResource(R.string.server_screen_stop), color = PepoColors.Error)
                }
            } else {
                Button(onClick = {
                    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                    if (mgr == null) {
                        onError(context.getString(R.string.server_screen_unavailable))
                    } else {
                        runCatching { screenLauncher.launch(mgr.createScreenCaptureIntent()) }
                            .onFailure { onError(context.getString(R.string.server_screen_unavailable)) }
                    }
                }) {
                    Text(stringResource(R.string.server_screen_start))
                }
            }
        }
    }
}
