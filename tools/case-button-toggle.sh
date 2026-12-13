#!/system/bin/sh
# 监听手机壳上的 MODE 键，按下时通知 RetroArch 进程里的 RetroCutout 模块切换模式。
# 适用于「模块的按键 hook 不生效」的情况（RetroArch 走原生输入队列）。
#
# 用法：
#   adb push case-button-toggle.sh /data/local/tmp/
#   adb shell su -c "sh /data/local/tmp/case-button-toggle.sh"
#
# 开机自启：放进 Magisk 的 /data/adb/service.d/，名字以 .sh 结尾，并在开头 sleep 10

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

DEV=$(find_dev)
if [ -z "$DEV" ]; then
  echo "未找到「$DEVNAME」的输入节点，请先让壳连上"
  exit 1
fi

echo "RetroCutout: 监听 $DEV，按壳上的 MODE 键切换"

getevent -l "$DEV" | while read -r line; do
  case "$line" in
    *BTN_MODE*DOWN*)
      am broadcast -a "$ACTION" -p "$PKG" >/dev/null 2>&1
      ;;
  esac
done
