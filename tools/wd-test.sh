#!/system/bin/sh
# 验证看门狗的阈值不会误杀：getevent 阻塞时 CPU 应几乎为 0
getevent -l /dev/input/event0 >/dev/null 2>&1 &
P=$!
L=0
i=1
while [ $i -le 4 ]; do
  sleep 3
  J=$(awk '{print $14+$15}' "/proc/$P/stat" 2>/dev/null)
  echo "sample $i jiffies=$J delta=$((J - L))"
  L=$J
  i=$((i + 1))
done
kill "$P" 2>/dev/null
