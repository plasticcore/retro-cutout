package com.retrocutout

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import java.lang.ref.WeakReference

/**
 * 窗口尺寸 / cutout 模式控制，运行在 RetroArch 进程内。
 *
 * 三种模式（只在背屏 display 1 生效）：
 *   FILL   铺满 904×572，画面伸到摄像头下面
 *   CUSTOM 自定义宽度（608..904）+ 向右平移（0..296），摄像头会覆盖一部分画面
 *   AVOID  避让摄像头，系统默认 608×572
 *
 * 主屏（display 0）永远恢复默认：不强制铺满，避免圆角裁切画面。
 *
 * 设置由设置 App 写入自己的 SharedPreferences，RetroArch 进程通过
 * SettingsProvider（content://com.retrocutout.settings/settings）读取；
 * 设置 App 修改时还会发 com.retrocutout.SET 广播实时应用。
 */
object CutoutController {

    const val ACTION_TOGGLE = "com.retrocutout.TOGGLE"
    const val ACTION_SET = "com.retrocutout.SET"
    const val ACTION_WIDTH_UP = "com.retrocutout.WIDTH_UP"
    const val ACTION_WIDTH_DOWN = "com.retrocutout.WIDTH_DOWN"

    /** 触发键：手机壳上的电源键（内核报 BTN_MODE），模块里 hook 用；实际主要靠脚本广播。 */
    val TRIGGER_KEYCODE: Int = KeyEvent.KEYCODE_BUTTON_MODE

    private const val PREFS = "retrocutout"
    private const val KEY_MODE = "mode"
    private const val KEY_WIDTH = "width"
    private const val KEY_SHIFT = "shift"
    private const val KEY_FILL_OLD = "fill"

    private const val CUTOUT_DEFAULT = 0       // LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
    private const val CUTOUT_SHORT_EDGES = 1   // LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    private const val CUTOUT_ALWAYS = 3        // LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS (API 30)

    private const val REAR_W = 904
    private const val AVOID_W = 608            // 904 - 296 摄像头挖孔
    private const val MIN_W = SettingsStore.MIN_WIDTH
    private const val MAX_W = SettingsStore.MAX_WIDTH
    private const val MIN_SHIFT = SettingsStore.MIN_SHIFT
    private const val MAX_SHIFT = SettingsStore.MAX_SHIFT
    private const val STEP = 64

