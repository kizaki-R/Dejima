#!/system/bin/sh
# The Wi-Fi driver starts earlier than any module, so it may have missed the copies that open 6 GHz. If the band is still
# closed, the driver is loaded once more, which interrupts Wi-Fi for a few seconds. Whatever goes wrong, the phone gets
# back the driver and the settings it had.
DATA=/data/adb/dejima
DIR=$DATA/overlay_wifi
# What the user had switched on. Exists only while Wi-Fi is down because of this script.
DOWN=$DATA/wifi_down

if [ -z "$DEJIMA_INSIDE" ] && [ "$(readlink /proc/self/ns/mnt)" != "$(readlink /proc/1/ns/mnt)" ] && command -v nsenter > /dev/null; then
  export DEJIMA_INSIDE=1
  exec nsenter -t 1 -m -- sh "$0"
fi

say() { echo "wifi $*" >> "$DATA/overlay.log"; }
is_open() { iw phy 2> /dev/null | grep -q 'Band 4:'; }

# The commands are refused until the service behind them is there.
give_back() {
  WAITED=0
  until cmd wifi status > /dev/null 2>&1 || [ "$WAITED" -ge 60 ]; do
    sleep 2
    WAITED=$((WAITED + 2))
  done
  read -r WIFI SCAN < "$DOWN"
  [ "$SCAN" = 1 ] && cmd wifi set-scan-always-available enabled
  case "$WIFI" in 1 | 2) cmd wifi set-wifi-enabled enabled ;; esac
}

if [ -f "$DOWN" ]; then
  # The phone restarted in the middle of it, so there is no second attempt.
  rm -f "$DATA/on/six_ghz"
  give_back
  rm -f "$DOWN"
  say "switched off, because the phone restarted while the driver was being loaded"
  exit 0
fi

[ -f "$DATA/on/six_ghz" ] && [ -f "$DIR/manifest" ] || exit 0
read -r OWN HASH TARGET < "$DIR/manifest"
ours() { [ "$(sha256sum "$TARGET" | cut -d ' ' -f 1)" = "$OWN" ]; }
ours || exit 0

set -- $(sed -n 's/^\(qca_cld3_[a-z0-9_]*\) .*/\1/p' /proc/modules)
[ $# = 1 ] || exit 0
DRIVER=$1
FILE=/vendor_dlkm/lib/modules/$DRIVER.ko
HAL=$(getprop | sed -n 's/^\[init\.svc\.\([a-z._]*wifi_hal[a-z_]*\)\]: \[running\]$/\1/p' | head -n 1)
[ -f "$FILE" ] && [ -n "$HAL" ] && iw phy 2> /dev/null | grep -q 'Band 1:' || exit 0
if is_open; then
  say "open since the start"
  exit 0
fi

loaded() { grep -q "^$DRIVER " /proc/modules; }
unload() {
  ip link set wlan0 down 2> /dev/null
  sleep 1
  timeout 20 rmmod "$DRIVER"
  sleep 1
  ! loaded
}
OPTION=$(cat "/sys/module/$DRIVER/parameters/prealloc_disabled" 2> /dev/null)
load() {
  timeout 30 insmod "$FILE" ${OPTION:+"prealloc_disabled=$OPTION"}
  WAITED=0
  until [ -e /sys/class/net/wlan0 ] || [ "$WAITED" -ge 20 ]; do
    sleep 1
    WAITED=$((WAITED + 1))
  done
  # The bands are known a little later than the interface.
  sleep 4
  [ -e /sys/class/net/wlan0 ]
}

echo "$(settings get global wifi_on) $(settings get global wifi_scan_always_enabled)" > "$DOWN"
sync
echo dejima_wifi > /sys/power/wake_lock
cmd wifi set-scan-always-available disabled
cmd wifi set-wifi-enabled disabled
sleep 3
stop wpa_supplicant
stop "$HAL"
sleep 2

UNLOADED=0
if unload && UNLOADED=1 && load && is_open; then
  say "open after loading the driver again"
else
  rm -f "$DATA/on/six_ghz"
  ours && umount -l "$TARGET"
  if [ "$UNLOADED" = 1 ]; then
    loaded && unload
    loaded || load
  fi
  say "switched off, because 6 GHz stayed closed"
fi

start "$HAL"
WAITED=0
until service check android.hardware.wifi.IWifi/default | grep -q ': found' || [ "$WAITED" -ge 15 ]; do
  sleep 1
  WAITED=$((WAITED + 1))
done
sleep 2
give_back
echo dejima_wifi > /sys/power/wake_unlock
# A driver that brings the phone down does so right away.
sleep 30
rm -f "$DOWN"
sync
