package com.retrocutout

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import java.lang.ref.WeakReference

/**
 * 窗口 cutout 模式的切换逻辑。运行在 RetroArch 进程内。
 */
object CutoutController {

    const val ACTION_TOGGLE = "com.retrocutout.TOGGLE"

    /** 触发键：手机壳上的 MODE 键（主页键）。想换成别的键就改这里。 */
    val TRIGGER_KEYCODE: Int = KeyEvent.KEYCODE_BUTTON_MODE

    private const val PREFS = "retrocutout"
    private const val KEY_FILL = "fill"

    private const val MODE_DEFAULT = 0       // LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
    private const val MODE_SHORT_EDGES = 1   // LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    private const val MODE_ALWAYS = 3        // LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS (API 30)

    private var activityRef: WeakReference<Activity>? = null
    private var receiverRegistered = false
    private var fill = false
    private var retryStep = 0

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            activityRef?.get()?.let { toggle(it) }
        }
    }

    fun attach(activity: Activity) {
        activityRef = WeakReference(activity)

        if (!receiverRegistered) {
            try {
                val filter = IntentFilter(ACTION_TOGGLE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activity.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    activity.registerReceiver(receiver, filter)
                }
                receiverRegistered = true
            } catch (t: Throwable) {
                // 广播不可用时还有按键触发
            }
        }

        fill = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_FILL, false)
        retryStep = 0
        apply(activity, announce = false)
    }

    fun toggleFromAnywhere() {
        activityRef?.get()?.let { toggle(it) }
    }

    fun toggle(activity: Activity) {
        fill = !fill
        retryStep = 0
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FILL, fill).apply()
        apply(activity, announce = true)
    }

    private fun apply(activity: Activity, announce: Boolean) {
        setMode(activity, if (fill) MODE_ALWAYS else MODE_DEFAULT)
        if (fill) {
            // ALWAYS 对 targetSdk < 30 的应用可能被忽略，失败就退到 SHORT_EDGES
            activity.window.decorView.postDelayed({ verify(activity, announce) }, 400)
        } else if (announce) {
            toast(activity, "避让摄像头：608×572")
        }
    }

    private fun verify(activity: Activity, announce: Boolean) {
        if (!fill) return
        val width = activity.window.decorView.width
        if (width in 1..760 && retryStep == 0) {
            retryStep = 1
            setMode(activity, MODE_SHORT_EDGES)
            activity.window.decorView.postDelayed({ verify(activity, announce) }, 400)
            return
        }
        if (announce) {
            toast(
                activity,
                if (width > 760) "铺满：含摄像头区域（904×572）"
                else "铺满失败，窗口仍是 608×572"
            )
        }
    }

    private fun setMode(activity: Activity, mode: Int) {
        try {
            val attrs = activity.window.attributes
            if (attrs.layoutInDisplayCutoutMode == mode) return
            attrs.layoutInDisplayCutoutMode = mode
            activity.window.attributes = attrs
        } catch (t: Throwable) {
            // ignore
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
