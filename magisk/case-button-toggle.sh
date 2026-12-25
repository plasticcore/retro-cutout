#!/system/bin/sh
# RetroCutout 按键触发器
#
# 触发规则：
#   - 单击电源键（BTN_MODE），抬起时：铺满 <-> 自定义
#   - 电源键 + 避让组合键（默认 START，可在设置 App 自定义），抬起电源键时：背屏避让（avoid）
#   - 电源键按住期间按了其他键：视为组合键，不触发切换
#   - 按住超过 3 秒作废（关机动作）
#   - 两次触发间隔至少 1 秒，防连发
#
# 性能：
#   - 避让键配置通过 ContentProvider 读取，只在脚本/设备启动时同步查一次，
#     按键时只读本地缓存文件（shell 内置 read），不会拖慢切换。
#   - 按键时异步刷新一次配置（10 秒节流），用于设置修改后自动生效。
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
AVOID_FILE=/data/local/tmp/retrocutout_avoid
DEFAULT_AVOID=BTN_START

refresh_avoid_sync() {
  OUT=$(content query --uri content://com.retrocutout.settings/settings 2>/dev/null)
  K=$(printf '%s\n' "$OUT" | sed -n 's/.*avoidKey=\([^, ]*\).*/\1/p' | head -1)
  if [ -n "$K" ]; then
    printf '%s' "$K" > "$AVOID_FILE"
  fi
}

# 异步刷新避让键配置，10 秒节流；不阻塞按键处理
CFG_LAST=0
refresh_avoid_async() {
  NOWCFG=$(date +%s)
  if [ $((NOWCFG - CFG_LAST)) -ge 10 ]; then
    CFG_LAST=$NOWCFG
    ( refresh_avoid_sync ) >/dev/null 2>&1 &
  fi
}

find_dev() {
  getevent -pl 2>/dev/null | awk '
    /^add device/ { path = $NF }
    /BTN_GAMEPAD/ { if (path != "") { print path; exit } }'
}

# 启动时同步读一次当前配置
refresh_avoid_sync
echo "RetroCutout: start, trigger=$TRIGGER debug=$DEBUG" >> "$LOG"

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
  COMBO_KEY=""
  HELD_KEY=""
  DOWN_T=0
  LAST=0
  CFG_LAST=0

  timeout 300 getevent -l "$DEV" 2>/dev/null | while read -r line; do
    [ -z "$line" ] && continue
    if [ "$DEBUG" = "1" ]; then
      case "$line" in
        *EV_KEY*|*EV_ABS*) echo "$line" >> "$LOG" ;;
      esac
    fi

    set -- $line
    EV="$1"; CODE="$2"; VAL="$3"

    case "$EV" in
      EV_KEY)
        case "$CODE" in
          "$TRIGGER")
            if [ "$VAL" = "DOWN" ]; then
              POWER=1
              DOWN_T=$(date +%s)
              COMBO_KEY="$HELD_KEY"
              refresh_avoid_async
            elif [ "$VAL" = "UP" ]; then
              if [ "$POWER" = "1" ]; then
                NOW=$(date +%s)
                HELD=$((NOW - DOWN_T))
                if [ -n "$COMBO_KEY" ]; then
                  CACHED="$DEFAULT_AVOID"
                  if [ -f "$AVOID_FILE" ]; then
                    read -r CACHED < "$AVOID_FILE" 2>/dev/null
                  fi
                  [ -z "$CACHED" ] && CACHED="$DEFAULT_AVOID"
                  if [ "$COMBO_KEY" = "$CACHED" ] && [ "$HELD" -le 3 ] && [ $((NOW - LAST)) -ge 1 ]; then
                    LAST=$NOW
                    am broadcast -a "$ACTION_SET" -p "$PKG" --es mode avoid >/dev/null 2>&1
                    echo "RetroCutout: avoid($CACHED) on release (held ${HELD}s) at $NOW" >> "$LOG"
                  else
                    echo "RetroCutout: skipped (combo=$COMBO_KEY avoid=$CACHED held=${HELD}s)" >> "$LOG"
                  fi
                else
                  if [ "$HELD" -le 3 ] && [ $((NOW - LAST)) -ge 1 ]; then
                    LAST=$NOW
                    am broadcast -a "$ACTION_TOGGLE" -p "$PKG" >/dev/null 2>&1
                    echo "RetroCutout: toggled on release (held ${HELD}s) at $NOW" >> "$LOG"
                  else
                    echo "RetroCutout: skipped (long hold ${HELD}s)" >> "$LOG"
                  fi
                fi
              fi
              POWER=0
              COMBO_KEY=""
            fi
            ;;
          *)
            if [ "$VAL" = "DOWN" ]; then
              if [ "$POWER" = "1" ]; then COMBO_KEY="$CODE"; fi
              HELD_KEY="$CODE"
            elif [ "$VAL" = "UP" ]; then
              if [ "$HELD_KEY" = "$CODE" ]; then HELD_KEY=""; fi
            fi
            ;;
        esac
        ;;
      EV_ABS)
        if [ "$CODE" = "ABS_HAT0Y" ]; then
          if [ "$VAL" = "00000001" ] || [ "$VAL" = "1" ]; then
            if [ "$POWER" = "1" ]; then COMBO_KEY="DPAD_DOWN"; fi
            HELD_KEY="DPAD_DOWN"
          elif [ "$VAL" = "ffffffff" ] || [ "$VAL" = "-1" ] || [ "$VAL" = "FFFFFFFF" ]; then
            if [ "$POWER" = "1" ]; then COMBO_KEY="DPAD_UP"; fi
            HELD_KEY="DPAD_UP"
          elif [ "$VAL" = "00000000" ] || [ "$VAL" = "0" ]; then
            if [ "$HELD_KEY" = "DPAD_DOWN" ] || [ "$HELD_KEY" = "DPAD_UP" ]; then
              HELD_KEY=""
            fi
          else
            if [ "$POWER" = "1" ]; then COMBO_KEY="ABS_OTHER"; fi
          fi
        else
          if [ "$POWER" = "1" ]; then COMBO_KEY="ABS_OTHER"; fi
        fi
        ;;
    esac
  done

  kill "$WATCH" 2>/dev/null
  sleep 1
done
