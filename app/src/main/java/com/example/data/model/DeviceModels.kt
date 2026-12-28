package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DeviceFormFactor(
    val displayName: String,
    val supportsDualBudsByDefault: Boolean
) {
    STEM_BUDS("Stem Earbuds", true),
    COMPACT_BUDS("Compact Buds", true),
    OVER_EAR("Over-Ear Studio", false),
    ON_EAR("On-Ear Classic", false),
    NECKBAND("Sport Neckband", false),
    GAMING_HEADSET("Gaming Headset", false),
    OPEN_EAR("Open-Ear Clip", true)
}

enum class ConnectionStatus {
    CONNECTED,
    PAIRING,
    DISCONNECTED
}

enum class PopupCardLook(
    val displayName: String,
    val subtitle: String,
    val isLightSurface: Boolean = false
) {
    CLEAN_SHEET("Pure Sheet", "Crisp floating white card", isLightSurface = true),
    OBSIDIAN_MATTE("Obsidian Matte", "Machined dark carbon"),
    AURORA_GLOW("Aurora Glow", "Ambient neon wash"),
    FROST_GLASS("Frosted Glass", "Smoked luminous sheen"),
    CYBER_FRAME("Cyber Frame", "Tech bracket perimeter"),
    TITANIUM_BRUSH("Titanium", "Brushed gunmetal alloy"),
    CERAMIC_PEARL("Pearl Ceramic", "Warm ivory porcelain", isLightSurface = true),
    MIDNIGHT_VELVET("Velvet Indigo", "Deep twilight satin"),
    SOLAR_MIST("Cloud Mist", "Airy tinted frosted white", isLightSurface = true),
    HOLO_PRISM("Holo Prism", "Diagonal iridescent sheen"),
    CARBON_WEAVE("Carbon Weave", "Textured graphite fiber"),
    STUDIO_GRID("Studio Grid", "Precision drafting surface")
}

enum class GifFrameStyle(
    val displayName: String,
    val subtitle: String,
    val isAnimatedFrame: Boolean = false
) {
    AURORA_RING("Aurora Ring", "Rotating iridescent halo", isAnimatedFrame = true),
    CYBER_VISOR("Cyber Visor", "HUD corner brackets"),
    NEON_PORTAL("Neon Portal", "Circular glowing orb", isAnimatedFrame = true),
    STUDIO_POLAROID("Studio Frame", "Frosted gallery bevel"),
    MINIMAL_EDGE("Minimal Edge", "Clean rounded glass"),
    PRISM_HEX("Prism Hex", "Chamfered octagonal bevel", isAnimatedFrame = true),
    VINYL_DISC("Vinyl Disc", "Spinning studio turntable", isAnimatedFrame = true),
    FILM_REEL("Cinema Reel", "35mm sprocket filmstrip"),
    SONIC_WAVE("Sonic Pulse", "Audio equalizer halo", isAnimatedFrame = true),
    LIQUID_CHROME("Liquid Chrome", "Brushed metallic double rim", isAnimatedFrame = true),
    STARBURST_HALO("Starburst", "Rotating radial light rays", isAnimatedFrame = true),
    FROST_CAPSULE("Frost Capsule", "Glass pill with corner rivets"),
    RADAR_SWEEP("Radar Sweep", "Scanning sonar arc", isAnimatedFrame = true),
    RETRO_CASSETTE("Cassette", "Analog tape window bezel"),
    SOLAR_ECLIPSE("Eclipse", "Crescent corona glow", isAnimatedFrame = true),
    DIAMOND_CUT("Diamond Cut", "Faceted double-bevel frame")
}

data class ThemeAccentPreset(
    val id: String,
    val name: String,
    val accentArgb: Long,
    val secondaryArgb: Long
)

object DeviceAccentPresets {
    val all: List<ThemeAccentPreset> = listOf(
        ThemeAccentPreset("blynk", "Blynk Violet", 0xFF7C4DFF, 0xFFC4B5FD),
        ThemeAccentPreset("oneui_blue", "Quick Blue", 0xFF1A73E8, 0xFF60A5FA),
        ThemeAccentPreset("cyan", "Ice Cyan", 0xFF22D3EE, 0xFF38BDF8),
        ThemeAccentPreset("emerald", "Mint Pulse", 0xFF10E58A, 0xFF2DD4BF),
        ThemeAccentPreset("magenta", "Neon Orchid", 0xFFF472B6, 0xFFC084FC),
        ThemeAccentPreset("crimson", "Coral Rose", 0xFFFB7185, 0xFFF43F5E),
        ThemeAccentPreset("amber", "Solar Amber", 0xFFFBBF24, 0xFFF59E0B),
        ThemeAccentPreset("titanium", "Brushed Silver", 0xFFCBD5E1, 0xFFE2E8F0),
        ThemeAccentPreset("lavender", "Soft Lilac", 0xFFA78BFA, 0xFFE9D5FF),
        ThemeAccentPreset("ice_blue", "Glacier", 0xFF7DD3FC, 0xFFBAE6FD),
        ThemeAccentPreset("sage", "Sage Frost", 0xFF86EFAC, 0xFF34D399),
        ThemeAccentPreset("sunset", "Sunset Peach", 0xFFFB923C, 0xFFFBBF24)
    )

