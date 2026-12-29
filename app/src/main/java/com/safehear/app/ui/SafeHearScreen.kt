package com.safehear.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.safehear.app.model.*

@Composable
fun SafeHearScreen(
    state: SafeHearUiState,
    onToggleMonitoring: () -> Unit,
    onModeChange: (MonitorMode) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onGainChange: (Float) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onToggleAudioAlert: (Boolean) -> Unit,
    onToggleSmartPassthrough: (Boolean) -> Unit,
    onToggleHorn: (Boolean) -> Unit,
    onToggleSiren: (Boolean) -> Unit,
    onToggleShout: (Boolean) -> Unit,
    onToggleLanguage: () -> Unit,
    onClearAlerts: () -> Unit
) {
    val ar = state.settings.isArabic
    val layoutDir = if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Scaffold(
            containerColor = BgDark
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
            ) {
                // Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "SafeHear v0.2",
                                color = TextPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (ar) "اسمع العالم من حولك وابقَ منتبهاً" else "Hear the world. Stay aware.",
                                color = TextMuted,
                                fontSize = 13.sp
                            )
                        }
                        FilledTonalButton(
                            onClick = onToggleLanguage,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = SurfaceElevated,
                                contentColor = AccentBlue
                            )
                        ) {
                            Text(if (ar) "EN" else "عربي", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Hero Monitor Button & Live dB Meter
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (state.isMonitoring) AccentTeal.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(22.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val statusText = when {
                                !state.isMonitoring -> if (ar) "المراقبة متوقفة" else "Monitoring Stopped"
                                state.isPassthroughActive -> if (ar) "تمرير الصوت المحيط نشط الآن" else "Ambient Passthrough Active"
                                else -> if (ar) "جاري مراقبة الأصوات محلياً..." else "Monitoring Ambient Sounds Locally..."
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (state.isMonitoring) AccentTeal else TextMuted)
                                )
                                Text(
                                    text = statusText,
                                    color = if (state.isMonitoring) AccentTeal else TextMuted,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                            }

                            Button(
                                onClick = onToggleMonitoring,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (state.isMonitoring) DangerCoral else AccentTeal,
                                    contentColor = if (state.isMonitoring) Color.White else Color(0xFF04131A)
                                )
                            ) {
                                Icon(
                                    imageVector = if (state.isMonitoring) Icons.Rounded.Stop else Icons.Rounded.Hearing,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (state.isMonitoring) {
                                        if (ar) "إيقاف فوري" else "Instant Stop"
                                    } else {
                                        if (ar) "تشغيل المراقبة" else "Start Monitoring"
                                    },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Live dB Progress Bar
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (ar) "شدة الصوت المحيط" else "Ambient Sound Level",
                                        color = TextMuted,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "${state.currentDb} dB",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                val levelFraction = (state.currentDb / 100f).coerceIn(0f, 1f)
                                val barColor = when {
                                    state.currentDb >= 75 -> DangerCoral
                                    state.currentDb >= 58 -> WarnAmber
                                    else -> AccentTeal
                                }
                                LinearProgressIndicator(
                                    progress = { levelFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = barColor,
                                    trackColor = SurfaceElevated
                                )
                            }
                        }
                    }
                }

                // Mode Switcher (Smart vs Continuous)
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (ar) "وضع التشغيل" else "Operating Mode",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ModeButton(
                                    title = if (ar) "الوضع الذكي" else "Smart Mode",
                                    subtitle = if (ar) "تنبيه + تمرير عند الخطر" else "Alerts + burst passthrough",
                                    selected = state.settings.mode == MonitorMode.SMART,
                                    onClick = { onModeChange(MonitorMode.SMART) },
                                    modifier = Modifier.weight(1f)
                                )
                                ModeButton(
                                    title = if (ar) "الوضع المستمر" else "Continuous",
                                    subtitle = if (ar) "تمرير الصوت باستمرار" else "Always-on passthrough",
                                    selected = state.settings.mode == MonitorMode.CONTINUOUS,
                                    onClick = { onModeChange(MonitorMode.CONTINUOUS) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Status Tiles: Headset & Mic
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusTile(
                            icon = if (state.headsetType == HeadsetType.BLUETOOTH) Icons.Rounded.BluetoothAudio else Icons.Rounded.Headphones,
                            title = if (ar) "حالة السماعة" else "Headset",
                            value = if (state.headsetName.isNotBlank()) state.headsetName else {
                                if (ar) state.headsetType.arLabel else state.headsetType.enLabel
                            },
                            accent = if (state.headsetType != HeadsetType.SPEAKER) AccentTeal else WarnAmber,
                            modifier = Modifier.weight(1f)
                        )
                        StatusTile(
                            icon = Icons.Rounded.Mic,
                            title = if (ar) "الميكروفون" else "Microphone",
                            value = if (state.isMonitoring) {
                                if (ar) "نشط (محلي فقط)" else "Active (Local)"
                            } else {
                                if (ar) "جاهز" else "Ready"
                            },
                            accent = if (state.isMonitoring) AccentBlue else TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Speaker feedback safety hint
                if (state.headsetType == HeadsetType.SPEAKER) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = WarnAmber.copy(alpha = 0.14f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarnAmber)
                                Text(
                                    text = if (ar) {
                                        "وصّل سماعة بلوتوث أو سلكية لتفعيل تمرير الصوت المحيط بدون صفير."
                                    } else {
                                        "Connect Bluetooth or wired headphones to enable feedback-free ambient passthrough."
                                    },
                                    color = TextPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Sensitivity & Passthrough Controls
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (ar) "إعدادات الحساسية والصوت" else "Sensitivity & Audio",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )

                            val sensLabel = when {
                                state.settings.sensitivity < 0.42f -> if (ar) "شارع زحمة (منخفضة)" else "Busy Street (Low)"
                                state.settings.sensitivity < 0.72f -> if (ar) "متوسطة" else "Balanced"
                                else -> if (ar) "شارع هادي (عالية)" else "Quiet Street (High)"
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (ar) "حساسية الاكتشاف" else "Detection Sensitivity", color = TextMuted, fontSize = 13.sp)
                                Text(sensLabel, color = AccentTeal, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Slider(
                                value = state.settings.sensitivity,
                                onValueChange = onSensitivityChange,
                                valueRange = 0.2f..0.95f
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (ar) "قوة الصوت المحيط (Passthrough)" else "Ambient Passthrough Gain", color = TextMuted, fontSize = 13.sp)
                                Text("${"%.1f".format(state.settings.passthroughGain)}x", color = AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Slider(
                                value = state.settings.passthroughGain,
                                onValueChange = onGainChange,
                                valueRange = 0.4f..2.2f
                            )

                            SettingToggleRow(
                                label = if (ar) "تمرير الصوت 4 ثواني عند اكتشاف خطر" else "Auto 4s passthrough on alert",
                                checked = state.settings.smartAutoPassthrough,
                                onCheckedChange = onToggleSmartPassthrough
                            )
                            SettingToggleRow(
                                label = if (ar) "تنبيه صوتي داخل السماعة" else "In-headset alert tone",
                                checked = state.settings.audioAlertEnabled,
                                onCheckedChange = onToggleAudioAlert
                            )
                            SettingToggleRow(
                                label = if (ar) "التنبيه بالاهتزاز" else "Vibration alert",
                                checked = state.settings.vibrationEnabled,
                                onCheckedChange = onToggleVibration
                            )
                        }
                    }
                }

                // Target Sounds Selection
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (ar) "الأصوات المستهدفة" else "Target Sounds",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = state.settings.detectHorn,
                                    onClick = { onToggleHorn(!state.settings.detectHorn) },
                                    label = { Text(if (ar) "زمور" else "Horn") }
                                )
                                FilterChip(
                                    selected = state.settings.detectSiren,
                                    onClick = { onToggleSiren(!state.settings.detectSiren) },
                                    label = { Text(if (ar) "إنذار" else "Siren") }
                                )
                                FilterChip(
                                    selected = state.settings.detectShout,
                                    onClick = { onToggleShout(!state.settings.detectShout) },
                                    label = { Text(if (ar) "نداء" else "Shout") }
                                )
                            }
                        }
                    }
                }

                // Alerts Log Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (ar) "سجل التنبيهات (${state.alerts.size})" else "Alerts Log (${state.alerts.size})",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        if (state.alerts.isNotEmpty()) {
                            TextButton(onClick = onClearAlerts) {
                                Text(if (ar) "مسح السجل" else "Clear", color = TextMuted)
                            }
                        }
                    }
                }

                if (state.alerts.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (ar) "لا توجد تنبيهات مسجلة حتى الآن." else "No alerts detected yet.",
                                color = TextMuted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(state.alerts, key = { it.id }) { alert ->
                        AlertRowCard(alert = alert, isArabic = ar)
                    }
                }

                // Safety note
                item {
                    Text(
                        text = if (ar) {
                            "تنبيه: SafeHear أداة مساعدة للأمان وتعمل محلياً دون تسجيل الصوت، وليست بديلاً عن الانتباه الكامل للطريق."
                        } else {
                            "Note: SafeHear is an on-device safety assistant (no audio saved) and does not replace paying attention on the road."
                        },
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeButton(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) AccentTeal else Color.White.copy(alpha = 0.08f)
    val bgColor = if (selected) AccentTeal.copy(alpha = 0.14f) else SurfaceElevated
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        modifier = modifier.border(1.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                color = if (selected) AccentTeal else TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun StatusTile(
    icon: ImageVector,
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent)
            Text(title, color = TextMuted, fontSize = 12.sp)
            Text(value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
        }
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AlertRowCard(alert: AlertEvent, isArabic: Boolean) {
    val badgeColor = when (alert.priority) {
        PriorityLevel.HIGH -> DangerCoral
        PriorityLevel.MEDIUM -> WarnAmber
        PriorityLevel.LOW -> AccentBlue
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isArabic) alert.soundType.arLabel else alert.soundType.enLabel,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = "${alert.timestampText} • ${alert.decibels} dB",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeColor.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isArabic) alert.priority.arLabel else alert.priority.enLabel,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
