package com.safehear.app.model

enum class MonitorMode {
    SMART,
    CONTINUOUS
}

enum class SoundType(val arLabel: String, val enLabel: String, val defaultPriority: PriorityLevel) {
    CAR_HORN("زمور سيارة", "Car Horn", PriorityLevel.HIGH),
    SIREN_ALARM("إنذار / سرينة", "Siren / Alarm", PriorityLevel.HIGH),
    HUMAN_SHOUT("نداء بشري", "Human Call / Shout", PriorityLevel.MEDIUM),
    LOUD_SPIKE("صوت مرتفع مفاجئ", "Sudden Loud Sound", PriorityLevel.MEDIUM)
}

enum class PriorityLevel(val arLabel: String, val enLabel: String) {
    HIGH("أولوية عالية", "High Priority"),
    MEDIUM("أولوية متوسطة", "Medium Priority"),
    LOW("منخفضة", "Low")
}

enum class HeadsetType(val arLabel: String, val enLabel: String) {
    BLUETOOTH("سماعة بلوتوث متصلة", "Bluetooth Headset Connected"),
    WIRED("سماعة سلكية متصلة", "Wired Headset Connected"),
    SPEAKER("سماعة الهاتف فقط (بدون هيدفون)", "Phone Speaker (No Headset)")
}

data class AlertEvent(
    val id: Long = System.currentTimeMillis(),
    val soundType: SoundType,
    val priority: PriorityLevel,
    val decibels: Int,
    val timestampText: String
)

data class SafeHearSettings(
    val mode: MonitorMode = MonitorMode.SMART,
    val sensitivity: Float = 0.6f,           // 0.2 (Busy street) to 0.95 (Quiet street)
    val passthroughGain: Float = 1.2f,       // 0.4x to 2.5x
    val vibrationEnabled: Boolean = true,
    val audioAlertEnabled: Boolean = true,
    val smartAutoPassthrough: Boolean = true,
    val detectHorn: Boolean = true,
    val detectSiren: Boolean = true,
    val detectShout: Boolean = true,
    val isArabic: Boolean = true
)

data class SafeHearUiState(
    val isMonitoring: Boolean = false,
    val isPassthroughActive: Boolean = false,
    val currentDb: Int = 0,
    val ambientFloorDb: Int = 35,
    val headsetType: HeadsetType = HeadsetType.SPEAKER,
    val headsetName: String = "",
    val lastDetectedText: String = "",
    val settings: SafeHearSettings = SafeHearSettings(),
    val alerts: List<AlertEvent> = emptyList()
)
