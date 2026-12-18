package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.assistant.AssistOverlayActivity
import com.example.model.CompanionAvatarSkin
import com.example.service.ScreenCaptureService
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AgentViewModel

@Composable
fun PowersScreen(
    viewModel: AgentViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ext = LocalAgentColors.current
    val strings = LocalAppStrings.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isAccessibilityOn by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val isOverlayRunning by viewModel.isOverlayRunning.collectAsStateWithLifecycle()
    val isWakeWordRunning by viewModel.isWakeWordRunning.collectAsStateWithLifecycle()
    val isScreenShareActive by viewModel.isScreenShareActive.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            val intent = Intent(context, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, res.resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, res.data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    val wakePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true
        if (micGranted) {
            viewModel.toggleWakeWordService(true)
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .background(ext.background)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.powersTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Manage animated display overlay, screen vision, wake word, and device control.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Animated Display Overlay Avatar Selector
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Animated Overlay Companion",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            CompanionAvatarSkin.entries.forEach { skin ->
                                val selected = skin == settings.avatarSkin
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(86.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (selected) ext.accent.copy(alpha = 0.14f)
                                            else ext.surfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) ext.accent else ext.hairline,
                                            RoundedCornerShape(16.dp)
                                        )
                                        .clickable { viewModel.selectAvatarSkin(skin) }
                                        .padding(10.dp)
                                        .testTag("skin_option_${skin.id}")
                                ) {
                                    Image(
                                        painter = painterResource(skin.drawableRes),
                                        contentDescription = skin.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = skin.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. Floating Overlay & Edge Glow
            item {
                PowerToggleCard(
                    icon = Icons.Rounded.Layers,
                    title = "Floating Companion & Edge Glow",
                    subtitle = if (hasOverlayPermission) {
                        "Show your animated companion over any app + full-screen AI border glow."
                    } else {
                        "Requires 'Display over other apps' permission to float on home screen."
                    },
                    statusText = when {
                        isOverlayRunning -> "Active"
                        hasOverlayPermission -> "Ready"
                        else -> "Permission Needed"
                    },
                    isPositive = isOverlayRunning || hasOverlayPermission,
                    checked = isOverlayRunning,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable && !hasOverlayPermission) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        } else {
                            viewModel.toggleOverlayService(wantEnable)
                        }
                    },
                    switchTag = "overlay_power_switch",
                    footerContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!hasOverlayPermission) {
                                Button(
                                    onClick = {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = ext.accent),
                                    modifier = Modifier.testTag("grant_overlay_button")
                                ) {
                                    Text("Grant Overlay", color = Color.Black)
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.triggerTestEdgeGlow() },
                                modifier = Modifier.testTag("test_edge_glow_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = ext.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Test Edge Glow", color = TextPrimary)
                            }
                        }
                    }
                )
            }

            // 2. Background Wake Word
            item {
                PowerToggleCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Background Wake Word",
                    subtitle = "Say \"${settings.wakePhrase}\" anytime — auto-recovering continuous mic.",
                    statusText = if (isWakeWordRunning) "Listening" else "Standby",
                    isPositive = isWakeWordRunning,
                    checked = isWakeWordRunning,
                    onCheckedChange = { enable ->
                        if (enable) {
                            val micOk = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                            } else {
                                true
                            }
                            if (micOk && notifOk) {
                                viewModel.toggleWakeWordService(true)
                            } else {
                                val perms = buildList {
                                    add(Manifest.permission.RECORD_AUDIO)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }.toTypedArray()
                                wakePermLauncher.launch(perms)
                            }
                        } else {
                            viewModel.toggleWakeWordService(false)
                        }
                    },
                    switchTag = "wake_word_switch"
                )
            }

            // 3. Screen Share Vision
            item {
                PowerToggleCard(
                    icon = Icons.Rounded.ScreenshotMonitor,
                    title = "Live Screen Share Vision",
                    subtitle = "Let AGENT AI see your screen in real time to answer questions or help reply.",
                    statusText = if (isScreenShareActive) "Sharing" else "Off",
                    isPositive = isScreenShareActive,
                    checked = isScreenShareActive,
                    onCheckedChange = { enable ->
                        if (enable) {
                            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
                        } else {
                            viewModel.stopScreenShare()
                        }
                    },
                    switchTag = "screen_share_switch"
                )
            }

            // 4. Default Digital Assistant
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Assistant,
                                contentDescription = null,
                                tint = ext.accent
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Default Digital Assistant",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Set AGENT AI as your phone's default assistant for instant edge glow launch.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.accent),
                                modifier = Modifier.testTag("set_default_assistant_button")
                            ) {
                                Text("Set Default Assistant", color = Color.Black)
                            }
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(context, AssistOverlayActivity::class.java)
                                            .putExtra(AssistOverlayActivity.EXTRA_AUTO_LISTEN, false)
                                    )
                                },
                                modifier = Modifier.testTag("launch_assist_hud_button")
                            ) {
                                Text("Preview Assist HUD", color = TextPrimary)
                            }
                        }
                    }
                }
            }

            // 5. Accessibility Screen Control
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = null,
                                tint = if (isAccessibilityOn) ext.success else ext.accent
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Accessibility Screen Control",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (isAccessibilityOn) {
                                        "Connected — AGENT AI can read UI elements, tap, scroll, and type."
                                    } else {
                                        "Enable 'AGENT AI Screen Control' in Android Accessibility settings."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                label = if (isAccessibilityOn) "Connected" else "Inactive",
                                positive = isAccessibilityOn
                            )
                        }
                        Button(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ext.surfaceElevated),
                            modifier = Modifier.testTag("open_accessibility_settings_button")
                        ) {
                            Text(
                                text = if (isAccessibilityOn) "Manage Accessibility" else "Enable Accessibility",
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            if (actionLogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent Device Actions",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(actionLogs.take(8), key = { it.id }) { log ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ext.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.hairline, RoundedCornerShape(14.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${log.actionType} ${log.target}".trim(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = log.resultStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (log.succeeded) ext.success else ErrorCrimson
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerToggleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    statusText: String,
    isPositive: Boolean,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String,
    footerContent: (@Composable () -> Unit)? = null
) {
    val ext = LocalAgentColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ext.surfaceGlass,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) ext.accent else TextSecondary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusPill(label = statusText, positive = isPositive)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = ext.accent
                    ),
                    modifier = Modifier.testTag(switchTag)
                )
            }
            footerContent?.invoke()
        }
    }
}

@Composable
private fun StatusPill(label: String, positive: Boolean) {
    val ext = LocalAgentColors.current
    val tint = if (positive) ext.success else TextSecondary
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
