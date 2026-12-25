#!/system/bin/sh
# 离线验证状态机：用模拟事件流跑一遍，不碰真实设备
TRIGGER=BTN_MODE

run_case() {
  POWER=0; COMBO=0; OTHER=0; DOWN_T=0; LAST=0
  while read -r line; do
    case "$line" in
      *"$TRIGGER"*DOWN*)
        POWER=1; DOWN_T=$(date +%s)
        if [ "$OTHER" -gt 0 ]; then COMBO=1; else COMBO=0; fi
        ;;
      *"$TRIGGER"*UP*)
        if [ "$POWER" = "1" ]; then
          NOW=$(date +%s); HELD=$((NOW - DOWN_T))
          if [ "$COMBO" = "0" ] && [ "$HELD" -le 3 ] && [ $((NOW - LAST)) -ge 1 ]; then
            LAST=$NOW; echo "  -> TOGGLE (held ${HELD}s)"
          else
            echo "  -> SKIP (combo=$COMBO held=${HELD}s)"
          fi
        fi
        POWER=0; COMBO=0
        ;;
      *EV_KEY*DOWN*)
        OTHER=$((OTHER + 1)); if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
      *EV_KEY*UP*)
        if [ "$OTHER" -gt 0 ]; then OTHER=$((OTHER - 1)); fi
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
      *EV_ABS*)
        if [ "$POWER" = "1" ]; then COMBO=1; fi
        ;;
    esac
  done
}

echo "A) 单击电源键"
printf 'EV_KEY BTN_MODE DOWN\nEV_KEY BTN_MODE UP\n' | run_case

echo "B) power + 十字下（EV_ABS）"
printf 'EV_KEY BTN_MODE DOWN\nEV_ABS ABS_HAT0Y ffffffff\nEV_SYN SYN_REPORT 00000000\nEV_ABS ABS_HAT0Y 00000000\nEV_KEY BTN_MODE UP\n' | run_case

echo "C) 先按住 B 键，再按电源键"
printf 'EV_KEY BTN_EAST DOWN\nEV_KEY BTN_MODE DOWN\nEV_KEY BTN_MODE UP\nEV_KEY BTN_EAST UP\n' | run_case

echo "D) 长按 4 秒后抬起"
( printf 'EV_KEY BTN_MODE DOWN\n'; sleep 4; printf 'EV_KEY BTN_MODE UP\n' ) | run_case

echo "E) 只按其他键"
printf 'EV_KEY BTN_EAST DOWN\nEV_KEY BTN_EAST UP\nEV_ABS ABS_HAT0X ffffffff\nEV_ABS ABS_HAT0X 00000000\n' | run_case

echo "F) 连按两次（1 秒内）"
printf 'EV_KEY BTN_MODE DOWN\nEV_KEY BTN_MODE UP\nEV_KEY BTN_MODE DOWN\nEV_KEY BTN_MODE UP\n' | run_case
