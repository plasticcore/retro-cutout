#!/system/bin/sh
# RetroCutout 按键触发器
#
# 触发键：手机壳上的电源键（内核报 BTN_MODE）
# 动作：  发送广播，让 RetroArch 进程里的 RetroCutout 模块切换
#        「铺满（含摄像头区域）」⇄「避让摄像头」
#
# 为什么不用模块里的按键 hook：RetroArch 的输入可能走原生 AInputQueue，
# 不经过 Java 的 dispatchKeyEvent，hook 收不到。这个脚本直接读 evdev，
# 与 RetroArch 怎么收输入无关。
#
# 用法：
#   adb push case-button-toggle.sh /data/local/tmp/
#   adb shell su -c "sh /data/local/tmp/case-button-toggle.sh"
#
# 开机自启（Magisk）：
#   adb push case-button-toggle.sh /data/adb/service.d/case-button-toggle.sh
#   adb shell su -c "chmod 755 /data/adb/service.d/case-button-toggle.sh"

PKG=com.retroarch
ACTION=com.retrocutout.TOGGLE
DEVNAME="复古掌机保护壳"

find_dev() {
  for d in /dev/input/event*; do
    n=$(cat "/sys/class/input/$(basename "$d")/device/name" 2>/dev/null)
    if [ "$n" = "$DEVNAME" ]; then
      echo "$d"
      return 0
    fi
  done
  return 1
}

while true; do
  DEV=$(find_dev)
  if [ -z "$DEV" ]; then
    sleep 5
    continue
  fi

  echo "RetroCutout: watching $DEV (按壳上的电源键切换)"

  LAST=0
  getevent -l "$DEV" 2>/dev/null | while read -r line; do
    case "$line" in
      *BTN_MODE*DOWN*)
        NOW=$(date +%s)
        # 2 秒防抖，长按电源键不会连发
        if [ $((NOW - LAST)) -ge 2 ]; then
          LAST=$NOW
          am broadcast -a "$ACTION" -p "$PKG" >/dev/null 2>&1
          echo "RetroCutout: toggled"
        fi
        ;;
    esac
  done

  # getevent 退出（壳断开/重连）后回到外层循环重新找设备
  sleep 2
done
