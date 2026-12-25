#!/system/bin/sh
# Magisk / KernelSU 开机脚本（late_start service）
MODDIR=${0%/*}
LOG=/data/local/tmp/retrocutout.log

chmod 755 "$MODDIR/case-button-toggle.sh" 2>/dev/null
echo "module: boot, start watcher" >> "$LOG"

# 壳通常比系统起得晚，脚本内部会每 3 秒重试，这里只等一会儿再拉起
( sleep 10; exec sh "$MODDIR/case-button-toggle.sh" ) >/dev/null 2>&1 &
