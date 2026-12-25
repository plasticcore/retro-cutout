package com.retrocutout

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
 *   CUSTOM 自定义宽度（608..904），窗口右对齐；摄像头会覆盖左侧 (宽度-608) px 的画面
 *   AVOID  避让摄像头，系统默认 608×572
 *
 * 主屏（display 0）永远恢复默认：不强制铺满，避免圆角裁切画面。
 *
 * 触发方式：
 *   - 壳上的电源键（由 Magisk 模块里的脚本发 TOGGLE 广播）
 *   - 广播 com.retrocutout.TOGGLE             : 在 FILL 和 CUSTOM 之间切换
 *   - 广播 com.retrocutout.SET                : extras mode=fill|custom|avoid, width=608..904
 *   - 广播 com.retrocutout.WIDTH_UP / WIDTH_DOWN : 自定义宽度 ±64px（循环）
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
    private const val KEY_FILL_OLD = "fill"

    private const val MODE_FILL = 0
    private const val MODE_CUSTOM = 1
    private const val MODE_AVOID = 2

    private const val CUTOUT_DEFAULT = 0       // LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
    private const val CUTOUT_SHORT_EDGES = 1   // LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    private const val CUTOUT_ALWAYS = 3        // LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS (API 30)

    private const val REAR_W = 904
    private const val AVOID_W = 608            // 904 - 296 摄像头挖孔
    private const val MIN_W = 608
    private const val MAX_W = 904
    private const val DEFAULT_W = 736
    private const val STEP = 64

    private var activityRef: WeakReference<Activity>? = null
    private var receiverRegistered = false
    private var mode = MODE_FILL
    private var customWidth = DEFAULT_W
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

        loadPrefs(activity)
        retryStep = 0
        apply(activity, announce = false)
    }

    fun toggleFromAnywhere() {
        activityRef?.get()?.let { toggle(it) }
    }

    private fun handleSet(activity: Activity, intent: Intent) {
        val modeStr = intent.getStringExtra("mode")?.lowercase()
        when (modeStr) {
            "fill" -> mode = MODE_FILL
            "custom" -> mode = MODE_CUSTOM
            "avoid" -> mode = MODE_AVOID
        }
        val w = intent.getIntExtra("width", -1)
        if (w > 0) {
            customWidth = w.coerceIn(MIN_W, MAX_W)
            if (modeStr == null) mode = MODE_CUSTOM
        }
        savePrefs(activity)
        retryStep = 0
        apply(activity, announce = true)
    }

    private fun stepWidth(activity: Activity, delta: Int) {
        customWidth = if (delta > 0) {
            if (customWidth >= MAX_W) MIN_W else (customWidth + delta).coerceAtMost(MAX_W)
        } else {
            if (customWidth <= MIN_W) MAX_W else (customWidth + delta).coerceAtLeast(MIN_W)
        }
        mode = MODE_CUSTOM
        savePrefs(activity)
        retryStep = 0
        apply(activity, announce = true)
    }

    private fun toggle(activity: Activity) {
        mode = if (mode == MODE_CUSTOM) MODE_FILL else MODE_CUSTOM
        savePrefs(activity)
        retryStep = 0
        apply(activity, announce = true)
    }

    private fun loadPrefs(activity: Activity) {
        val p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        customWidth = p.getInt(KEY_WIDTH, DEFAULT_W).coerceIn(MIN_W, MAX_W)
        val saved = p.getInt(KEY_MODE, -1)
        mode = if (saved >= 0) saved else {
            if (p.contains(KEY_FILL_OLD)) {
                if (p.getBoolean(KEY_FILL_OLD, false)) MODE_FILL else MODE_AVOID
            } else {
                MODE_FILL
            }
        }
    }

    private fun savePrefs(activity: Activity) {
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_MODE, mode)
            .putInt(KEY_WIDTH, customWidth)
            .putBoolean(KEY_FILL_OLD, mode == MODE_FILL)
            .apply()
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
                Gravity.TOP or Gravity.START
            )
            if (announce) toast(activity, "主屏：默认显示（不铺满）")
            return
        }

        when (mode) {
            MODE_FILL -> setAttrs(
                activity,
                CUTOUT_ALWAYS,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
            MODE_CUSTOM -> setAttrs(
                activity,
                CUTOUT_ALWAYS,
                customWidth,
                Gravity.TOP or Gravity.START,
                REAR_W - customWidth
            )
            else -> setAttrs(
                activity,
                CUTOUT_DEFAULT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
        }

        if (mode == MODE_FILL || mode == MODE_CUSTOM) {
            activity.window.decorView.postDelayed({ verify(activity, announce) }, 400)
        } else if (announce) {
            toast(activity, "避让摄像头：608×572")
        }
    }

    private fun setAttrs(activity: Activity, cutoutMode: Int, width: Int, gravity: Int, x: Int = 0) {
        try {
            val w = activity.window
            val attrs = w.attributes
            attrs.layoutInDisplayCutoutMode = cutoutMode
            attrs.width = width
            attrs.height = WindowManager.LayoutParams.MATCH_PARENT
            attrs.gravity = gravity
            attrs.x = x
            attrs.y = 0
            w.attributes = attrs
        } catch (t: Throwable) {
            // ignore
        }
    }

    private fun verify(activity: Activity, announce: Boolean) {
        if (!isRear(activity)) return

        val expected = when (mode) {
            MODE_FILL -> REAR_W
            MODE_CUSTOM -> customWidth
            else -> return
        }
        val w = activity.window.decorView.width

        if (w != expected && retryStep == 0) {
            // ALWAYS 对 targetSdk < 30 的应用可能被忽略，失败就退到 SHORT_EDGES
            retryStep = 1
            val width = if (mode == MODE_CUSTOM) customWidth else WindowManager.LayoutParams.MATCH_PARENT
            val x = if (mode == MODE_CUSTOM) REAR_W - customWidth else 0
            setAttrs(activity, CUTOUT_SHORT_EDGES, width, Gravity.TOP or Gravity.START, x)
            activity.window.decorView.postDelayed({ verify(activity, announce) }, 400)
            return
        }

        if (announce) {
            when (mode) {
                MODE_FILL -> toast(
                    activity,
                    if (w > 760) "铺满：904×572（含摄像头区域）"
                    else "铺满失败：实际宽度 ${w}px"
                )
                MODE_CUSTOM -> {
                    val covered = (customWidth - AVOID_W).coerceAtLeast(0)
                    if (w == expected) {
                        toast(activity, "自定义宽度 ${w}px（摄像头覆盖 ${covered}px）")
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
