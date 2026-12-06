#!/usr/bin/env bash
# Откат после неудачной сборки: вернуть исходники из git, убрать классы отключённых функций, применить оставшиеся.
# Использование: revert_features.sh "<remaining csv>" "<core_bad true|false>" "<app name>" "<privacy true|false>"
set -u
REMAINING="${1:-}"; CORE_BAD="${2:-false}"; APP_NAME="${3:-}"; PRIVACY="${4:-true}"
D=TMessagesProj/src/main/java/app/exteraless/design
git checkout -- TMessagesProj/src/main/java TMessagesProj/build.gradle build.gradle
for f in font:CustomFont neon:NeonFrame motion:MotionCues vinyl:VinylPlayer bubbles:GiftBubbles audio:AudioEmoji season:SeasonalTheme; do
  feat="${f%%:*}"; cls="${f##*:}"
  case ",$REMAINING," in *,"$feat",*) ;; *) rm -f "$D/$cls.java" ;; esac
done
if [ "$CORE_BAD" = "true" ]; then rm -f $D/ThemeSpec.java $D/ThemeFormatException.java $D/DesignSystemId.java; fi
bash tools/fork/apply_fork_patches.sh "$APP_NAME"
if [ "$PRIVACY" = "true" ]; then
  python3 tools/fork/apply_privacy.py
else
  # без правок Gradle библиотека Crashlytics вернётся, значит наши пустые классы-заглушки надо убрать
  rm -rf TMessagesProj/src/main/java/app/exteraless/privacy TMessagesProj/src/main/java/com/google/firebase/crashlytics
  echo "[privacy] reverted (Crashlytics library is back)"
fi
if [ -n "$REMAINING" ]; then FORK_FEATURES="$REMAINING" python3 tools/fork/apply_features.py; fi
echo "remaining features: ${REMAINING:-none}; privacy patch: $PRIVACY"
