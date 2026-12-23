#!/usr/bin/env bash
set -euo pipefail

# Automated headless AVD screenshot pipeline for The Globe.
# Boots phone + tablet emulators, installs debug build, disables animations,
# configures System UI clean status bar, captures screenshots across screens
# & themes/orientations, and generates screenshots/README.md gallery.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
OUT_DIR="$PROJECT_DIR/screenshots/emulator"
mkdir -p "$OUT_DIR"

ANDROID_SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-$HOME/.android/avd}"
mkdir -p "$ANDROID_AVD_HOME"
ADB="$ANDROID_SDK/platform-tools/adb"
EMULATOR="$ANDROID_SDK/emulator/emulator"
AVDMANAGER="$ANDROID_SDK/cmdline-tools/latest/bin/avdmanager"
SYSIMG="system-images;android-34;google_apis;x86_64"
PKG="com.theglobe.app.debug"
ACTIVITY="com.theglobe.app.MainActivity"

ensure_avd() {
  local name="$1"
  local device="$2"
  if [[ ! -f "$ANDROID_AVD_HOME/${name}.ini" ]]; then
    echo "Creating AVD $name ($device) in $ANDROID_AVD_HOME..."
    echo "no" | "$AVDMANAGER" create avd --force -n "$name" -k "$SYSIMG" --device "$device"
  fi
}

wait_for_boot() {
  local serial="$1"
  "$ADB" -s "$serial" wait-for-device
  for _ in $(seq 1 120); do
    local boot
    boot="$("$ADB" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
    if [[ "$boot" == "1" ]]; then
      sleep 2
      return 0
    fi
    sleep 1
  done
  echo "Timed out waiting for $serial to boot" >&2
  return 1
}

prep_device() {
  local serial="$1"
  "$ADB" -s "$serial" shell settings put global window_animation_scale 0
  "$ADB" -s "$serial" shell settings put global transition_animation_scale 0
  "$ADB" -s "$serial" shell settings put global animator_duration_scale 0
  "$ADB" -s "$serial" shell settings put global sysui_demo_allowed 1
  "$ADB" -s "$serial" shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null || true
  "$ADB" -s "$serial" shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null || true
  "$ADB" -s "$serial" shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null || true
  "$ADB" -s "$serial" shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e mobile hide >/dev/null || true
  "$ADB" -s "$serial" shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null || true
  "$ADB" -s "$serial" shell wm dismiss-keyguard >/dev/null 2>&1 || true
}

capture_route() {
  local serial="$1"
  local route="$2"
  local theme="$3"
  local out_file="$4"
  "$ADB" -s "$serial" shell am force-stop "$PKG"
  "$ADB" -s "$serial" shell am start -W -n "$PKG/$ACTIVITY" \
    --es start_route "$route" \
    --es theme "$theme" >/dev/null
  sleep 2
  "$ADB" -s "$serial" exec-out screencap -p > "$OUT_DIR/$out_file"
  echo "Captured $out_file"
}

run_avd_suite() {
  local avd_name="$1"
  local port="$2"
  local serial="emulator-$port"
  local mode="$3"

  echo "Booting $avd_name on $serial..."
  "$EMULATOR" -avd "$avd_name" -port "$port" -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot-save > "$OUT_DIR/${avd_name}.log" 2>&1 &
  local emu_pid=$!
  trap 'kill "$emu_pid" 2>/dev/null || true' RETURN

  wait_for_boot "$serial"
  prep_device "$serial"
  "$ADB" -s "$serial" install -r "$PROJECT_DIR/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
  "$ADB" -s "$serial" logcat -c

  if [[ "$mode" == "phone" ]]; then
    echo "Measuring cold start timing (debug)..."
    "$ADB" -s "$serial" shell am start -W -n "$PKG/$ACTIVITY" --es start_route "discover" --es theme "SYSTEM" | grep -E "TotalTime|WaitTime" || true
    sleep 2
    capture_route "$serial" "discover" "SYSTEM" "phone_discover_dark.png"
    capture_route "$serial" "dashboard" "SYSTEM" "phone_dashboard_dark.png"
    capture_route "$serial" "dashboard" "LIGHT" "phone_dashboard_light.png"
    capture_route "$serial" "services" "SYSTEM" "phone_services_dark.png"
    capture_route "$serial" "activity" "SYSTEM" "phone_activity_dark.png"
    capture_route "$serial" "search" "SYSTEM" "phone_search_dark.png"
    capture_route "$serial" "settings" "SYSTEM" "phone_settings_dark.png"
    # Landscape phone capture
    "$ADB" -s "$serial" shell settings put system accelerometer_rotation 0
    "$ADB" -s "$serial" shell settings put system user_rotation 1
    capture_route "$serial" "discover" "SYSTEM" "phone_discover_landscape.png"
    "$ADB" -s "$serial" shell settings put system user_rotation 0
    local app_pid
    app_pid="$("$ADB" -s "$serial" shell pidof -s "$PKG" 2>/dev/null | tr -d '\r' || true)"
    local strict_count
    strict_count="$("$ADB" -s "$serial" logcat -d | grep "StrictMode" | grep -c "com.theglobe" || true)"
    local crash_count
    crash_count="$("$ADB" -s "$serial" logcat -d | grep -c "FATAL EXCEPTION" || true)"
    echo "Phone diagnostics (pid=${app_pid:-n/a}): App StrictMode violations=$strict_count, Crashes=$crash_count"
  else
    capture_route "$serial" "discover" "SYSTEM" "tablet_discover_dark.png"
    capture_route "$serial" "dashboard" "SYSTEM" "tablet_dashboard_dark.png"
    capture_route "$serial" "activity" "SYSTEM" "tablet_activity_dark.png"
  fi

  "$ADB" -s "$serial" emu kill >/dev/null 2>&1 || true
  wait "$emu_pid" 2>/dev/null || true
}

echo "Building debug APK..."
(cd "$PROJECT_DIR" && ./gradlew :app:assembleDebug --no-daemon)

ensure_avd "theglobe_phone" "pixel_7"
ensure_avd "theglobe_tablet" "pixel_tablet"

run_avd_suite "theglobe_phone" 5574 "phone"
run_avd_suite "theglobe_tablet" 5576 "tablet"

cat > "$PROJECT_DIR/screenshots/README.md" <<'EOF'
# The Globe — Automated Screenshot Gallery

100% live-API app (zero mocked/demo data, no calendar). Captures cover Discover, Home Dashboard, Library Services, Activity, Search, Settings, and Roborazzi JVM goldens.

## Roborazzi JVM Goldens (`./gradlew verifyRoborazziDebug`)

Committed under [`golden/`](golden/) covering Discover, Discover Detail, Onboarding, Home Dashboard (System/Dark, Light, Empty, Error, Tablet, Landscape), Sonarr Library (Grid & List), and Unified Activity.
EOF

echo "Done! Gallery written to $PROJECT_DIR/screenshots/README.md"
