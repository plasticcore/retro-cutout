#!/system/bin/sh
# RetroCutout 按键触发器
#
# 触发规则：
#   - 单击电源键（BTN_MODE），抬起时：铺满 <-> 自定义
#   - 电源键 + 十字下（ABS_HAT0Y=1），抬起电源键时：背屏避让（avoid）
#   - 电源键按住期间按了其他键/方向键：视为组合键，不触发切换
#   - 按住超过 3 秒作废（关机动作）
#   - 两次触发间隔至少 1 秒，防连发
#
# 保护：
#   - 壳关闭后输入节点会消失，getevent 会空转吃满一个核；看门狗会杀掉重来
#   - timeout 300 兜底
#
# 排查：
#   DEBUG=1 sh case-button-toggle.sh
#   tail -f /data/local/tmp/retrocutout.log

PKG=com.retroarch
ACTION_TOGGLE=com.retrocutout.TOGGLE
ACTION_SET=com.retrocutout.SET
LOG=/data/local/tmp/retrocutout.log
DEBUG=${DEBUG:-0}
TRIGGER=${TRIGGER:-BTN_MODE}
AVOID_KEY=${AVOID_KEY:-BTN_NORTH}

# 从设置 App 的 ContentProvider 读取当前"避让组合键"（默认 Y = BTN_NORTH）
refresh_avoid_key() {
  OUT=$(content query --uri content://com.retrocutout.settings/settings 2>/dev/null)
  K=$(printf '%s\n' "$OUT" | sed -n 's/.*avoidKey=\([^, ]*\).*/\1/p' | head -1)
  if [ -n "$K" ]; then AVOID_KEY=$K; fi
}

find_dev() {
  getevent -pl 2>/dev/null | awk '
    /^add device/ { path = $NF }
    /BTN_GAMEPAD/ { if (path != "") { print path; exit } }'
}

echo "RetroCutout: start, trigger=$TRIGGER avoid=$AVOID_KEY debug=$DEBUG" >> "$LOG"

FAILS=0
while true; do
  DEV=$(find_dev)
  if [ -z "$DEV" ]; then
    # 壳没连上时退避查：5s x 5 -> 30s -> 60s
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
  COMBO_AVOID=0
  AVOID_HELD=0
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
        refresh_avoid_key
        POWER=1
        DOWN_T=$(date +%s)
        if [ "$OTHER" -gt 0 ]; then COMBO=1; else COMBO=0; fi
        if [ "$AVOID_HELD" = "1" ]; then COMBO_AVOID=1; else COMBO_AVOID=0; fi
        ;;
      *"$TRIGGER"*UP*)
        if [ "$POWER" = "1" ]; then
          NOW=$(date +%s)
          HELD=$((NOW - DOWN_T))
          if [ "$COMBO_AVOID" = "1" ] && [ "$HELD" -le 3 ] && [ $((NOW - LAST)) -ge 1 ]; then
            LAST=$NOW
            am broadcast -a "$ACTION_SET" -p "$PKG" --es mode avoid >/dev/null 2>&1
            echo "RetroCutout: avoid on release (held ${HELD}s) at $NOW" >> "$LOG"
          elif [ "$COMBO" = "0" ] && [ "$HELD" -le 3 ] && [ $((NOW - LAST)) -ge 1 ]; then
            LAST=$NOW
            am broadcast -a "$ACTION_TOGGLE" -p "$PKG" >/dev/null 2>&1
            echo "RetroCutout: toggled on release (held ${HELD}s) at $NOW" >> "$LOG"
          else
            echo "RetroCutout: skipped (combo=$COMBO avoid=$COMBO_AVOID held=${HELD}s)" >> "$LOG"
          fi
        fi
        POWER=0
        COMBO=0
        COMBO_AVOID=0
        ;;
      *EV_KEY*" $AVOID_KEY "*DOWN*)
        AVOID_HELD=1
        if [ "$POWER" = "1" ]; then COMBO_AVOID=1; fi
        ;;
      *EV_KEY*" $AVOID_KEY "*UP*)
        AVOID_HELD=0
        ;;
      *EV_KEY*DOWN*)
        OTHER=$((OTHER + 1))
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
      *EV_KEY*UP*)
        if [ "$OTHER" -gt 0 ]; then OTHER=$((OTHER - 1)); fi
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
      *EV_ABS*ABS_HAT0Y*)
        VAL=${line##* }
        if [ "$AVOID_KEY" = "DPAD_DOWN" ]; then
          case "$VAL" in
            00000001|1)
              AVOID_HELD=1
              if [ "$POWER" = "1" ]; then COMBO_AVOID=1; fi
              ;;
            00000000|0)
              AVOID_HELD=0
              ;;
            *)
              # 上方向(-1/ffffffff)
              AVOID_HELD=0
              if [ "$POWER" = "1" ]; then COMBO=1; fi
              ;;
          esac
        else
          # 避让键不是十字下时，power+十字方向属于普通组合键
          if [ "$POWER" = "1" ]; then COMBO=1; fi
        fi
        ;;
      *EV_ABS*)
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
    esac
  done

  kill "$WATCH" 2>/dev/null
  sleep 1
done