    private var activityRef: WeakReference<Activity>? = null
    private var receiverRegistered = false
    private var mode = SettingsStore.MODE_FILL
    private var customWidth = SettingsStore.DEFAULT_WIDTH
    private var shiftX = SettingsStore.DEFAULT_SHIFT
    private var retryStep = 0

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val act = activityRef?.get() ?: return
            when (intent?.action) {
                ACTION_TOGGLE -> toggle(act)
                ACTION_SET -> handleSet(act, intent)
                ACTION_WIDTH_UP -> stepWidth(act, STEP)
                ACTION_WIDTH_DOWN -> stepWidth(act, -STEP)
            }
        }
    }

    fun attach(activity: Activity) {
        activityRef = WeakReference(activity)

        if (!receiverRegistered) {
            try {
                val filter = IntentFilter().apply {
                    addAction(ACTION_TOGGLE)
                    addAction(ACTION_SET)
                    addAction(ACTION_WIDTH_UP)
                    addAction(ACTION_WIDTH_DOWN)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activity.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    activity.registerReceiver(receiver, filter)
                }
                receiverRegistered = true
            } catch (t: Throwable) {
                // 广播不可用时还有按键 hook
            }
        }

        val st = queryProvider(activity)
        if (st != null) {
            mode = st.mode
            customWidth = st.width
            shiftX = st.shift
        } else {
            loadOldPrefs(activity)
        }
        retryStep = 0
        apply(activity, announce = false)
    }

    fun toggleFromAnywhere() {
        activityRef?.get()?.let { toggle(it) }
    }

    private fun queryProvider(activity: Activity): SettingsStore.State? {
        return try {
            activity.contentResolver
                .query(Uri.parse(SettingsStore.URI), null, null, null, null)
                ?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    val mi = c.getColumnIndex(SettingsStore.KEY_MODE)
                    val wi = c.getColumnIndex(SettingsStore.KEY_WIDTH)
                    val si = c.getColumnIndex(SettingsStore.KEY_SHIFT)
                    if (mi < 0 || wi < 0) return@use null
                    val m = c.getInt(mi).let {
                        if (it in SettingsStore.MODE_FILL..SettingsStore.MODE_AVOID) it
                        else SettingsStore.MODE_FILL
                    }
                    val w = c.getInt(wi).coerceIn(MIN_W, MAX_W)
                    val s = if (si >= 0) c.getInt(si).coerceIn(MIN_SHIFT, MAX_SHIFT)
                    else (MAX_W - w).coerceIn(MIN_SHIFT, MAX_SHIFT)
                    SettingsStore.State(m, w, s)
                }
        } catch (t: Throwable) {
            null
        }
    }

    private fun loadOldPrefs(activity: Activity) {
        val p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        customWidth = p.getInt(KEY_WIDTH, SettingsStore.DEFAULT_WIDTH).coerceIn(MIN_W, MAX_W)
        val defaultShift = (MAX_W - customWidth).coerceIn(MIN_SHIFT, MAX_SHIFT)
        shiftX = p.getInt(KEY_SHIFT, defaultShift).coerceIn(MIN_SHIFT, MAX_SHIFT)
        val saved = p.getInt(KEY_MODE, -1)
        mode = if (saved >= 0) saved else {
            if (p.contains(KEY_FILL_OLD)) {
                if (p.getBoolean(KEY_FILL_OLD, false)) SettingsStore.MODE_FILL
                else SettingsStore.MODE_AVOID
            } else {
                SettingsStore.MODE_FILL
            }
        }
    }

    private fun saveCache(activity: Activity) {
        try {
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt(KEY_MODE, mode)
                .putInt(KEY_WIDTH, customWidth)
                .putInt(KEY_SHIFT, shiftX)
                .putBoolean(KEY_FILL_OLD, mode == SettingsStore.MODE_FILL)
                .apply()
        } catch (t: Throwable) {
            // ignore
        }
    }

    private fun handleSet(activity: Activity, intent: Intent) {
        val modeStr = intent.getStringExtra("mode")?.lowercase()
        val m = SettingsStore.modeFromName(modeStr)
        if (m != null) mode = m
        val w = intent.getIntExtra("width", -1)
        if (w > 0) {
            customWidth = w.coerceIn(MIN_W, MAX_W)
            if (m == null) mode = SettingsStore.MODE_CUSTOM
        }
        val s = intent.getIntExtra("shift", -1)
        if (s >= 0) {
            shiftX = s.coerceIn(MIN_SHIFT, MAX_SHIFT)
            if (m == null && w <= 0) mode = SettingsStore.MODE_CUSTOM
        }
        saveCache(activity)
        retryStep = 0
        apply(activity, announce = true)
    }

    private fun stepWidth(activity: Activity, delta: Int) {
        customWidth = if (delta > 0) {
            if (customWidth >= MAX_W) MIN_W else (customWidth + delta).coerceAtMost(MAX_W)
        } else {
            if (customWidth <= MIN_W) MAX_W else (customWidth + delta).coerceAtLeast(MIN_W)
        }
        mode = SettingsStore.MODE_CUSTOM
        saveCache(activity)
        retryStep = 0
        apply(activity, announce = true)
    }

    private fun toggle(activity: Activity) {
        mode = if (mode == SettingsStore.MODE_CUSTOM) SettingsStore.MODE_FILL
        else SettingsStore.MODE_CUSTOM
        saveCache(activity)
        retryStep = 0
        apply(activity, announce = true)
    }

    private fun displayOf(activity: Activity): Display? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display ?: activity.windowManager.defaultDisplay
            } else {
                activity.windowManager.defaultDisplay
            }
        } catch (t: Throwable) {
            null
        }
    }

    private fun isRear(activity: Activity): Boolean {
        val d = displayOf(activity) ?: return false
        return d.displayId != Display.DEFAULT_DISPLAY
    }

    private fun apply(activity: Activity, announce: Boolean) {
        if (!isRear(activity)) {
            // 主屏：恢复默认，不强制铺满，也不改尺寸
            setAttrs(
                activity,
                CUTOUT_DEFAULT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START,
                0
            )
            if (announce) toast(activity, "主屏：默认显示（不铺满）")
            return
        }

        when (mode) {
            SettingsStore.MODE_FILL -> setAttrs(
                activity,
                CUTOUT_ALWAYS,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START,
                0
            )
            SettingsStore.MODE_CUSTOM -> setAttrs(
                activity,
                CUTOUT_ALWAYS,
                customWidth,
                Gravity.TOP or Gravity.START,
                shiftX,
                noLimits = true
            )
            else -> setAttrs(
                activity,
                CUTOUT_DEFAULT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START,
                0
            )
        }

        if (mode == SettingsStore.MODE_FILL || mode == SettingsStore.MODE_CUSTOM) {
            activity.window.decorView.postDelayed({ verify(activity, announce) }, 400)
        } else if (announce) {
            toast(activity, "避让摄像头：608×572")
        }
    }

    private fun setAttrs(
        activity: Activity,
        cutoutMode: Int,
        width: Int,
        gravity: Int,
        x: Int,
        noLimits: Boolean = false
    ) {
        try {
            val w = activity.window
            val attrs = w.attributes
            attrs.layoutInDisplayCutoutMode = cutoutMode
            attrs.width = width
            attrs.height = WindowManager.LayoutParams.MATCH_PARENT
            attrs.gravity = gravity
            attrs.x = x
            attrs.y = 0
            val noLimitsFlag = WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            attrs.flags = if (noLimits) attrs.flags or noLimitsFlag
            else attrs.flags and noLimitsFlag.inv()
            w.attributes = attrs
        } catch (t: Throwable) {
            // ignore
        }
    }

    private fun verify(activity: Activity, announce: Boolean) {
        if (!isRear(activity)) return

        val expected = when (mode) {
            SettingsStore.MODE_FILL -> REAR_W
            SettingsStore.MODE_CUSTOM -> customWidth
            else -> return
        }
        val decor = activity.window.decorView
        val w = decor.width

        if (w != expected && retryStep == 0) {
            // ALWAYS 对 targetSdk < 30 的应用可能被忽略，失败就退到 SHORT_EDGES
            retryStep = 1
            val width = if (mode == SettingsStore.MODE_CUSTOM) customWidth
            else WindowManager.LayoutParams.MATCH_PARENT
            val x = if (mode == SettingsStore.MODE_CUSTOM) shiftX else 0
            setAttrs(
                activity,
                CUTOUT_SHORT_EDGES,
                width,
                Gravity.TOP or Gravity.START,
                x,
                noLimits = mode == SettingsStore.MODE_CUSTOM
            )
            decor.postDelayed({ verify(activity, announce) }, 400)
            return
        }

        if (announce) {
            when (mode) {
                SettingsStore.MODE_FILL -> toast(
                    activity,
                    if (w > 760) "铺满：904×572（含摄像头区域）"
                    else "铺满失败：实际宽度 ${w}px"
                )
                SettingsStore.MODE_CUSTOM -> {
                    val loc = IntArray(2)
                    decor.getLocationOnScreen(loc)
                    val actualX = loc[0]
                    val covered = minOf(customWidth, (296 - actualX).coerceAtLeast(0))
                    if (w == expected) {
                        toast(
                            activity,
                            "自定义：宽 ${w}px · 平移 ${actualX}px · 摄像头覆盖 ${covered}px"
                        )
                    } else {
                        toast(activity, "自定义未生效：实际宽度 ${w}px")
                    }
                }
            }
        }
    }

    private fun toast(activity: Activity, text: String) {
        try {
            Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            // ignore
        }
    }
}
