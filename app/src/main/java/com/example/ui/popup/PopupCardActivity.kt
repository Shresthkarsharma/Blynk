package com.example.ui.popup

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.bluetooth.BluetoothEventBus
import com.example.bluetooth.PopupTriggerReason
import com.example.data.db.DeviceRepository
import com.example.data.prefs.AppPreferences
import com.example.security.CooldownLimiter
import com.example.security.InputSanitizer
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightState
import com.example.ui.theme.AuraPodTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PopupCardActivity : ComponentActivity() {

    companion object {
        const val EXTRA_DEVICE_ID = "extra_device_id"
        const val EXTRA_IS_PAIRING = "extra_is_pairing"
        const val EXTRA_TRIGGER_REASON = "extra_trigger_reason"

        private val refreshLimiter = CooldownLimiter(defaultCooldownMs = 1_500L, maxTrackedKeys = 16)

        fun createIntent(
            context: Context,
            deviceId: Long,
            isPairingCelebration: Boolean
        ): Intent = createIntent(
            context = context,
            deviceId = deviceId,
            reason = if (isPairingCelebration) PopupTriggerReason.PAIRING else PopupTriggerReason.CONNECTED
        )

        fun createIntent(
            context: Context,
            deviceId: Long,
            reason: PopupTriggerReason
        ): Intent = Intent(context, PopupCardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_DEVICE_ID, deviceId)
            putExtra(EXTRA_TRIGGER_REASON, reason.name)
            putExtra(EXTRA_IS_PAIRING, reason == PopupTriggerReason.PAIRING)
        }
    }

    private val activeDeviceId = mutableLongStateOf(-1L)
    private val activeTriggerReason = mutableStateOf(PopupTriggerReason.CONNECTED)
    private val activeTriggerNonce = mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppPreferences.init(applicationContext)

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isInteractive = powerManager?.isInteractive != false
        val allowWake = AppPreferences.isWakeScreenOnConnectEnabled(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && (allowWake || isInteractive)) {
            if (allowWake) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            }
        } else if (!isInteractive && !allowWake) {
            finish()
            return
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        readIntentExtras(intent)

        val repository = DeviceRepository.getInstance(applicationContext)
        val ambientFlow = AmbientLightAdapter.observeAmbientLight(applicationContext)

        setContent {
            val requestedDeviceId = activeDeviceId.longValue
            val requestedReason = activeTriggerReason.value
            val requestedNonce = activeTriggerNonce.longValue
            var resolvedId by remember(requestedDeviceId) { mutableLongStateOf(requestedDeviceId) }
            var pairingReplayKey by remember(requestedDeviceId, requestedReason, requestedNonce) { mutableIntStateOf(0) }
            val ambientEnabled by AppPreferences.ambientLightEnabled.collectAsStateWithLifecycle()
            val ambientState by ambientFlow.collectAsStateWithLifecycle(initialValue = AmbientLightState())
            val scope = rememberCoroutineScope()

            LaunchedEffect(requestedDeviceId) {
                val existsOrFallback = withContext(Dispatchers.IO) {
                    if (requestedDeviceId > 0L) {
                        if (repository.getById(requestedDeviceId) != null) requestedDeviceId else -1L
                    } else {
                        repository.getSnapshot().firstOrNull()?.id ?: -1L
                    }
                }
                if (existsOrFallback <= 0L) {
                    if (!isFinishing) finish()
                } else {
                    resolvedId = existsOrFallback
                }
            }

            val deviceFlow = remember(resolvedId) {
                if (resolvedId > 0L) repository.observeById(resolvedId) else flowOf(null)
            }
            val device by deviceFlow.collectAsStateWithLifecycle(initialValue = null)
            var seenNonNullDevice by remember(resolvedId) { mutableStateOf(false) }

            LaunchedEffect(device) {
                if (device != null) {
                    seenNonNullDevice = true
                } else if (seenNonNullDevice) {
                    if (!isFinishing) finish()
                }
            }

            LaunchedEffect(resolvedId, requestedReason, device?.effectiveBattery) {
                val target = device ?: return@LaunchedEffect
                if (requestedReason != PopupTriggerReason.DISCONNECTED &&
                    target.effectiveBattery == null &&
                    !target.macAddress.isNullOrBlank()
                ) {
                    val mac = InputSanitizer.sanitizeMacAddress(target.macAddress) ?: return@LaunchedEffect
                    if (refreshLimiter.tryAcquire("auto:$mac", cooldownMs = 3_000L)) {
                        withContext(Dispatchers.IO) {
                            runCatching { repository.refreshLiveBattery(target) }
                        }
                    }
                }
            }

            device?.let { activeDevice ->
                val adapted = AmbientLightAdapter.adaptVisuals(
                    baseAccent = Color(activeDevice.accentColorArgb),
                    baseGlow = activeDevice.glowIntensity,
                    ambientState = ambientState,
                    isAdaptationEnabled = ambientEnabled
                )
                val resolvedReason = if (pairingReplayKey > 0) PopupTriggerReason.PAIRING else requestedReason
                val dismissDelayMs = when (resolvedReason) {
                    PopupTriggerReason.DISCONNECTED -> 6_000L
                    PopupTriggerReason.LOW_BATTERY -> 10_000L
                    PopupTriggerReason.PAIRING -> null
                    PopupTriggerReason.CONNECTED -> 9_000L
                }
                AuraPodTheme(accentColor = adapted.accentColor) {
                    FloatingConnectionPopupOverlay(
                        device = activeDevice,
                        triggerReason = resolvedReason,
                        triggerNonce = requestedNonce + pairingReplayKey,
                        ambientLightState = ambientState,
                        ambientAdaptationEnabled = ambientEnabled,
                        autoDismissMillis = dismissDelayMs,
                        onDismiss = { if (!isFinishing) finish() },
                        onCustomizeTheme = { target ->
                            runCatching {
                                startActivity(
                                    Intent(this@PopupCardActivity, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        putExtra(MainActivity.EXTRA_SKIP_SPLASH, true)
                                        putExtra(MainActivity.EXTRA_OPEN_THEME_DEVICE_ID, target.id)
                                    }
                                )
                            }
                            if (!isFinishing) finish()
                        },
                        onOpenLowBatteryDetails = { target ->
                            runCatching {
                                startActivity(
                                    Intent(this@PopupCardActivity, MainActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        putExtra(MainActivity.EXTRA_SKIP_SPLASH, true)
                                        putExtra(MainActivity.EXTRA_OPEN_ALERTS_DEVICE_ID, target.id)
                                    }
                                )
                            }
                            if (!isFinishing) finish()
                        },
                        onOpenBluetoothSettings = {
                            runCatching {
                                startActivity(
                                    Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                            if (!isFinishing) finish()
                        },
                        onReplayPairingFx = { pairingReplayKey += 1 },
                        onRefreshBattery = { target ->
                            val mac = InputSanitizer.sanitizeMacAddress(target.macAddress)
                                ?: return@FloatingConnectionPopupOverlay
                            if (!refreshLimiter.tryAcquire(mac)) return@FloatingConnectionPopupOverlay
                            scope.launch(Dispatchers.IO) {
                                try {
                                    repository.refreshLiveBattery(target)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    // Avoid crashing popup on transient GATT/DB failure.
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntentExtras(intent)
    }

    private fun readIntentExtras(intent: Intent?) {
        activeDeviceId.longValue = runCatching {
            intent?.getLongExtra(EXTRA_DEVICE_ID, -1L) ?: -1L
        }.getOrDefault(-1L)

        val reasonName = runCatching { intent?.getStringExtra(EXTRA_TRIGGER_REASON) }.getOrNull()
        val parsed = PopupTriggerReason.entries.firstOrNull { it.name == reasonName }
        val legacyPairing = runCatching {
            intent?.getBooleanExtra(EXTRA_IS_PAIRING, false) ?: false
        }.getOrDefault(false)

        activeTriggerReason.value = parsed ?: if (legacyPairing) {
            PopupTriggerReason.PAIRING
        } else {
            PopupTriggerReason.CONNECTED
        }
        activeTriggerNonce.longValue = BluetoothEventBus.nextTriggerNonce()
    }
}
