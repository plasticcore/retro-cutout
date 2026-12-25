#!/system/bin/sh
# 管理器的「操作」按钮：每次点击把自定义宽度 +64px（608→672→…→904→608）
# 并切换到自定义模式。背屏和 RetroArch 需要正在运行。
am broadcast -a com.retrocutout.WIDTH_UP -p com.retroarch >/dev/null 2>&1
echo "- 已发送宽度 +64px（循环 608→904→608），并切到自定义模式"
echo "- 画面上的 Toast 会显示实际宽度和摄像头覆盖的像素"
echo "- 最近日志："
tail -n 8 /data/local/tmp/retrocutout.log 2>/dev/null
