package com.retrocutout

import android.content.Context

/** 设置项共享常量与读写（设置 App、ContentProvider、注入到 RetroArch 的控制器都用这份定义）。 */
object SettingsStore {

    const val AUTHORITY = "com.retrocutout.settings"
    const val URI = "content://com.retrocutout.settings/settings"

    const val PREFS = "settings"
    const val KEY_MODE = "mode"
    const val KEY_WIDTH = "width"
    const val KEY_SHIFT = "shift"
    const val KEY_AVOID = "avoid_key"
    const val KEY_THEME = "theme"

    const val MODE_FILL = 0
    const val MODE_CUSTOM = 1
    const val MODE_AVOID = 2

    const val MIN_WIDTH = 608
    const val MAX_WIDTH = 904
    const val MIN_SHIFT = 0
    const val MAX_SHIFT = 296
    const val DEFAULT_WIDTH = 736
    const val DEFAULT_SHIFT = 168     // 904 - 736，右对齐

    // 避让组合键：电源键 + 该键。按键名与 evdev 的 BTN_* 一致；DPAD_* 表示十字方向轴。
    const val DEFAULT_AVOID = "BTN_START"   // START
    val avoidOptions: List<Pair<String, String>> = listOf(
        "BTN_START" to "START",
        "BTN_NORTH" to "Y",
        "DPAD_DOWN" to "十字下",
        "DPAD_UP" to "十字上",
        "BTN_WEST" to "X",
        "BTN_EAST" to "B",
        "BTN_GAMEPAD" to "A",
        "BTN_SELECT" to "SELECT",
        "BTN_TL" to "L1",
        "BTN_TR" to "R1"
    )

    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    const val ACTION_SET = "com.retrocutout.SET"
    const val ACTION_TOGGLE = "com.retrocutout.TOGGLE"

    data class State(
        val mode: Int,
        val width: Int,
        val shift: Int,
        val avoidKey: String = DEFAULT_AVOID
    )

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

    private fun validAvoid(key: String?): String =
        avoidOptions.firstOrNull { it.first == key }?.first ?: DEFAULT_AVOID

    fun load(context: Context): State {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val width = p.getInt(KEY_WIDTH, DEFAULT_WIDTH).coerceIn(MIN_WIDTH, MAX_WIDTH)
        val defaultShift = (MAX_WIDTH - width).coerceIn(MIN_SHIFT, MAX_SHIFT)
        val shift = p.getInt(KEY_SHIFT, defaultShift).coerceIn(MIN_SHIFT, MAX_SHIFT)
        val mode = p.getInt(KEY_MODE, MODE_FILL).let {
            if (it in MODE_FILL..MODE_AVOID) it else MODE_FILL
        }
        val avoid = validAvoid(p.getString(KEY_AVOID, DEFAULT_AVOID))
        return State(mode, width, shift, avoid)
    }

    fun save(context: Context, state: State) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_MODE, state.mode)
            .putInt(KEY_WIDTH, state.width.coerceIn(MIN_WIDTH, MAX_WIDTH))
            .putInt(KEY_SHIFT, state.shift.coerceIn(MIN_SHIFT, MAX_SHIFT))
            .putString(KEY_AVOID, validAvoid(state.avoidKey))
            .apply()
    }

    fun loadTheme(context: Context): Int {
        val t = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_THEME, THEME_SYSTEM)
        return if (t in THEME_SYSTEM..THEME_DARK) t else THEME_SYSTEM
    }

    fun saveTheme(context: Context, theme: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_THEME, theme)
            .apply()
    }
}
