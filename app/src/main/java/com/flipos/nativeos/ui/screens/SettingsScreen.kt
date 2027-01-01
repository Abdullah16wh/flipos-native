package com.flipos.nativeos.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flipos.nativeos.model.*
import com.flipos.nativeos.ui.components.QamSlider
import com.flipos.nativeos.ui.components.QamToggle
import com.flipos.nativeos.state.FlipOsUiState
import com.flipos.nativeos.ui.theme.SteamColors

@Composable
fun SettingsScreen(
    state: FlipOsUiState,
    onSelectCategory: (SettingsCategory) -> Unit,
    onUpdateSettings: ((FlipSettings) -> FlipSettings) -> Unit,
    onOpenPanel: (String) -> Unit,
    onOpenRetroid: (String) -> Unit,
    onOpenDefaultLauncher: () -> Unit,
    onOpenStoragePermission: () -> Unit,
    onRecheckProbe: () -> Unit,
    onSwitchDesktop: () -> Unit
) {
    val s = state.settings
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(SteamColors.OledBlack)
    ) {
        // Left SteamOS Settings Sidebar
        Column(
            modifier = Modifier
                .width(235.dp)
                .fillMaxHeight()
                .background(SteamColors.DeckBg)
                .border(0.5.dp, SteamColors.BorderSubtle)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "SETTINGS",
                color = SteamColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
            SettingsCategory.entries.forEach { cat ->
                val active = state.settingsCategory == cat
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) SteamColors.SteamBlue.copy(alpha = 0.22f) else Color.Transparent)
                        .border(1.dp, if (active) SteamColors.SteamBlue else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { onSelectCategory(cat) }
                        .padding(horizontal = 12.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = cat.label,
                        color = if (active) Color.White else SteamColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Right Settings Content Pane
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(state.settingsCategory.label, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            HorizontalDivider(color = SteamColors.BorderSubtle)

            when (state.settingsCategory) {
                SettingsCategory.GENERAL -> {
                    OutlinedTextField(
                        value = s.userName,
                        onValueChange = { v -> onUpdateSettings { it.copy(userName = v) } },
                        label = { Text("Profile Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    QamToggle("Play SteamOS Boot Splash on Startup", s.playBootSplash) { c ->
                        onUpdateSettings { it.copy(playBootSplash = c) }
                    }
                    QamToggle("24-Hour Clock Format", s.use24HourClock) { c ->
                        onUpdateSettings { it.copy(use24HourClock = c) }
                    }
                    Button(
                        onClick = onSwitchDesktop,
                        colors = ButtonDefaults.buttonColors(containerColor = SteamColors.SteamBlue),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Switch to SteamOS Desktop Mode")
                    }
                }
                SettingsCategory.DISPLAY -> {
                    QamSlider("OLED Brightness", "${s.brightnessPercent}%", s.brightnessPercent.toFloat(), 10f..100f) { v ->
                        onUpdateSettings { it.copy(brightnessPercent = v.toInt()) }
                    }
                    QamToggle("Night Mode (Warm OLED Filter)", s.nightMode) { c ->
                        onUpdateSettings { it.copy(nightMode = c) }
                    }
                    QamToggle("Lock Landscape Orientation", s.forceLandscape) { c ->
                        onUpdateSettings { it.copy(forceLandscape = c) }
                    }
                    OutlinedButton(onClick = { onOpenPanel("display") }, shape = RoundedCornerShape(10.dp)) {
                        Text("Open Android Display Settings")
                    }
                }
                SettingsCategory.AUDIO -> {
                    QamSlider("System Volume", "${s.volumePercent}%", s.volumePercent.toFloat(), 0f..100f) { v ->
                        onUpdateSettings { it.copy(volumePercent = v.toInt(), muted = false) }
                    }
                    QamToggle("Mute Audio", s.muted) { c -> onUpdateSettings { it.copy(muted = c) } }
                    QamToggle("Haptic Navigation Feedback", s.hapticsEnabled) { c -> onUpdateSettings { it.copy(hapticsEnabled = c) } }
                    QamSlider("Haptic Strength", "${s.hapticStrength}%", s.hapticStrength.toFloat(), 10f..100f) { v ->
                        onUpdateSettings { it.copy(hapticStrength = v.toInt()) }
                    }
                }
                SettingsCategory.CONTROLLER -> {
                    ControllerLayout.entries.forEach { layout ->
                        val active = s.controllerLayout == layout
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) SteamColors.SteamBlue.copy(alpha = 0.22f) else SteamColors.DeckSurface)
                                .clickable { onUpdateSettings { it.copy(controllerLayout = layout) } }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(layout.label, color = Color.White, fontSize = 13.sp)
                            if (active) Icon(Icons.Rounded.Check, contentDescription = null, tint = SteamColors.SteamBlue)
                        }
                    }
                    QamSlider("Analog Stick Deadzone", "${s.deadzonePercent}%", s.deadzonePercent.toFloat(), 8f..35f) { v ->
                        onUpdateSettings { it.copy(deadzonePercent = v.toInt()) }
                    }
                }
                SettingsCategory.NETWORK -> {
                    SettingsInfoCard(
                        "Wi-Fi Status" to if (state.network.wifiConnected) "${state.network.ssid.ifBlank { "Connected" }} (${state.network.band})" else "Disconnected",
                        "IPv4 Address" to state.network.ipAddress.ifBlank { "—" },
                        "Link Speed" to if (state.network.linkSpeedMbps > 0) "${state.network.linkSpeedMbps} Mbps" else "—",
                        "Bluetooth" to if (state.network.bluetoothEnabled) "On (${state.network.bluetoothDeviceCount} paired)" else "Off"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onOpenPanel("wifi") }, colors = ButtonDefaults.buttonColors(containerColor = SteamColors.SteamBlue)) {
                            Text("Android Wi-Fi Panel")
                        }
                        OutlinedButton(onClick = { onOpenPanel("bluetooth") }) {
                            Text("Bluetooth Settings")
                        }
                    }
                }
                SettingsCategory.HARDWARE -> {
                    SettingsInfoCard(
                        "Native Core" to if (state.telemetry.rustEngineActive) "Rust libflipos_core.so (JNI)" else "Fallback",
                        "Device" to "${Build.MANUFACTURER} ${Build.MODEL}",
                        "Android / Kernel" to "Android ${Build.VERSION.RELEASE} · ${state.telemetry.kernelVersion}",
                        "Root (Magisk/KSU)" to if (state.hardwareProbe.hasRoot) "Active (uid=0)" else "Unrooted Stock",
                        "Detected Nodes" to "Fan: ${state.hardwareProbe.fanNodes.size} · LED: ${state.hardwareProbe.ledNodes.size} · CPU: ${state.hardwareProbe.cpuNodes.size}"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onRecheckProbe, colors = ButtonDefaults.buttonColors(containerColor = SteamColors.SteamBlue)) {
                            Text("Re-Scan Hardware")
                        }
                        OutlinedButton(onClick = { onOpenRetroid("handheld") }) {
                            Text("Retroid Handheld Settings")
                        }
                    }
                }
                SettingsCategory.SYSTEM -> {
                    Text(
                        text = "FlipOS Native declares Android Home Launcher support. Set it as your default Home app to boot straight into SteamOS Gaming Mode on your Retroid Pocket Flip 2.",
                        color = SteamColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = onOpenDefaultLauncher,
                        colors = ButtonDefaults.buttonColors(containerColor = SteamColors.SteamGreen),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Set FlipOS as Default Home Launcher")
                    }
                    OutlinedButton(
                        onClick = onOpenStoragePermission,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Grant All Files Access (for Desktop Dolphin & ROMs)")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsInfoCard(vararg rows: Pair<String, String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SteamColors.DeckSurface)
            .border(1.dp, SteamColors.BorderSubtle, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { (k, v) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(k, color = SteamColors.TextSecondary, fontSize = 12.sp)
                Text(v, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
