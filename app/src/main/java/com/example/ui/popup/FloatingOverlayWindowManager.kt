package com.example.ui.popup

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.bluetooth.BluetoothEventBus
import com.example.bluetooth.PopupTriggerEvent
import com.example.bluetooth.PopupTriggerReason
import com.example.data.db.DeviceRepository
import com.example.data.model.DeviceProfile
import com.example.data.prefs.AppPreferences
import com.example.security.CooldownLimiter
import com.example.security.InputSanitizer
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightState
import com.example.ui.theme.AuraPodTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Displays the floating Blynk bottom popup card directly over the Home Screen and other apps
 * via WindowManager (TYPE_APPLICATION_OVERLAY) without stealing focus, dimming the screen,
 * or opening MainActivity.
 */
object FloatingOverlayWindowManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val refreshLimiter = CooldownLimiter(defaultCooldownMs = 1_500L, maxTrackedKeys = 16)

    private var activeRootViewRef: WeakReference<FrameLayout>? = null
    private var activeWindowManager: WindowManager? = null
    private var activeOwner: OverlayLifecycleOwner? = null
    private var pendingPreviewRunnable: Runnable? = null
    private val activeEventFlow = MutableStateFlow<PopupTriggerEvent?>(null)
    private val activeInitialDeviceFlow = MutableStateFlow<DeviceProfile?>(null)

    val isOverlayActive: Boolean
        get() {
            val root = activeRootViewRef?.get() ?: return false
            return root.isAttachedToWindow && activeEventFlow.value != null
        }

    fun canDrawOverlays(context: Context): Boolean = runCatching {
        Settings.canDrawOverlays(context)
    }.getOrDefault(false)

    fun createOverlaySettingsIntent(context: Context): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        "package:${context.packageName}".toUri()
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Sends the user to their Android Home Screen and floats the real system overlay card
     * right above the navigation bar so they can preview how it appears outside the app.
     */
    fun previewOverHomeScreen(
        context: Context,
        deviceId: Long,
        reason: PopupTriggerReason = PopupTriggerReason.CONNECTED,
        initialDevice: DeviceProfile? = null
    ): Boolean {
        val appContext = context.applicationContext
        if (!canDrawOverlays(appContext)) return false
        runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
            )
        }
        pendingPreviewRunnable?.let { mainHandler.removeCallbacks(it) }
        val previewTask = Runnable {
            pendingPreviewRunnable = null
            showOverlayWindow(
                context = appContext,
                event = PopupTriggerEvent(deviceId = deviceId, reason = reason),
                initialDevice = initialDevice,
                isFromPreview = true
            )
        }
        pendingPreviewRunnable = previewTask
        mainHandler.postDelayed(previewTask, 220L)
        return true
    }

    /**
     * Dispatches a popup card for connect, disconnect, pairing, or low battery, failing closed
     * when "Display over other apps" (SYSTEM_ALERT_WINDOW) is not granted:
     * 1. Screen interactive & app in foreground -> in-app overlay via BluetoothEventBus.
     * 2. Background / Home Screen / Over other apps with overlay permission -> floating WindowManager card.
     * 3. Lock screen with Wake Screen opted-in (and overlay permission or pre-Q) -> translucent PopupCardActivity.
     * 4. Overlay permission denied -> never draws TYPE_APPLICATION_OVERLAY; queues for next in-app resume
     *    (low-battery alerts additionally fall back to a status-bar notification in AuraPodNotifier).
     */
    fun surfacePopupCard(
        context: Context,
        deviceId: Long,
        reason: PopupTriggerReason,
        initialDevice: DeviceProfile? = null
    ): Boolean {
        val appContext = context.applicationContext
        val event = PopupTriggerEvent(deviceId = deviceId, reason = reason)

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isInteractive = powerManager?.isInteractive != false
        val allowWake = AppPreferences.isWakeScreenOnConnectEnabled(appContext)

        if (isInteractive && BluetoothEventBus.isAppForeground && BluetoothEventBus.tryEmitLive(event)) {
            return true
        }

        if (canDrawOverlays(appContext)) {
            if (isInteractive) {
                return showOverlayWindow(appContext, event, initialDevice = initialDevice)
            }
            if (allowWake) {
                val launched = launchTranslucentActivity(appContext, event)
                if (launched) return true
            }
            BluetoothEventBus.setPendingPopup(event)
            return false
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && (isInteractive || allowWake)) {
            if (launchTranslucentActivity(appContext, event)) return true
        }

        BluetoothEventBus.setPendingPopup(event)
        return false
    }

    private fun launchTranslucentActivity(appContext: Context, event: PopupTriggerEvent): Boolean = runCatching {
        appContext.startActivity(
            PopupCardActivity.createIntent(
                context = appContext,
                deviceId = event.deviceId,
                reason = event.reason
            )
        )
        true
    }.getOrDefault(false)

    private fun resolveOverlayContext(appContext: Context, windowType: Int): Pair<Context, WindowManager?> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dm = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            if (display != null) {
                val winCtx = runCatching {
                    appContext.createDisplayContext(display).createWindowContext(windowType, null)
                }.getOrNull()
                if (winCtx != null) {
                    val wm = winCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                    if (wm != null) {
                        return ContextThemeWrapper(winCtx, R.style.Theme_AuraPod_Popup) to wm
                    }
                }
            }
        }
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        return ContextThemeWrapper(appContext, R.style.Theme_AuraPod_Popup) to wm
    }

    @VisibleForTesting
    internal fun buildOverlayLayoutParams(
        windowType: Int,
        bottomInsetFallbackPx: Int = 0
    ): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            // FLAG_NOT_FOCUSABLE ensures the floating popup never steals focus or dismisses keyboards
            // from underlying apps or the Home Screen, while FLAG_WATCH_OUTSIDE_TOUCH delivers outside taps.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = WindowInsets.Type.statusBars() or
                    WindowInsets.Type.navigationBars() or
                    WindowInsets.Type.displayCutout()
                isFitInsetsIgnoringVisibility = false
            } else if (bottomInsetFallbackPx > 0) {
                y = bottomInsetFallbackPx
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    fun showOverlayWindow(
        context: Context,
        event: PopupTriggerEvent,
        initialDevice: DeviceProfile? = null,
        isFromPreview: Boolean = false
    ): Boolean {
        val appContext = context.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return showOverlayWindowOnMain(appContext, event, initialDevice, isFromPreview)
        }
        val result = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        val posted = mainHandler.post {
            try {
                result.set(showOverlayWindowOnMain(appContext, event, initialDevice, isFromPreview))
            } finally {
                latch.countDown()
            }
        }
        if (!posted) return false
        return try {
            if (latch.await(1_500L, TimeUnit.MILLISECONDS)) {
                result.get()
            } else {
                false
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private fun showOverlayWindowOnMain(
        appContext: Context,
        event: PopupTriggerEvent,
        initialDevice: DeviceProfile?,
        isFromPreview: Boolean
    ): Boolean {
            if (!isFromPreview) {
                pendingPreviewRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingPreviewRunnable = null
            }
            if (!canDrawOverlays(appContext)) {
                BluetoothEventBus.setPendingPopup(event)
                return false
            }

            if (initialDevice != null && initialDevice.id == event.deviceId) {
                activeInitialDeviceFlow.value = initialDevice
            } else if (activeInitialDeviceFlow.value?.id != event.deviceId) {
                activeInitialDeviceFlow.value = null
            }

            val existingRoot = activeRootViewRef?.get()
            if (existingRoot != null && existingRoot.isAttachedToWindow) {
                activeEventFlow.value = event
                return true
            } else if (existingRoot != null || activeOwner != null) {
                // Recover cleanly if the OS detached a previous overlay window externally.
                dismissOverlayInternal()
                if (initialDevice != null && initialDevice.id == event.deviceId) {
                    activeInitialDeviceFlow.value = initialDevice
                }
            }

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val (themedContext, windowManager) = resolveOverlayContext(appContext, windowType)
            if (windowManager == null) {
                val launched = launchTranslucentActivity(appContext, event)
                if (!launched) {
                    BluetoothEventBus.setPendingPopup(event)
                }
                return launched
            }

            AppPreferences.init(appContext)
            activeEventFlow.value = event

            val owner = OverlayLifecycleOwner()

            val rootContainer = object : FrameLayout(themedContext) {
                override fun onTouchEvent(motionEvent: MotionEvent): Boolean {
                    if (motionEvent.action == MotionEvent.ACTION_OUTSIDE) {
                        performClick()
                        return true
                    }
                    return super.onTouchEvent(motionEvent)
                }

                override fun performClick(): Boolean {
                    super.performClick()
                    dismissOverlayInternal()
                    return true
                }
            }

            rootContainer.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) {
                    if (activeRootViewRef?.get() === v) {
                        activeRootViewRef = null
                        activeWindowManager = null
                        val detachedOwner = activeOwner
                        activeOwner = null
                        activeEventFlow.value = null
                        activeInitialDeviceFlow.value = null
                        detachedOwner?.destroy()
                    }
                }
            })

            val composeView = ComposeView(themedContext).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent {
                    val currentEvent by activeEventFlow.collectAsStateWithLifecycle()
                    val trigger = currentEvent ?: return@setContent
                    val preloadedDevice by activeInitialDeviceFlow.collectAsStateWithLifecycle()
                    val initialForTrigger = preloadedDevice?.takeIf { it.id == trigger.deviceId }
                    val repository = remember { DeviceRepository.getInstance(appContext) }
                    val ambientFlow = remember { AmbientLightAdapter.observeAmbientLight(appContext) }
                    val ambientEnabled by AppPreferences.ambientLightEnabled.collectAsStateWithLifecycle()
                    val ambientState by ambientFlow.collectAsStateWithLifecycle(initialValue = AmbientLightState())
                    val deviceFlow = remember(trigger.deviceId) {
                        if (trigger.deviceId > 0L) repository.observeById(trigger.deviceId) else flowOf(null)
                    }
                    val device by deviceFlow.collectAsStateWithLifecycle(initialValue = initialForTrigger)
                    var seenNonNullDevice by remember(trigger.deviceId) { mutableStateOf(initialForTrigger != null) }
                    var pairingReplayKey by remember(trigger.deviceId, trigger.triggerNonce) { mutableIntStateOf(0) }
                    val scope = rememberCoroutineScope()

                    LaunchedEffect(trigger.deviceId) {
                        val exists = withContext(Dispatchers.IO) {
                            trigger.deviceId > 0L && repository.getById(trigger.deviceId) != null
                        }
                        if (!exists) {
                            dismissOverlayInternal()
                        }
                    }

                    LaunchedEffect(device) {
                        if (device != null) {
                            seenNonNullDevice = true
                        } else if (seenNonNullDevice) {
                            dismissOverlayInternal()
                        }
                    }

                    LaunchedEffect(trigger.deviceId, trigger.reason, device?.effectiveBattery) {
                        val target = device ?: return@LaunchedEffect
                        if (trigger.reason != PopupTriggerReason.DISCONNECTED &&
                            target.effectiveBattery == null &&
                            !target.macAddress.isNullOrBlank()
                        ) {
                            val mac = InputSanitizer.sanitizeMacAddress(target.macAddress) ?: return@LaunchedEffect
                            if (refreshLimiter.tryAcquire("overlay_auto:$mac", cooldownMs = 3_000L)) {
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
                        val resolvedReason = if (pairingReplayKey > 0) PopupTriggerReason.PAIRING else trigger.reason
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
                                triggerNonce = trigger.triggerNonce + pairingReplayKey,
                                isSystemOverlay = true,
                                ambientLightState = ambientState,
                                ambientAdaptationEnabled = ambientEnabled,
                                autoDismissMillis = dismissDelayMs,
                                onDismiss = { dismissOverlayIfMatching(trigger.triggerNonce) },
                                onCustomizeTheme = { target ->
                                    dismissOverlayInternal()
                                    runCatching {
                                        appContext.startActivity(
                                            Intent(appContext, MainActivity::class.java).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                putExtra(MainActivity.EXTRA_SKIP_SPLASH, true)
                                                putExtra(MainActivity.EXTRA_OPEN_THEME_DEVICE_ID, target.id)
                                            }
                                        )
                                    }
                                },
                                onOpenLowBatteryDetails = { target ->
                                    dismissOverlayInternal()
                                    runCatching {
                                        appContext.startActivity(
                                            Intent(appContext, MainActivity::class.java).apply {
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                putExtra(MainActivity.EXTRA_SKIP_SPLASH, true)
                                                putExtra(MainActivity.EXTRA_OPEN_ALERTS_DEVICE_ID, target.id)
                                            }
                                        )
                                    }
                                },
                                onOpenBluetoothSettings = {
                                    dismissOverlayInternal()
                                    runCatching {
                                        appContext.startActivity(
                                            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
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
                                            // Ignore transient GATT/DB refresh failure in overlay.
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            rootContainer.setViewTreeLifecycleOwner(owner)
            rootContainer.setViewTreeSavedStateRegistryOwner(owner)
            rootContainer.setViewTreeViewModelStoreOwner(owner)
            rootContainer.addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )

            val navBarFallbackPx = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                resolveNavigationBarHeightPx(themedContext)
            } else {
                0
            }
            val params = buildOverlayLayoutParams(
                windowType = windowType,
                bottomInsetFallbackPx = navBarFallbackPx
            )

            owner.create()
            val added = runCatching {
                windowManager.addView(rootContainer, params)
                true
            }.getOrDefault(false)

            if (added) {
                owner.startAndResume()
                activeRootViewRef = WeakReference(rootContainer)
                activeWindowManager = windowManager
                activeOwner = owner
                return true
            } else {
                owner.destroy()
                activeEventFlow.value = null
                activeInitialDeviceFlow.value = null
                val launched = launchTranslucentActivity(appContext, event)
                if (!launched) {
                    BluetoothEventBus.setPendingPopup(event)
                }
                return launched
            }
    }

    private fun resolveNavigationBarHeightPx(context: Context): Int {
        val resId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resId > 0) {
            context.resources.getDimensionPixelSize(resId)
        } else {
            (context.resources.displayMetrics.density * 24f).toInt()
        }
    }

    fun dismiss() {
        mainHandler.post { dismissOverlayInternal() }
    }

    private fun dismissOverlayIfMatching(expectedTriggerNonce: Long) {
        val current = activeEventFlow.value
        if (current == null || current.triggerNonce == expectedTriggerNonce) {
            dismissOverlayInternal()
        }
    }

    private fun dismissOverlayInternal() {
        pendingPreviewRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingPreviewRunnable = null
        val root = activeRootViewRef?.get()
        val wm = activeWindowManager
        val owner = activeOwner
        activeRootViewRef = null
        activeWindowManager = null
        activeOwner = null
        activeEventFlow.value = null
        activeInitialDeviceFlow.value = null

        if (root != null && wm != null) {
            runCatching { wm.removeViewImmediate(root) }
        }
        owner?.destroy()
    }

    private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateRegistryController = SavedStateRegistryController.create(this)
        override val viewModelStore = ViewModelStore()

        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateRegistryController.savedStateRegistry

        fun create() {
            savedStateRegistryController.performAttach()
            savedStateRegistryController.performRestore(null)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }

        fun startAndResume() {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun destroy() {
            runCatching {
                if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                }
                if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                }
                if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
                    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
                }
            }
            viewModelStore.clear()
        }
    }
}
