package com.pocketagent.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pocketagent.app.ui.theme.AccentBlue
import com.pocketagent.app.ui.theme.StatusAmber
import com.pocketagent.app.ui.theme.StatusGreen
import com.pocketagent.app.ui.theme.SurfaceCard
import com.pocketagent.app.ui.theme.SurfaceDeep
import com.pocketagent.app.ui.theme.TextPrimary
import com.pocketagent.app.ui.theme.TextSecondary

@Composable
fun PermissionsHubScreen(
    isAccessibilityEnabled: Boolean,
    refreshTrigger: Int,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Read live state each recomposition triggered on resume.
    @Suppress("UNUSED_EXPRESSION")
    refreshTrigger

    val hasMic = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    val hasOverlay = Settings.canDrawOverlays(context)

    val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val isBatteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceDeep)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Grant only the capabilities you want PocketAgent to use.",
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        item {
            PermissionCard(
                title = "Microphone",
                description = "Required for continuous voice commands and Live Call speech recognition.",
                granted = hasMic,
                actionLabel = "Grant",
                onAction = onRequestMicPermission
            )
        }

        item {
            PermissionCard(
                title = "Display Over Other Apps",
                description = "Shows the draggable floating voice orb when you leave PocketAgent during a Live Call.",
                granted = hasOverlay,
                actionLabel = "Open Settings",
                onAction = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            )
        }

        item {
            PermissionCard(
                title = "Accessibility Service",
                description = "Lets PocketAgent read visible screen text, tap labels, type text, swipe, and navigate.",
                granted = isAccessibilityEnabled,
                actionLabel = "Enable",
                onAction = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )
        }

        item {
            PermissionCard(
                title = "Notifications",
                description = "Shows the ongoing Live Call notification with quick Mute and Stop buttons (Android 13+).",
                granted = hasNotifications,
                actionLabel = "Allow",
                onAction = onRequestNotificationPermission
            )
        }

        item {
            PermissionCard(
                title = "Battery Optimization Exemption",
                description = "Helps keep the floating orb and voice loop responsive in the background.",
                granted = isBatteryExempt,
                actionLabel = "Allow",
                onAction = {
                    @SuppressLint("BatteryLife")
                    val intent = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                    runCatching { context.startActivity(intent) }.onFailure {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val badgeColor = if (granted) StatusGreen else StatusAmber
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceCard)
            .border(1.dp, badgeColor.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (granted) "ON" else "OFF",
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        Spacer(Modifier.width(12.dp))

        Button(
            onClick = onAction,
            enabled = !granted,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentBlue,
                disabledContainerColor = Color.White.copy(alpha = 0.08f)
            )
        ) {
            Text(
                text = if (granted) "Granted" else actionLabel,
                fontSize = 12.sp
            )
        }
    }
}
