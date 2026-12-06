#!/usr/bin/env bash
# Checks that the tools needed to build Focus Lock are installed.
set -uo pipefail

ok=true
check() {
  local name="$1" cmd="$2"
  if out=$(eval "$cmd" 2>/dev/null | head -1) && [ -n "$out" ]; then
    printf '  %-14s %s\n' "$name" "$out"
  else
    printf '  %-14s MISSING\n' "$name"; ok=false
  fi
}

echo "Focus Lock build environment"
check "Flutter"     "flutter --version | head -1"
check "Dart"        "dart --version 2>&1"
check "Java"        "java -version 2>&1 | head -1"
check "Android SDK" "echo \${ANDROID_HOME:-\${ANDROID_SDK_ROOT:-}}"
check "adb"         "adb version | head -1"
check "git"         "git --version"

if $ok; then
  echo "All required tools found. Run: flutter doctor -v for details."
else
  echo "Install the missing tools (Flutter 3.50+, JDK 17+, Android SDK 36). adb is only needed to install and provision."
  exit 1
fi
