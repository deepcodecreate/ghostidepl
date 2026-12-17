#!/usr/bin/env bash
set -euo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT="$HERE/NinjaLspGhostPlugin"
GPL="$HERE/ninjalsp.gpl"
VARIANT="${1:-release}"
if [ -x "$PROJECT/gradlew" ]; then
  GRADLEW=("$PROJECT/gradlew")
else
  GRADLEW=(sh "$PROJECT/gradlew")
fi
cd "$PROJECT"
"${GRADLEW[@]}" --console=plain "assemble$(printf '%s' "$VARIANT" | sed 's/^./\U&/')"
APK_DIR="$PROJECT/app/build/outputs/apk/$VARIANT"
APK="$(find "$APK_DIR" -maxdepth 1 -name '*.apk' | sort | head -n1)"
[ -n "$APK" ] || { echo "no apk in $APK_DIR" >&2; exit 1; }
cp "$APK" "$GPL"
chmod 0644 "$GPL"
printf 'packaged %s (%s)\n' "$GPL" "$(du -h "$GPL" | cut -f1)"
