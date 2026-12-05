#!/usr/bin/env bash
# Идемпотентные патчи форка. Запускается из корня репозитория. Каждый патч сообщает, применён ли он.
set -u
APP_NAME="${1:-}"

UPD=TMessagesProj/src/main/java/app/exteraless/updater/GitHubUpdater.java
if grep -q "FORK_DISABLED_UPDATE_CHECK" "$UPD"; then
  echo "[patch] updater: already disabled"
elif grep -q "public static void check(boolean force) {" "$UPD"; then
  sed -i 's|public static void check(boolean force) {|public static void check(boolean force) {\n        if (true) { return; } // FORK_DISABLED_UPDATE_CHECK: не тянуть обновления из upstream|' "$UPD"
  echo "[patch] updater: automatic update check disabled"
else
  echo "[patch] updater: signature not found, skipped"
fi

LBL=TMessagesProj/src/main/res/values/strings_nax.xml
if [ -n "$APP_NAME" ]; then
  SAFE=$(printf '%s' "$APP_NAME" | sed 's/[&<>"\\|]//g')
  if grep -q 'name="NagramX"' "$LBL"; then
    sed -i "s|\(<string name=\"NagramX\" translatable=\"false\">\)[^<]*\(</string>\)|\1${SAFE}\2|" "$LBL"
    echo "[patch] app label: '$SAFE'"
  else
    echo "[patch] app label: string not found, skipped"
  fi
else
  echo "[patch] app label: unchanged"
fi
