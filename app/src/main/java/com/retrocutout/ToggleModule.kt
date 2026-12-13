package com.retrocutout

import android.app.Activity
import android.view.KeyEvent
import android.view.View
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * RetroCutout：在 RetroArch 进程里切换窗口的 display cutout 模式。
 *
 * 铺满：layoutInDisplayCutoutMode = ALWAYS，窗口变成整块 904×572（画面伸到摄像头下面）
 * 避让：layoutInDisplayCutoutMode = DEFAULT，窗口缩回 608×572（只用摄像头右侧）
 *
 * 触发方式：
 *   1. 手机壳上的 MODE 键（主页键）
 *   2. 广播 com.retrocutout.TOGGLE（adb am broadcast / Tasker / 脚本）
 */
class ToggleModule : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.retroarch") return
        log("loaded in ${lpparam.packageName}")

        // 拿 Activity 实例：onResume 时挂上广播接收器并恢复上次的模式
        try {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: XC_MethodHook.MethodHookParam) {
                        (param.thisObject as? Activity)?.let { CutoutController.attach(it) }
                    }
                }
            )
        } catch (t: Throwable) {
            log("hook onResume failed: $t")
        }

        // 按键触发：Activity 和 View 两级都挂，哪个先到就用哪个
        hookKey(Activity::class.java)
        hookKey(android.view.View::class.java)
    }

    private fun hookKey(cls: Class<*>) {
        try {
            XposedHelpers.findAndHookMethod(
                cls,
                "dispatchKeyEvent",
                KeyEvent::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                        val event = param.args[0] as? KeyEvent ?: return
                        if (event.keyCode != CutoutController.TRIGGER_KEYCODE) return
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                            CutoutController.toggleFromAnywhere()
                        }
                        // 把 DOWN/UP 都吞掉，避免 RetroArch 或系统再处理这个键
                        param.result = true
                    }
                }
            )
        } catch (t: Throwable) {
            log("hook ${cls.simpleName}.dispatchKeyEvent failed: $t")
        }
    }

    private fun log(msg: String) {
        XposedBridge.log("RetroCutout: $msg")
    }
}
