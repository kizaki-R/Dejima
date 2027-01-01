#!/system/bin/sh
# Runs before zygote and blocks the start, so it only compares, unmounts and mounts. It never waits for anything.
MODDIR=${0%/*}
DATA=/data/adb/dejima

# A tool that imitates a restart may run this from an app, whose mounts nobody else can see.
if [ -z "$DEJIMA_INSIDE" ] && [ "$(readlink /proc/self/ns/mnt)" != "$(readlink /proc/1/ns/mnt)" ] && command -v nsenter > /dev/null; then
  export DEJIMA_INSIDE=1
  exec nsenter -t 1 -m sh "$0"
fi

mkdir -p "$DATA/on" "$DATA/overlay"
chmod 700 "$DATA"
# An installed update has taken its place by now.
rm -f "$DATA/installed"
# Empty after a real restart. Otherwise the one that is about to be replaced, which says nothing about this start.
pidof system_server > "$DATA/old_server"

# Restarting only the Android part keeps the mounts of the last start. They would stay after the user switched them off,
# and the copies would be mistaken for changed originals. The hash makes sure that only our own ones go.
# $1: folder with the prepared copies and their list
take_away() {
  [ -f "$1/manifest" ] || return 0
  while read -r OWN HASH TARGET; do
    [ -n "$TARGET" ] || continue
    TIMES=0
    while [ "$TIMES" -lt 5 ] && grep -qF " $TARGET " /proc/self/mountinfo &&
      [ "$(sha256sum "$TARGET" | cut -d ' ' -f 1)" = "$OWN" ]; do
      umount -l "$TARGET" || break
      TIMES=$((TIMES + 1))
    done
  done < "$1/manifest"
}
take_away "$DATA/overlay"
take_away "$DATA/overlay_google"
take_away "$DATA/overlay_wifi"

# Starts that never finished switch the module off. A change that has not proven itself gets one attempt only.
COUNT=$(cat "$DATA/boot_count" 2>/dev/null)
case "$COUNT" in ''|*[!0-9]*) COUNT=0 ;; esac
LIMIT=2
if [ -f "$DATA/pending" ]; then
  # Made by the user in a running system, so this is its first attempt, no matter what was counted before.
  mv -f "$DATA/pending" "$DATA/trying"
  COUNT=0
elif [ -f "$DATA/trying" ]; then
  LIMIT=1
fi
if [ "$COUNT" -ge "$LIMIT" ]; then
  touch "$MODDIR/disable"
  echo rescued > "$DATA/state"
  rm -f "$DATA/boot_count" "$DATA/trying"
  sync
  exit 0
fi
echo $((COUNT + 1)) > "$DATA/boot_count" || exit 0
sync

echo "active $(cat /proc/sys/kernel/random/boot_id)" > "$DATA/state"
: > "$DATA/overlay.log"

# $1: folder with the prepared copies and their list
put_in_place() {
  [ -f "$1/manifest" ] || return 0
  # Each line: SHA-256 of the copy, SHA-256 of the original, path. After a system update the hash differs and the file is
  # left alone, because an outdated copy could take away something the new system needs.
  while read -r OWN HASH TARGET; do
    [ -n "$TARGET" ] || continue
    COPY="$1/$OWN.xml"
    if [ ! -f "$COPY" ] || [ ! -f "$TARGET" ]; then
      echo "missing $TARGET" >> "$DATA/overlay.log"
      continue
    fi
    NOW=$(sha256sum "$TARGET" | cut -d ' ' -f 1)
    if [ "$NOW" != "$HASH" ]; then
      echo "stale $TARGET" >> "$DATA/overlay.log"
      continue
    fi
    if [ "$(sha256sum "$COPY" | cut -d ' ' -f 1)" != "$OWN" ]; then
      echo "damaged $TARGET" >> "$DATA/overlay.log"
      continue
    fi
    # The copy must carry the label of the original, or the system cannot read the file at all.
    LABEL=$(/system/bin/ls -Zd "$TARGET" | cut -d ' ' -f 1)
    if chown 0:0 "$COPY" && chmod 644 "$COPY" && /system/bin/chcon "$LABEL" "$COPY" && mount -o bind "$COPY" "$TARGET"; then
      echo "mounted $TARGET" >> "$DATA/overlay.log"
    else
      echo "failed $TARGET" >> "$DATA/overlay.log"
    fi
  done < "$1/manifest"
}
[ -f "$DATA/on/cn_marker" ] && put_in_place "$DATA/overlay"
[ -f "$DATA/on/google_config" ] && put_in_place "$DATA/overlay_google"
[ -f "$DATA/on/six_ghz" ] && put_in_place "$DATA/overlay_wifi"
exit 0
