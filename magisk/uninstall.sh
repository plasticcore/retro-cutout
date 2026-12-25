#!/system/bin/sh
# 卸载时清理
pkill -f case-button-toggle 2>/dev/null
rm -f /data/local/tmp/retrocutout.log
