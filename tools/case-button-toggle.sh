#!/system/bin/sh
# RetroCutout 按键触发器
#
# 触发键：手机壳上那颗电源键（默认按 BTN_MODE 匹配）
# 动作：  发广播，让 RetroArch 进程里的 RetroCutout 模块切换
#        「铺满（含摄像头区域）」⇄「避让摄像头」
#
# 排查用：
#   DEBUG=1 sh case-button-toggle.sh        # 把所有按键事件写进日志
#   tail -f /data/local/tmp/retrocutout.log # 另开一个窗口看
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
LOG=/data/local/tmp/retrocutout.log
DEBUG=${DEBUG:-0}
TRIGGER=${TRIGGER:-BTN_MODE}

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

echo "RetroCutout: start, trigger=$TRIGGER debug=$DEBUG" >> "$LOG"

while true; do
  DEV=$(find_dev)
  if [ -z "$DEV" ]; then
    sleep 5
    continue
  fi

  echo "RetroCutout: watching $DEV" >> "$LOG"

  LAST=0
  getevent -l "$DEV" 2>/dev/null | while read -r line; do
    # 调试模式：把所有 EV_KEY 记下来，用来确认某个键到底报什么名字
    if [ "$DEBUG" = "1" ]; then
      case "$line" in
        *EV_KEY*) echo "$line" >> "$LOG" ;;
      esac
    fi

    case "$line" in
      *"$TRIGGER"*DOWN*)
        NOW=$(date +%s)
        # 2 秒防抖，长按不会连发
        if [ $((NOW - LAST)) -ge 2 ]; then
          LAST=$NOW
          am broadcast -a "$ACTION" -p "$PKG" >/dev/null 2>&1
          echo "RetroCutout: toggled at $NOW" >> "$LOG"
        fi
        ;;
    esac
  done

  # getevent 退出（壳断开/重连）后回到外层循环重新找设备
  sleep 2
done
