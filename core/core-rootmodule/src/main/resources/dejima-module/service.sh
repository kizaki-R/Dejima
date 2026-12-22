#!/system/bin/sh
# Runs in the background after the start.
MODDIR=${0%/*}
DATA=/data/adb/dejima

# A crashing system server does not repeat post-fs-data, so the counter alone would not notice it.
WAITED=0
until [ "$(getprop sys.boot_completed)" = 1 ]; do
  sleep 3
  WAITED=$((WAITED + 3))
  if [ "$WAITED" -ge 600 ]; then
    touch "$MODDIR/disable"
    echo rescued > "$DATA/state"
    exit 0
  fi
done

# The start is done, so a restart from here on is usually the user's own and counts as no failure.
COUNT=$(cat "$DATA/boot_count" 2>/dev/null)
TRIED=0
[ -f "$DATA/trying" ] && TRIED=1
rm -f "$DATA/boot_count" "$DATA/trying"
(
  # Unless the system does not keep running, in the same process. Then the marks come back at once, because the user
  # may force a restart any moment.
  SERVER=$(pidof system_server)
  CHECKS=0
  while [ "$CHECKS" -lt 12 ] && [ -n "$SERVER" ] && [ "$(pidof system_server)" = "$SERVER" ]; do
    sleep 5
    CHECKS=$((CHECKS + 1))
  done
  if [ "$CHECKS" -lt 12 ] || ! pidof com.android.systemui > /dev/null; then
    echo "${COUNT:-1}" > "$DATA/boot_count"
    [ "$TRIED" = 1 ] && touch "$DATA/trying"
  fi
) &

# Another module may have put its own copy on top.
if [ -f "$DATA/overlay.log" ]; then
  while read -r RESULT TARGET; do
    if [ "$RESULT" = mounted ] && ! grep -qF " $TARGET " /proc/1/mountinfo; then RESULT=covered; fi
    echo "$RESULT $TARGET"
  done < "$DATA/overlay.log" > "$DATA/overlay.log.new"
  mv -f "$DATA/overlay.log.new" "$DATA/overlay.log"
fi

# Without the app nobody could switch these off any more.
if pm path android > /dev/null 2>&1 && ! pm path com.kizakiworks.dejima > /dev/null 2>&1; then
  rm -f "$DATA"/on/*
  exit 0
fi

if [ -f "$DATA/on/start_shizuku" ]; then
  # Shizuku may start itself; its starter would end a running server and drop every connection.
  sleep 20
  TRY=0
  while [ "$TRY" -lt 3 ] && ! pidof shizuku_server > /dev/null; do
    APK=$(pm path moe.shizuku.privileged.api 2>/dev/null | sed -n 's/^package://p' | grep '/base\.apk$')
    [ -n "$APK" ] || break
    # What runs here has root, so it must be the very app the user agreed to.
    if [ "$(sha256sum "$APK" | cut -d ' ' -f 1)" != "$(cat "$DATA/shizuku.sha256" 2>/dev/null)" ]; then
      echo "Shizuku has changed. Open Dejima once to accept the update." > "$DATA/shizuku.log"
      break
    fi
    for STARTER in "${APK%/*}"/lib/*/libshizuku.so; do
      [ -f "$STARTER" ] && "$STARTER" --apk="$APK" > "$DATA/shizuku.log" 2>&1 && break
    done
    TRY=$((TRY + 1))
    sleep 10
  done
fi
wait
