package com.letter.zeropwa.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import com.letter.zeropwa.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val label: String, @StringRes val labelRes: Int) {
    FOLLOW_SYSTEM("跟随系统", R.string.pref_theme_system),
    LIGHT("浅色模式", R.string.pref_theme_light),
    DARK("深色模式", R.string.pref_theme_dark)
}

enum class PwaSortOrder(val label: String, val sqlOrderBy: String, @StringRes val labelRes: Int) {
    MANUAL("自定义排序", "sort_order ASC, created_at DESC", R.string.sort_manual),
    LAST_OPENED("最近使用优先", "last_opened_at DESC, created_at DESC", R.string.sort_last_opened),
    NAME("应用名称 (A-Z)", "name COLLATE NOCASE ASC", R.string.sort_name),
    CREATED_AT("创建时间优先", "created_at DESC", R.string.sort_created_at)
}

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("zero_pwa_preferences", Context.MODE_PRIVATE)

    var themeMode: AppThemeMode
        get() {
            val name = prefs.getString(KEY_THEME_MODE, AppThemeMode.FOLLOW_SYSTEM.name)
            return try {
                AppThemeMode.valueOf(name ?: AppThemeMode.FOLLOW_SYSTEM.name)
            } catch (_: Exception) {
                AppThemeMode.FOLLOW_SYSTEM
            }
        }
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.name).apply()

    var isDynamicColorEnabled: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
        set(value) = prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, value).apply()

    var defaultImmersiveStatusBar: Boolean
        get() = prefs.getBoolean(KEY_DEFAULT_IMMERSIVE, true)
        set(value) = prefs.edit().putBoolean(KEY_DEFAULT_IMMERSIVE, value).apply()

    var defaultAllowMultipleWindows: Boolean
        get() = prefs.getBoolean(KEY_DEFAULT_ALLOW_MULTI, false)
        set(value) = prefs.edit().putBoolean(KEY_DEFAULT_ALLOW_MULTI, value).apply()

    var defaultFloatingToolHandle: Boolean
        get() = prefs.getBoolean(KEY_DEFAULT_FLOATING_HANDLE, true)
        set(value) = prefs.edit().putBoolean(KEY_DEFAULT_FLOATING_HANDLE, value).apply()

    var defaultSplashScreen: Boolean
        get() = prefs.getBoolean(KEY_DEFAULT_SPLASH_SCREEN, true)
        set(value) = prefs.edit().putBoolean(KEY_DEFAULT_SPLASH_SCREEN, value).apply()

    /**
     * 是否启用桌面图标长按弹出的动态快捷菜单。
     * 默认开启，但仅「手动加入」的 PWA 才会出现在菜单中。
     */
    var enableShortcutMenu: Boolean
        get() = prefs.getBoolean(KEY_ENABLE_SHORTCUT_MENU, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLE_SHORTCUT_MENU, value).apply()

    var pwaSortOrder: PwaSortOrder
        get() {
            val name = prefs.getString(KEY_PWA_SORT_ORDER, PwaSortOrder.MANUAL.name)
            return try {
                PwaSortOrder.valueOf(name ?: PwaSortOrder.MANUAL.name)
            } catch (_: Exception) {
                PwaSortOrder.MANUAL
            }
        }
        set(value) = prefs.edit().putString(KEY_PWA_SORT_ORDER, value.name).apply()

    companion object {
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_DYNAMIC_COLOR = "key_dynamic_color"
        private const val KEY_DEFAULT_IMMERSIVE = "key_default_immersive"
        private const val KEY_DEFAULT_ALLOW_MULTI = "key_default_allow_multi"
        private const val KEY_DEFAULT_FLOATING_HANDLE = "key_default_floating_handle"
        private const val KEY_DEFAULT_SPLASH_SCREEN = "key_default_splash_screen"
        private const val KEY_PWA_SORT_ORDER = "key_pwa_sort_order"
        private const val KEY_ENABLE_SHORTCUT_MENU = "key_enable_shortcut_menu"
    }
}

object AppThemeState {
    private var initialized = false
    private val _themeMode = MutableStateFlow(AppThemeMode.FOLLOW_SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(false)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _pwaSortOrder = MutableStateFlow(PwaSortOrder.MANUAL)
    val pwaSortOrder: StateFlow<PwaSortOrder> = _pwaSortOrder.asStateFlow()

    private val _shortcutMenuEnabled = MutableStateFlow(true)
    val shortcutMenuEnabled: StateFlow<Boolean> = _shortcutMenuEnabled.asStateFlow()

    fun init(context: Context) {
        if (!initialized) {
            val prefs = AppPreferences(context.applicationContext)
            _themeMode.value = prefs.themeMode
            _dynamicColor.value = prefs.isDynamicColorEnabled
            _pwaSortOrder.value = prefs.pwaSortOrder
            _shortcutMenuEnabled.value = prefs.enableShortcutMenu
            initialized = true
        }
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        val prefs = AppPreferences(context.applicationContext)
        prefs.themeMode = mode
        _themeMode.value = mode
    }

    fun setDynamicColor(context: Context, enabled: Boolean) {
        val prefs = AppPreferences(context.applicationContext)
        prefs.isDynamicColorEnabled = enabled
        _dynamicColor.value = enabled
    }

    fun setSortOrder(context: Context, order: PwaSortOrder) {
        val prefs = AppPreferences(context.applicationContext)
        prefs.pwaSortOrder = order
        _pwaSortOrder.value = order
    }

    fun setShortcutMenuEnabled(context: Context, enabled: Boolean) {
        val prefs = AppPreferences(context.applicationContext)
        prefs.enableShortcutMenu = enabled
        _shortcutMenuEnabled.value = enabled
    }
}
