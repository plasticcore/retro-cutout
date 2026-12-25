package com.retrocutout

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

/** 类似 Miuix / HyperIsland 风格的设置界面（纯系统 View 实现，无常驻依赖）。 */
class SettingsActivity : Activity() {

    private lateinit var preview: PreviewView
    private lateinit var widthLabel: TextView
    private lateinit var shiftLabel: TextView
    private lateinit var widthBar: SeekBar
    private lateinit var shiftBar: SeekBar
    private lateinit var modeButtons: Array<TextView>
    private lateinit var themeButtons: Array<TextView>
    private lateinit var avoidButtons: List<TextView>

    private var mode = SettingsStore.MODE_FILL
    private var width = SettingsStore.DEFAULT_WIDTH
    private var shift = SettingsStore.DEFAULT_SHIFT
    private var avoidKey = SettingsStore.DEFAULT_AVOID
    private var themePref = SettingsStore.THEME_SYSTEM

    private var dark = true
    private var bgColor = 0
    private var cardColor = 0
    private var textColor = 0
    private var subColor = 0
    private var trackColor = 0
    private var accentColor = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initColors()
        configureWindow()
        buildUi()
        applyState(SettingsStore.load(this), announce = false)
    }

    private fun initColors() {
        themePref = SettingsStore.loadTheme(this)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        dark = when (themePref) {
            SettingsStore.THEME_DARK -> true
            SettingsStore.THEME_LIGHT -> false
            else -> systemDark
        }
        if (dark) {
            bgColor = Color.parseColor("#000000")
            cardColor = Color.parseColor("#1C1C1E")
            textColor = Color.WHITE
            subColor = Color.parseColor("#98989F")
            trackColor = Color.parseColor("#2C2C2E")
        } else {
            bgColor = Color.parseColor("#F2F2F7")
            cardColor = Color.WHITE
            textColor = Color.BLACK
            subColor = Color.parseColor("#6C6C70")
            trackColor = Color.parseColor("#E5E5EA")
        }
        accentColor = resolveAccent()
    }

    private fun resolveAccent(): Int {
        val tv = TypedValue()
        return if (theme.resolveAttribute(android.R.attr.colorAccent, tv, true)) {
            tv.data
        } else {
            Color.parseColor("#3482FF")
        }
    }

    private fun configureWindow() {
        window.statusBarColor = bgColor
        window.navigationBarColor = bgColor
        var flags = window.decorView.systemUiVisibility
        val statusLight = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        flags = if (dark) flags and statusLight.inv() else flags or statusLight
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val navLight = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            flags = if (dark) flags and navLight.inv() else flags or navLight
        }
        window.decorView.systemUiVisibility = flags
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bgColor)
            isFillViewport = true
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgColor)
            setFitsSystemWindows(true)
            setPadding(dp(20), dp(24), dp(20), dp(36))
        }
        scroll.addView(
            root,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        setContentView(scroll)

        root.addView(
            TextView(this).apply {
                text = "RetroCutout"
                textSize = 30f
                setTextColor(textColor)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
            }
        )
        root.addView(
            TextView(this).apply {
                text = "背屏窗口与摄像头避让"
                textSize = 15f
                setTextColor(subColor)
                setPadding(0, dp(4), 0, dp(4))
            }
        )

        // 背屏预览
        val previewCard = addCard(root, "背屏预览")
        preview = PreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(180)
            ).apply { topMargin = dp(12) }
            update(
                this@SettingsActivity.mode, this@SettingsActivity.width,
                this@SettingsActivity.shift, dark, accentColor, bgColor, cardColor, subColor
            )
        }
        previewCard.addView(preview)
        previewCard.addView(
            label("左侧 296px 为摄像头区域；蓝色框为游戏窗口", 12f, false, subColor)
        )

        // 背屏模式
        val modeCard = addCard(root, "背屏模式")
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        val names = arrayOf("铺满", "自定义", "避让")
        modeButtons = Array(3) { i ->
            val tv = TextView(this).apply {
                text = names[i]
                gravity = Gravity.CENTER
                textSize = 15f
                setPadding(dp(8), dp(12), dp(8), dp(12))
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginEnd = if (i < 2) dp(8) else 0 }
                setOnClickListener { selectMode(i) }
            }
            modeRow.addView(tv)
            tv
        }
        modeCard.addView(modeRow)

        // 自定义宽度
        val widthCard = addCard(root, "自定义宽度")
        val widthRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        widthRow.addView(
            TextView(this).apply {
                text = "窗口宽度（608–904 px）"
                textSize = 14f
                setTextColor(subColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        widthLabel = TextView(this).apply {
            text = "${this@SettingsActivity.width} px"
            textSize = 17f
            setTextColor(accentColor)
            typeface = Typeface.DEFAULT_BOLD
        }
        widthRow.addView(widthLabel)
        widthCard.addView(widthRow)

        widthBar = SeekBar(this).apply {
            max = SettingsStore.MAX_WIDTH - SettingsStore.MIN_WIDTH
            progress = this@SettingsActivity.width - SettingsStore.MIN_WIDTH
            progressTintList = ColorStateList.valueOf(accentColor)
            thumbTintList = ColorStateList.valueOf(accentColor)
            progressBackgroundTintList = ColorStateList.valueOf(trackColor)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    this@SettingsActivity.width = SettingsStore.MIN_WIDTH + p
                    widthLabel.text = "${this@SettingsActivity.width} px"
                    if (mode != SettingsStore.MODE_CUSTOM) {
                        mode = SettingsStore.MODE_CUSTOM
                        refreshModeButtons()
                    }
                    preview.update(
                        mode, this@SettingsActivity.width, shift,
                        dark, accentColor, bgColor, cardColor, subColor
                    )
                    saveAndApply()
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        widthCard.addView(widthBar)

        // 向右平移
        val shiftCard = addCard(root, "向右平移")
        val shiftRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        shiftRow.addView(
            TextView(this).apply {
                text = "窗口左边缘距屏幕左侧（0–296 px）"
                textSize = 14f
                setTextColor(subColor)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        shiftLabel = TextView(this).apply {
            text = "$shift px"
            textSize = 17f
            setTextColor(accentColor)
            typeface = Typeface.DEFAULT_BOLD
        }
        shiftRow.addView(shiftLabel)
        shiftCard.addView(shiftRow)

        shiftBar = SeekBar(this).apply {
            max = SettingsStore.MAX_SHIFT
            progress = shift
            progressTintList = ColorStateList.valueOf(accentColor)
            thumbTintList = ColorStateList.valueOf(accentColor)
            progressBackgroundTintList = ColorStateList.valueOf(trackColor)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    shift = p
                    shiftLabel.text = "$shift px"
                    if (mode != SettingsStore.MODE_CUSTOM) {
                        mode = SettingsStore.MODE_CUSTOM
                        refreshModeButtons()
                    }
                    preview.update(
                        mode, this@SettingsActivity.width, shift,
                        dark, accentColor, bgColor, cardColor, subColor
                    )
                    saveAndApply()
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        shiftCard.addView(shiftBar)

        shiftCard.addView(
            label("数值越大窗口越靠右；超过右边缘的部分会被裁掉。", 12f, false, subColor)
        )
        val alignBtn = TextView(this).apply {
            text = "右对齐当前宽度"
            textSize = 14f
            setTextColor(accentColor)
            setPadding(0, dp(8), 0, 0)
            isClickable = true
            setOnClickListener {
                shift = (SettingsStore.MAX_WIDTH - this@SettingsActivity.width).coerceIn(
                    SettingsStore.MIN_SHIFT,
                    SettingsStore.MAX_SHIFT
                )
                shiftBar.progress = shift
                shiftLabel.text = "$shift px"
                if (mode != SettingsStore.MODE_CUSTOM) {
                    mode = SettingsStore.MODE_CUSTOM
                    refreshModeButtons()
                }
                preview.update(
                    mode, this@SettingsActivity.width, shift,
                    dark, accentColor, bgColor, cardColor, subColor
                )
                saveAndApply()
            }
        }
        shiftCard.addView(alignBtn)

        // 外观（黑暗模式）
        val themeCard = addCard(root, "外观")
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        val themeNames = arrayOf("跟随系统", "浅色", "深色")
        themeButtons = Array(3) { i ->
            val tv = TextView(this).apply {
                text = themeNames[i]
                gravity = Gravity.CENTER
                textSize = 15f
                setPadding(dp(8), dp(12), dp(8), dp(12))
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginEnd = if (i < 2) dp(8) else 0 }
                setOnClickListener {
                    SettingsStore.saveTheme(this@SettingsActivity, i)
                    this@SettingsActivity.recreate()
                }
            }
            themeRow.addView(tv)
            tv
        }
        themeCard.addView(themeRow)
        refreshThemeButtons()

        // 避让快捷键
        val shortcutCard = addCard(root, "避让快捷键")
        shortcutCard.addView(
            label("电源键 + 选择的键（松开电源键时触发避让）", 12f, false, subColor).apply {
                setPadding(0, dp(8), 0, 0)
            }
        )
        val hsv = HorizontalScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            isHorizontalScrollBarEnabled = false
        }
        val avoidRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        avoidButtons = SettingsStore.avoidOptions.map { pair ->
            val tv = TextView(this).apply {
                text = pair.second
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(9), dp(16), dp(9))
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener {
                    avoidKey = pair.first
                    refreshAvoidButtons()
                    saveAndApply()
                }
            }
            avoidRow.addView(tv)
            tv
        }
        hsv.addView(
            avoidRow,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        shortcutCard.addView(hsv)
        refreshAvoidButtons()

        // 说明
        val infoCard = addCard(root, "按键与显示")
        infoCard.addView(
            TextView(this).apply {
                text = "• 电源键单击：铺满 ⇄ 自定义\n" +
                    "• 电源键 + 避让键：背屏避让（可在上方自定义，默认 START）\n" +
                    "• 主屏始终保持默认，不铺满\n" +
                    "• 自定义宽度改变的是窗口宽高比，请把 RetroArch 画面比例设为「核心提供」，避免拉伸\n" +
                    "• 修改实时生效，重启后保留"
                textSize = 14f
                setTextColor(subColor)
                setLineSpacing(0f, 1.25f)
                setPadding(0, dp(12), 0, 0)
            }
        )
    }

    private fun addCard(root: LinearLayout, title: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(cardColor, 28)
            setPadding(dp(20), dp(18), dp(20), dp(20))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        card.addView(label(title, 17f, true, textColor))
        root.addView(card)
        return card
    }

    private fun label(text: String, size: Float, bold: Boolean, color: Int): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun roundBg(color: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
        }
    }

    private fun selectMode(newMode: Int) {
        mode = newMode
        refreshModeButtons()
        preview.update(mode, width, shift, dark, accentColor, bgColor, cardColor, subColor)
        saveAndApply()
    }

    private fun refreshModeButtons() {
        modeButtons.forEachIndexed { i, tv ->
            val selected = i == mode
            tv.background = roundBg(if (selected) accentColor else trackColor, 18)
            tv.setTextColor(if (selected) Color.WHITE else textColor)
            tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun refreshThemeButtons() {
        if (!::themeButtons.isInitialized) return
        themeButtons.forEachIndexed { i, tv ->
            val selected = i == themePref
            tv.background = roundBg(if (selected) accentColor else trackColor, 18)
            tv.setTextColor(if (selected) Color.WHITE else textColor)
            tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun refreshAvoidButtons() {
        if (!::avoidButtons.isInitialized) return
        val selectedIndex = SettingsStore.avoidOptions.indexOfFirst { it.first == avoidKey }
        avoidButtons.forEachIndexed { i, tv ->
            val selected = i == selectedIndex
            tv.background = roundBg(if (selected) accentColor else trackColor, 18)
            tv.setTextColor(if (selected) Color.WHITE else textColor)
            tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun applyState(state: SettingsStore.State, announce: Boolean) {
        mode = state.mode
        width = state.width
        shift = state.shift
        avoidKey = state.avoidKey

        widthBar.progress = width - SettingsStore.MIN_WIDTH
        shiftBar.progress = shift
        widthLabel.text = "$width px"
        shiftLabel.text = "$shift px"
        refreshModeButtons()
        refreshAvoidButtons()
        preview.update(mode, width, shift, dark, accentColor, bgColor, cardColor, subColor)

        if (announce) {
            saveAndApply()
        }
    }

    private fun saveAndApply() {
        SettingsStore.save(this, SettingsStore.State(mode, width, shift, avoidKey))
        val intent = Intent(SettingsStore.ACTION_SET).setPackage("com.retroarch")
            .putExtra("mode", SettingsStore.modeName(mode))
            .putExtra("width", width)
            .putExtra("shift", shift)
        sendBroadcast(intent)
    }

    /** 简单预览：904×572 面板、左侧 296 摄像头、当前游戏窗口。 */
    class PreviewView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private var mode = 0
        private var winWidth = 736
        private var shiftX = 168
        private var dark = true
        private var accent = Color.parseColor("#3482FF")
        private var bg = Color.BLACK
        private var card = Color.DKGRAY
        private var sub = Color.GRAY

        fun update(
            mode: Int, width: Int, shift: Int,
            dark: Boolean, accent: Int, bg: Int, card: Int, sub: Int
        ) {
            this.mode = mode
            this.winWidth = width
            this.shiftX = shift
            this.dark = dark
            this.accent = accent
            this.bg = bg
            this.card = card
            this.sub = sub
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val density = resources.displayMetrics.density
            val ss = resources.displayMetrics.scaledDensity
            val w = measuredWidth.toFloat()
            val h = height.toFloat()
            val pad = 4f * density
            val scale = minOf((w - pad * 2) / 904f, (h - pad * 2) / 572f)
            val dispW = 904f * scale
            val dispH = 572f * scale
            val dx = (w - dispW) / 2f
            val dy = (h - dispH) / 2f

            fillPaint.style = Paint.Style.FILL
            fillPaint.color = if (dark) Color.parseColor("#2C2C2E") else Color.parseColor("#D9D9DE")
            canvas.drawRoundRect(
                RectF(dx, dy, dx + dispW, dy + dispH),
                12f * density, 12f * density, fillPaint
            )

            // 摄像头区域
            fillPaint.color = if (dark) Color.parseColor("#0A0A0A") else Color.parseColor("#B8B8BF")
            canvas.drawRect(dx, dy, dx + 296f * scale, dy + dispH, fillPaint)

            val wx = when (mode) {
                0 -> 0f
                2 -> 296f
                else -> shiftX.toFloat()
            }
            val ww = when (mode) {
                0 -> 904f
                2 -> 608f
                else -> winWidth.toFloat()
            }

            canvas.save()
            canvas.clipRect(dx, dy, dx + dispW, dy + dispH)
            fillPaint.color = Color.argb(0x55, Color.red(accent), Color.green(accent), Color.blue(accent))
            canvas.drawRect(dx + wx * scale, dy, dx + (wx + ww) * scale, dy + dispH, fillPaint)
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeWidth = 2f * density
            strokePaint.color = accent
            canvas.drawRect(dx + wx * scale, dy, dx + (wx + ww) * scale, dy + dispH, strokePaint)
            canvas.restore()

            textPaint.color = sub
            textPaint.textSize = 11f * ss
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("摄像头", dx + 148f * scale, dy + dispH / 2f, textPaint)
        }
    }
}
