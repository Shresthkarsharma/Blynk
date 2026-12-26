package com.example.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.data.model.GifFrameStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppPreferences {
    private const val PREFS_NAME = "blynk_prefs"
    private const val KEY_AMBIENT_LIGHT_ENABLED = "ambient_light_enabled"
    private const val KEY_WAKE_SCREEN_ON_CONNECT = "wake_screen_on_connect"
    private const val KEY_AUTO_POPUP_SPECIFIC_ONLY = "auto_popup_specific_only"
    private const val KEY_GIF_FRAME_STYLE = "gif_frame_style"

    private val _ambientLightEnabled = MutableStateFlow(true)
    val ambientLightEnabled: StateFlow<Boolean> = _ambientLightEnabled.asStateFlow()

    private val _wakeScreenOnConnect = MutableStateFlow(false)
    val wakeScreenOnConnect: StateFlow<Boolean> = _wakeScreenOnConnect.asStateFlow()

    private val _autoPopupSpecificDevicesOnly = MutableStateFlow(false)
    val autoPopupSpecificDevicesOnly: StateFlow<Boolean> = _autoPopupSpecificDevicesOnly.asStateFlow()

    private val _gifFrameStyle = MutableStateFlow(GifFrameStyle.AURORA_RING)
    val gifFrameStyle: StateFlow<GifFrameStyle> = _gifFrameStyle.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private fun prefs(context: Context): SharedPreferences =
        cachedPrefs ?: context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .also { cachedPrefs = it }

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val shared = prefs(context)
            _ambientLightEnabled.value = shared.getBoolean(KEY_AMBIENT_LIGHT_ENABLED, true)
            _wakeScreenOnConnect.value = shared.getBoolean(KEY_WAKE_SCREEN_ON_CONNECT, false)
            _autoPopupSpecificDevicesOnly.value = shared.getBoolean(KEY_AUTO_POPUP_SPECIFIC_ONLY, false)
            val savedFrame = shared.getString(KEY_GIF_FRAME_STYLE, GifFrameStyle.AURORA_RING.name)
            _gifFrameStyle.value = GifFrameStyle.entries.firstOrNull { it.name == savedFrame }
                ?: GifFrameStyle.AURORA_RING
            initialized = true
        }
    }

    fun isAmbientLightEnabled(context: Context): Boolean {
        init(context)
        return _ambientLightEnabled.value
    }

    fun setAmbientLightEnabled(context: Context, enabled: Boolean) {
        init(context)
        _ambientLightEnabled.value = enabled
        prefs(context).edit { putBoolean(KEY_AMBIENT_LIGHT_ENABLED, enabled) }
    }

    fun isWakeScreenOnConnectEnabled(context: Context): Boolean {
        init(context)
        return _wakeScreenOnConnect.value
    }

    fun setWakeScreenOnConnectEnabled(context: Context, enabled: Boolean) {
        init(context)
        _wakeScreenOnConnect.value = enabled
        prefs(context).edit { putBoolean(KEY_WAKE_SCREEN_ON_CONNECT, enabled) }
    }

    fun isAutoPopupSpecificDevicesOnly(context: Context): Boolean {
        init(context)
        return _autoPopupSpecificDevicesOnly.value
    }

    fun setAutoPopupSpecificDevicesOnly(context: Context, enabled: Boolean) {
        init(context)
        _autoPopupSpecificDevicesOnly.value = enabled
        prefs(context).edit { putBoolean(KEY_AUTO_POPUP_SPECIFIC_ONLY, enabled) }
    }

    fun getGifFrameStyle(context: Context): GifFrameStyle {
        init(context)
        return _gifFrameStyle.value
    }

    fun setGifFrameStyle(context: Context, style: GifFrameStyle) {
        init(context)
        _gifFrameStyle.value = style
        prefs(context).edit { putString(KEY_GIF_FRAME_STYLE, style.name) }
    }
}
