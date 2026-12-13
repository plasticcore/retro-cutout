package com.retrocutout

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "RetroCutout"
            textSize = 22f
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val info = TextView(this).apply {
            text = """
                用法
                1. 在 LSPosed 里启用本模块，作用域只勾选 RetroArch（com.retroarch）。
                2. 强制停止 RetroArch 后重新打开，让模块生效。
                3. 游戏内按手机壳上的 MODE 键（主页键）切换：
                   铺满（含摄像头区域） ⇄ 避让摄像头。

                也可以用广播触发：
                adb shell am broadcast -a com.retrocutout.TOGGLE -p com.retroarch

                注意：切换只改窗口，不改 RetroArch 的缩放设置；
                宽高比保持“核心提供”，画面会自动适配窗口。
            """.trimIndent()
            textSize = 15f
            setPadding(0, pad, 0, pad)
        }

        val button = Button(this).apply {
            text = "发送切换广播（测试）"
            setOnClickListener {
                sendBroadcast(
                    Intent(CutoutController.ACTION_TOGGLE).setPackage("com.retroarch")
                )
            }
        }

        root.addView(title)
        root.addView(info)
        root.addView(button)
        setContentView(root)
    }
}
