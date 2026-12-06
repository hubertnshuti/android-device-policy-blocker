#!/usr/bin/env bash
# Analyzes, tests and builds Focus Lock, then copies the APKs to artifacts/.
#   scripts/build.sh            debug APK
#   scripts/build.sh --release  debug and release APKs (release needs android/key.properties)
set -euo pipefail
cd "$(dirname "$0")/.."

echo "==> Dependencies";     flutter pub get
echo "==> Dart analysis";    flutter analyze
echo "==> Dart tests";       flutter test
echo "==> Debug APK";        flutter build apk --debug
echo "==> Kotlin tests";     (cd android && ./gradlew :app:testDebugUnitTest --console=plain -q)

mkdir -p artifacts
cp build/app/outputs/flutter-apk/app-debug.apk artifacts/app-debug.apk

if [ "${1:-}" = "--release" ]; then
  [ -f android/key.properties ] || echo "warning: android/key.properties not found; release will use the debug key"
  echo "==> Release APK"; flutter build apk --release
  cp build/app/outputs/flutter-apk/app-release.apk artifacts/app-release.apk
fi

echo "==> Verifying"
APKSIGNER=$(ls "${ANDROID_HOME:-$ANDROID_SDK_ROOT}"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)
for apk in artifacts/*.apk; do
  if [ -n "$APKSIGNER" ]; then "$APKSIGNER" verify "$apk" && echo "  $apk: signature OK"; fi
  echo "  $apk: $(du -h "$apk" | cut -f1)  sha256 $(sha256sum "$apk" | cut -c1-16)..."
done
