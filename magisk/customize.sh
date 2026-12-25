#!/system/bin/sh
# 安装后修正权限（Windows 打的 zip 没有 unix mode）
chmod 755 "$MODPATH"/*.sh 2>/dev/null
