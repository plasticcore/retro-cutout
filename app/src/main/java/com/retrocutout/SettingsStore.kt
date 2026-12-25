package com.retrocutout

import android.content.Context
import android.content.SharedPreferences

/** 设置项的共享常量与读写（设置 App 和注入到 RetroArch 的控制器都用这份定义）。 */
object SettingsStore {

    const val AUTHORITY = "com.retrocutout.settings"
    const val URI = "content://com.retrocutout.settings/settings"

    // 设置 App 自己的 SharedPreferences（ContentProvider 读这里）
    const val PREFS = "settings"
    const val KEY_MODE = "mode"
    const val KEY_WIDTH = "width"
    const val KEY_SHIFT = "shift"

    const val MODE_FILL = 0
    const val MODE_CUSTOM = 1
    const val MODE_AVOID = 2

    const val MIN_WIDTH = 608
    const val MAX_WIDTH = 904
    const val MIN_SHIFT = 0
    const val MAX_SHIFT = 296
    const val DEFAULT_WIDTH = 736
    const val DEFAULT_SHIFT = 168     // 904 - 736，右对齐

    const val ACTION_SET = "com.retrocutout.SET"
    const val ACTION_TOGGLE = "com.retrocutout.TOGGLE"

    data class State(val mode: Int, val width: Int, val shift: Int)

    fun modeName(mode: Int): String = when (mode) {
        MODE_FILL -> "fill"
        MODE_AVOID -> "avoid"
        else -> "custom"
    }

    fun modeFromName(name: String?): Int? = when (name?.lowercase()) {
        "fill" -> MODE_FILL
        "custom" -> MODE_CUSTOM
        "avoid" -> MODE_AVOID
        else -> null
    }

    fun load(context: Context): State {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val width = p.getInt(KEY_WIDTH, DEFAULT_WIDTH).coerceIn(MIN_WIDTH, MAX_WIDTH)
        val defaultShift = (MAX_WIDTH - width).coerceIn(MIN_SHIFT, MAX_SHIFT)
        val shift = p.getInt(KEY_SHIFT, defaultShift).coerceIn(MIN_SHIFT, MAX_SHIFT)
        val mode = p.getInt(KEY_MODE, MODE_FILL).let {
            if (it in MODE_FILL..MODE_AVOID) it else MODE_FILL
        }
        return State(mode, width, shift)
    }

    fun save(context: Context, state: State) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_MODE, state.mode)
            .putInt(KEY_WIDTH, state.width.coerceIn(MIN_WIDTH, MAX_WIDTH))
            .putInt(KEY_SHIFT, state.shift.coerceIn(MIN_SHIFT, MAX_SHIFT))
            .apply()
    }
}
