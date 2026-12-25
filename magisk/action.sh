#!/system/bin/sh
# 管理器的「操作」按钮：打开 RetroCutout 设置界面
am start -n com.retrocutout/.SettingsActivity --user 0 >/dev/null 2>&1
echo "- 已请求打开 RetroCutout 设置（如未弹出，检查模块 APK 是否已安装 1.3+）"
echo "- 也可以用 adb: am start -n com.retrocutout/.SettingsActivity"
echo "- 最近日志："
tail -n 8 /data/local/tmp/retrocutout.log 2>/dev/null
