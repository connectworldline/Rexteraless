#!/usr/bin/env bash
# Откат: вернуть исходники из git, убрать наши классы ненужных функций, применить оставшиеся функции.
# Использование: revert_features.sh "<remaining features csv>" "<core_bad true|false>" "<app name>"
set -u
REMAINING="${1:-}"; CORE_BAD="${2:-false}"; APP_NAME="${3:-}"
D=TMessagesProj/src/main/java/app/exteraless/design
git checkout -- TMessagesProj/src/main/java
case ",$REMAINING," in *,font,*) ;; *) rm -f $D/CustomFont.java ;; esac
case ",$REMAINING," in *,neon,*) ;; *) rm -f $D/NeonFrame.java ;; esac
if [ "$CORE_BAD" = "true" ]; then rm -f $D/ThemeSpec.java $D/ThemeFormatException.java $D/DesignSystemId.java; fi
bash tools/fork/apply_fork_patches.sh "$APP_NAME"
if [ -n "$REMAINING" ]; then FORK_FEATURES="$REMAINING" python3 tools/fork/apply_features.py; fi
echo "remaining features: ${REMAINING:-none}"
