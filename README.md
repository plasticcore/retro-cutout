# RetroCutout

一个 LSPosed 模块：在 RetroArch 运行中，管理背屏的窗口大小和摄像头避让。

**背屏（display 1）三种模式：**

- **铺满** 904×572（画面伸到摄像头下面）
- **自定义** 608～904px 宽度 + 向右平移 0～296px（窗口左边缘距屏幕左侧），摄像头会覆盖一部分画面
- **避让** 608×572（系统默认，完全不压摄像头）

**主屏（display 0）永远恢复默认**：不强制铺满，避免圆角裁切画面。

切换只改窗口的 `layoutInDisplayCutoutMode` 和窗口宽度/位置，不动 RetroArch 的任何设置。
RetroArch 的宽高比设为「核心提供 / 保持宽高比」时，画面会自动缩放居中到当前窗口。

## 设置界面

APK 内置设置 Activity（类似 Miuix / HyperIsland 风格），支持「跟随系统 / 浅色 / 深色」三种外观，
可以实时预览并调整：模式（铺满/自定义/避让）、自定义宽度、向右平移、避让组合键。

- App 已注册桌面图标，可以从桌面或 LSPosed 打开；也可以通过 Magisk/SukiSU 模块页面的「操作」按钮打开，
  或 `adb shell am start -n com.retrocutout/.SettingsActivity`
- 设置保存在模块 App 自己的 SharedPreferences，RetroArch 进程和按键脚本通过
  `SettingsProvider`（`content://com.retrocutout.settings/settings`）读取，
  同时设置界面会发 `com.retrocutout.SET` 广播实时应用。

## 触发方式

- **电源键单击**（抬起时）：铺满 ⇄ 自定义
- **电源键 + 避让组合键**（抬起电源键时）：背屏避让（`avoid`），默认 **START**，可在设置界面改成 Y/十字下/十字上/X/B/A/SELECT/L1/R1
- **电源键按住期间按其他键**：视为组合键，不触发；长按超过 3 秒作废；1 秒防抖

## 广播命令

```bash
# 铺满 ↔ 自定义 切换
adb shell am broadcast -a com.retrocutout.TOGGLE -p com.retroarch

# 直接设置模式：fill / custom / avoid
adb shell am broadcast -a com.retrocutout.SET -p com.retroarch --es mode custom

# 设置自定义宽度（单位 px，608～904），同时切到 custom
adb shell am broadcast -a com.retrocutout.SET -p com.retroarch --es mode custom --ei width 760

# 自定义宽度 ±64（循环 608→672→…→904→608），并切到 custom
adb shell am broadcast -a com.retrocutout.WIDTH_UP -p com.retroarch
adb shell am broadcast -a com.retrocutout.WIDTH_DOWN -p com.retroarch

# 设置向右平移（0～296px）与宽度同时切到 custom
adb shell am broadcast -a com.retrocutout.SET -p com.retroarch --es mode custom --ei width 800 --ei shift 120
```

Magisk 模块 v1.6 的「操作」按钮打开设置界面（不再是循环宽度）。

## 按键脚本兜底

如果模块里的按键 hook 不生效（RetroArch 走原生输入队列时可能绕过 Java 层），
用 `tools/case-button-toggle.sh`：它直接读 evdev，看到 BTN_MODE 抬起发对应广播，完全不依赖 RetroArch 的输入路径。

## 构建

### 方式一：GitHub Actions（推荐，不用装 Android Studio）

1. 把整个 `retro-cutout` 目录推到一个 GitHub 仓库（私有仓库也行）；
2. 仓库的 **Actions** 页面会自动跑 `Build APK`，也可以手动 `Run workflow`；
3. 跑完后在该次运行的 **Artifacts** 里下载 `RetroCutout-debug-apk`，解压得到 APK。

### 方式二：本地

需要 JDK 17 + Android SDK（platform 34、build-tools 34.0.0），然后：

```bash
gradle assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

> 没有 gradle wrapper，是因为仓库里不放二进制。本地有 gradle 8.7+ 即可；
> 或者用 Android Studio 直接打开这个目录。

Xposed API 用的是 `xposed-stub` 模块里的本地 stub（`compileOnly`，不会打进 APK），
所以构建过程**不依赖 api.xposed.info** 这个经常不可达的仓库。

## 安装与启用

1. `adb install -r app-debug.apk`（debug 签名，可直接装）；
2. 打开 **LSPosed** → 模块 → 启用 **RetroCutout**；
3. 作用域只勾 **RetroArch**（`com.retroarch`），不要勾系统；
4. 强制停止 RetroArch（`adb shell am force-stop com.retroarch`），重新在背屏启动：

   ```bash
   adb shell am start --display 1 -n com.retroarch/com.retroarch.browser.mainmenu.MainMenuActivity
   ```

5. 打开设置界面调整模式/宽度/平移；或进游戏后按壳上的电源键（铺满⇄自定义）或电源键+十字下（避让）。

## 兜底：按键不生效时

RetroArch 的输入可能走原生 `AInputQueue`，不经过 Java 的 `dispatchKeyEvent`，
这时模块里的按键 hook 收不到事件（广播仍然有效）。用脚本直接读 evdev 绕过这个问题：

**触发键：手机壳上的电源键（`BTN_MODE`）。**

```bash
adb push tools/case-button-toggle.sh /data/local/tmp/
adb shell su -c "sh /data/local/tmp/case-button-toggle.sh"
```

开机自启：把它放到 `/data/adb/service.d/`，`chmod 755`。

想换触发键就改脚本里 `case` 那行匹配的键名（`BTN_SELECT`、`BTN_EAST` = B、
`BTN_NORTH` = Y、`BTN_WEST` = X、`BTN_GAMEPAD` = A）。

## 已知限制

- 改的是**窗口**，不是 RetroArch 的视口。如果你在 RetroArch 里设过自定义视口
  （X=296 之类），先把视口恢复成默认，否则各模式的画面会错位。
- 铺满模式会把画面左侧 296px 送到摄像头模组下面，被挡住是物理现象；
  自定义宽度模式下摄像头覆盖左侧 `宽度-608` px。
- 自定义宽度用固定窗口宽度 + 右对齐实现；个别窗口管理策略可能会忽略固定宽度，
  这时 Toast 会提示「自定义未生效：实际宽度 Npx」。
- `ALWAYS` 对 targetSdk < 30 的应用可能被系统忽略，模块会自动退到 `SHORT_EDGES` 再试一次。
- 主屏（display 0）会强制恢复默认切角模式与全宽，不参与铺满/自定义。
