#!/system/bin/sh
# 粗略测量：阻塞读 evdev 与「找不到设备轮询」两种状态下的 CPU/内存开销
DEV=$(ls /dev/input/event* 2>/dev/null | head -1)
echo "test device: $DEV"

getevent -l "$DEV" >/dev/null 2>&1 &
P=$!
sleep 1
T0=$(awk '{print $14+$15}' /proc/$P/stat 2>/dev/null)
sleep 10
T1=$(awk '{print $14+$15}' /proc/$P/stat 2>/dev/null)
RSS=$(awk '{print $2}' /proc/$P/statm 2>/dev/null)
echo "A) getevent 阻塞等待按键: jiffies=$((T1 - T0)) / 10s, rss=$((RSS * 4)) KB"
kill "$P" 2>/dev/null

cd /data/local/tmp || exit 1
sh case-button-toggle.sh >/dev/null 2>&1 &
Q=$!
sleep 5
U0=$(awk '{print $14+$15}' /proc/$Q/stat 2>/dev/null)
sleep 20
U1=$(awk '{print $14+$15}' /proc/$Q/stat 2>/dev/null)
RQ=$(awk '{print $2}' /proc/$Q/statm 2>/dev/null)
echo "B) 壳未连接时的轮询: jiffies=$((U1 - U0)) / 20s, rss=$((RQ * 4)) KB"
pkill -f case-button-toggle 2>/dev/null