    fun nearestSecondary(accentArgb: Long): Long =
        all.firstOrNull { it.accentArgb == accentArgb }?.secondaryArgb ?: accentArgb
}

@Entity(
    tableName = "device_profiles",
    indices = [Index(value = ["macAddress"], unique = true)]
)
data class DeviceProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val macAddress: String? = null,
    val name: String,
    val brand: String,
    val modelTag: String = "",
    val formFactorName: String = DeviceFormFactor.STEM_BUDS.name,
    val customPhotoUri: String? = null,
    val accentColorArgb: Long = 0xFF1A73E8,
    val glowIntensity: Float = 0.78f,
    val cardLookName: String = PopupCardLook.CLEAN_SHEET.name,
    val supportsDualBuds: Boolean = false,
    val primaryBattery: Int? = null,
    val leftBattery: Int? = null,
    val rightBattery: Int? = null,
    val caseBattery: Int? = null,
    val isCharging: Boolean = false,
    val connectionStatusName: String = ConnectionStatus.DISCONNECTED.name,
    val lowBatteryAlertsEnabled: Boolean = true,
    val lowBatteryThreshold: Int = 20,
    val lowBatteryAlertDispatched: Boolean = false,
    val autoPopupEnabled: Boolean = true,
    val isManualEntry: Boolean = false,
    val lastSyncedAt: Long = System.currentTimeMillis(),
    val batteryUpdatedAt: Long? = null
) {
    val formFactor: DeviceFormFactor
        get() = DeviceFormFactor.entries.firstOrNull { it.name == formFactorName }
            ?: DeviceFormFactor.STEM_BUDS

    val cardLook: PopupCardLook
        get() = PopupCardLook.entries.firstOrNull { it.name == cardLookName }
            ?: PopupCardLook.CLEAN_SHEET

    val connectionStatus: ConnectionStatus
        get() = ConnectionStatus.entries.firstOrNull { it.name == connectionStatusName }
            ?: ConnectionStatus.DISCONNECTED

    /**
     * True only when hardware reports distinct Left and Right earbud battery cells.
     * When a single battery is reported, the UI shows only that single connected battery.
     */
    val hasSplitCellTelemetry: Boolean
        get() = supportsDualBuds && leftBattery != null && rightBattery != null

    val singleConnectedBatteryLabel: String
        get() = when {
            leftBattery != null && rightBattery == null && primaryBattery == null -> "LEFT BUD"
            rightBattery != null && leftBattery == null && primaryBattery == null -> "RIGHT BUD"
            connectionStatus == ConnectionStatus.DISCONNECTED -> "LAST KNOWN BATTERY"
            else -> "CONNECTED BATTERY"
        }

    val effectiveBattery: Int?
        get() = primaryBattery ?: listOfNotNull(leftBattery, rightBattery).minOrNull()

    val lowestActiveBattery: Int?
        get() = listOfNotNull(primaryBattery, leftBattery, rightBattery).minOrNull()

    val isLowBattery: Boolean
        get() = (lowestActiveBattery ?: 100) < lowBatteryThreshold

    private fun formatRelativeAge(nowMs: Long, timestampMs: Long): String {
        val elapsedMin = ((nowMs - timestampMs).coerceAtLeast(0L)) / 60_000L
        return when {
            elapsedMin < 1L -> "just now"
            elapsedMin < 60L -> "${elapsedMin}m ago"
            elapsedMin < 1_440L -> "${elapsedMin / 60L}h ago"
            else -> "${elapsedMin / 1_440L}d ago"
        }
    }

    fun batteryUpdatedRelativeLabel(nowMs: Long = System.currentTimeMillis()): String? {
        if (effectiveBattery == null) return null
        val timestamp = batteryUpdatedAt ?: return null
        return "Updated ${formatRelativeAge(nowMs, timestamp)}"
    }

    fun batteryFreshnessLabel(nowMs: Long = System.currentTimeMillis()): String {
        val level = effectiveBattery
        if (level == null) return "BATTERY UNAVAILABLE"
        if (connectionStatus == ConnectionStatus.DISCONNECTED) {
            val timestamp = batteryUpdatedAt ?: lastSyncedAt
            return "LAST KNOWN · ${formatRelativeAge(nowMs, timestamp)}"
        }
        val age = batteryUpdatedAt?.let { formatRelativeAge(nowMs, it) }
        return when {
            isCharging -> if (age != null) "CHARGING · $age" else "CHARGING"
            level < lowBatteryThreshold -> if (age != null) "LOW CHARGE · $age" else "LOW CHARGE"
            age != null -> "Updated $age"
            else -> "CONNECTED"
        }
    }
}
