# RetroCutout

一个只做一件事的 LSPosed 模块：在 RetroArch 运行中，一键在
**铺满（904×572，画面伸到摄像头区域下面）** 和 **避让摄像头（608×572）** 之间切换。

切换只改窗口的 `layoutInDisplayCutoutMode`，不动 RetroArch 的任何设置。
RetroArch 的宽高比设为「核心提供 / 保持宽高比」时，画面会自动缩放居中到当前窗口。

## 触发方式

1. **手机壳的 MODE 键**（主页键）——模块在 RetroArch 进程里 hook `dispatchKeyEvent` 拦截它；
2. **广播**：

   ```bash
   adb shell am broadcast -a com.retrocutout.TOGGLE -p com.retroarch
   ```

3. 如果按键拦截在你的机器上不生效（RetroArch 走原生输入队列时可能绕过 Java 层），
   用 `tools/case-button-toggle.sh` 兜底：它直接读 `/dev/input/event11`，看到 BTN_MODE
   按下就发上面那条广播，完全不依赖 RetroArch 的输入路径。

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

5. 进游戏后按壳上的 MODE 键，应该看到 Toast 提示「铺满 / 避让」。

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
  （X=296 之类），先把视口恢复成默认，否则两种模式的画面会错位。
- 铺满模式会把画面左侧 296px 送到摄像头模组下面，被挡住是物理现象。
- `ALWAYS` 对 targetSdk < 30 的应用可能被系统忽略，模块会自动退到 `SHORT_EDGES` 再试一次。
