#!/system/bin/sh
# Called before the user restarts only the Android part, so that this is not taken for a crash.
WATCHER=$(cat /data/adb/dejima/watcher 2>/dev/null)
rm -f /data/adb/dejima/watcher
case "$WATCHER" in ''|*[!0-9]*) exit 0 ;; esac
# The number may belong to another program by now.
grep -q dejima "/proc/$WATCHER/cmdline" 2>/dev/null && kill "$WATCHER"
exit 0
