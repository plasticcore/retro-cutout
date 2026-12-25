#!/system/bin/sh
# RetroCutout 按键触发器
#
# 触发规则：
#   - 只在电源键（BTN_MODE）**抬起**时切换，按下不触发；
#   - 按住电源键期间有任何其他按键/摇杆事件，判定为组合键（power+下 之类），整段手势作废；
#   - 按下电源键之前就已经按着别的键，同样作废；
#   - 按住超过 3 秒作废（那是关机动作）；
#   - 两次触发间隔至少 1 秒，防连发。
#
# 保护：
#   - 壳关闭后输入节点会消失，`getevent` 此时会在 ENODEV/EOF 上空转吃满一个核。
#     看门狗每 3 秒检查一次节点是否还在、getevent 是否在空转，发现就杀掉重来。
#   - 另有 timeout 300 兜底。
#
# 动作：发广播让 RetroArch 里的 RetroCutout 模块切换「铺满 / 避让摄像头」。
#
# 排查：
#   DEBUG=1 sh case-button-toggle.sh
#   tail -f /data/local/tmp/retrocutout.log

PKG=com.retroarch
ACTION=com.retrocutout.TOGGLE
LOG=/data/local/tmp/retrocutout.log
DEBUG=${DEBUG:-0}
TRIGGER=${TRIGGER:-BTN_MODE}

find_dev() {
  getevent -pl 2>/dev/null | awk '
    /^add device/ { path = $NF }
    /BTN_GAMEPAD/ { if (path != "") { print path; exit } }'
}

echo "RetroCutout: start, trigger=$TRIGGER debug=$DEBUG" >> "$LOG"

FAILS=0
while true; do
  DEV=$(find_dev)
  if [ -z "$DEV" ]; then
    # 壳没连上时退避查：5s × 5 → 30s → 60s
    FAILS=$((FAILS + 1))
    if [ "$FAILS" -gt 10 ]; then
      sleep 60
    elif [ "$FAILS" -gt 5 ]; then
      sleep 30
    else
      sleep 5
    fi
    continue
  fi
  FAILS=0

  echo "RetroCutout: watching $DEV" >> "$LOG"

  # 看门狗：节点消失或 getevent 空转 -> 杀掉，让外层重新找设备
  (
    LASTJ=0
    while :; do
      sleep 3
      if [ ! -e "$DEV" ]; then
        echo "RetroCutout: device gone, stop watchdog" >> "$LOG"
        break
      fi
      P=$(pgrep -f "getevent -l $DEV" 2>/dev/null | head -1)
      if [ -z "$P" ]; then break; fi
      J=$(awk '{print $14+$15}' "/proc/$P/stat" 2>/dev/null)
      if [ -n "$J" ] && [ "$LASTJ" != "0" ]; then
        # 3 秒内吃掉 1 秒以上 CPU -> 判定空转
        if [ $((J - LASTJ)) -ge 100 ]; then
          echo "RetroCutout: getevent spinning, kill $P" >> "$LOG"
          kill "$P" 2>/dev/null
          break
        fi
      fi
      LASTJ=$J
    done
    pkill -f "getevent -l $DEV" 2>/dev/null
  ) >/dev/null 2>&1 &
  WATCH=$!

  POWER=0
  COMBO=0
  OTHER=0
  DOWN_T=0
  LAST=0

  timeout 300 getevent -l "$DEV" 2>/dev/null | while read -r line; do
    if [ "$DEBUG" = "1" ]; then
      case "$line" in
        *EV_KEY*|*EV_ABS*) echo "$line" >> "$LOG" ;;
      esac
    fi

    case "$line" in
      *"$TRIGGER"*DOWN*)
        POWER=1
        DOWN_T=$(date +%s)
        if [ "$OTHER" -gt 0 ]; then COMBO=1; else COMBO=0; fi
        ;;
      *"$TRIGGER"*UP*)
        if [ "$POWER" = "1" ]; then
          NOW=$(date +%s)
          HELD=$((NOW - DOWN_T))
          if [ "$COMBO" = "0" ] && [ "$HELD" -le 3 ] && [ $((NOW - LAST)) -ge 1 ]; then
            LAST=$NOW
            am broadcast -a "$ACTION" -p "$PKG" >/dev/null 2>&1
            echo "RetroCutout: toggled on release (held ${HELD}s) at $NOW" >> "$LOG"
          else
            echo "RetroCutout: skipped (combo=$COMBO held=${HELD}s)" >> "$LOG"
          fi
        fi
        POWER=0
        COMBO=0
        ;;
      *EV_KEY*DOWN*)
        OTHER=$((OTHER + 1))
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
      *EV_KEY*UP*)
        if [ "$OTHER" -gt 0 ]; then OTHER=$((OTHER - 1)); fi
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
      *EV_ABS*)
        # 十字键是 ABS_HAT0X/Y，不走 EV_KEY
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
    esac
  done

  kill "$WATCH" 2>/dev/null
  sleep 1
done
