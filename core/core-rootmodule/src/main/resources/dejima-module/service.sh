#!/system/bin/sh
# Runs after the start, and some tools wait for it to end before they restart Android.
if [ "$1" != background ]; then
  sh "$0" background < /dev/null > /dev/null 2>&1 &
  exit 0
fi
MODDIR=${0%/*}
DATA=/data/adb/dejima

# A crashing system server does not repeat post-fs-data, so the counter alone would not notice it.
OLD=$(cat "$DATA/old_server" 2>/dev/null)
WAITED=0
until [ "$(getprop sys.boot_completed)" = 1 ] && SERVER=$(pidof system_server) && [ "$SERVER" != "$OLD" ]; do
  sleep 3
  WAITED=$((WAITED + 3))
  [ "$WAITED" -ge 600 ] || continue
  if [ -n "$OLD" ] && [ "$(pidof system_server)" = "$OLD" ]; then
    # Nothing was restarted after all.
    rm -f "$DATA/boot_count"
  else
    touch "$MODDIR/disable"
    echo rescued > "$DATA/state"
  fi
  exit 0
done

# The start is done, so a restart from here on is usually the user's own and counts as no failure.
COUNT=$(cat "$DATA/boot_count" 2>/dev/null)
TRIED=0
[ -f "$DATA/trying" ] && TRIED=1
rm -f "$DATA/boot_count" "$DATA/trying"
(
  # Unless the system does not keep running, in the same process. Then the marks come back at once, because the user
  # may force a restart any moment.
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
echo "$!" > "$DATA/watcher"

# Another module may have put its own copy on top.
if [ -f "$DATA/overlay.log" ]; then
  while read -r RESULT TARGET; do
    if [ "$RESULT" = mounted ] && ! grep -qF " $TARGET " /proc/1/mountinfo; then RESULT=covered; fi
    echo "$RESULT $TARGET"
  done < "$DATA/overlay.log" > "$DATA/overlay.log.new"
  mv -f "$DATA/overlay.log.new" "$DATA/overlay.log"
fi

# After a restart of Android alone the start counts as done long before apps can be found.
WAITED=0
until pm path android > /dev/null 2>&1 || [ "$WAITED" -ge 120 ]; do
  sleep 2
  WAITED=$((WAITED + 2))
done

# Without the app nobody could switch these off any more.
if pm path android > /dev/null 2>&1 && ! pm path com.kizakiworks.dejima > /dev/null 2>&1; then
  rm -f "$DATA"/on/*
  sh "$MODDIR/wifi-band.sh"
  exit 0
fi

sh "$MODDIR/wifi-band.sh" &

if [ -f "$DATA/on/start_shizuku" ]; then
  # Shizuku may start itself; its starter would end a running server and drop every connection. One that is older than
  # the system server is left from before a restart of Android alone, and no app can reach it any more.
  began() { sed 's/.*) //' "/proc/$1/stat" 2>/dev/null | cut -d ' ' -f 20; }
  usable() {
    NOW=$(pidof shizuku_server) && [ "$(began "${NOW%% *}")" -gt "$(began "$SERVER")" ] 2>/dev/null
  }
  sleep 20
  TRY=0
  while [ "$TRY" -lt 3 ] && ! usable; do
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
