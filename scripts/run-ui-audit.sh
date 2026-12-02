#!/usr/bin/env bash
set -euo pipefail

target=com.profilkesim.pro.uiaudit
runner="$target.test/com.profilkesim.pro.UiAuditInstrumentation"
output="${1:-dist/ui-audit}"
profile="${2:-all}"
replay=""
if [[ -n "${3:-}" ]]; then
  replay="$(python3 scripts/ui-audit-report.py replay-input "$3")"
fi

if [[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" != 1 &&
      "$(adb shell getprop ro.boot.qemu | tr -d '\r')" != 1 ]]; then
  printf 'UI audit requires an Android emulator.\n' >&2
  exit 2
fi

saved_size="$(adb shell wm size | sed -n 's/^Override size: //p' | tr -d '\r')"
saved_density="$(adb shell wm density | sed -n 's/^Override density: //p' | tr -d '\r')"
saved_font="$(adb shell settings get system font_scale | tr -d '\r')"
saved_keyboard="$(adb shell settings get secure show_ime_with_hard_keyboard | tr -d '\r')"
saved_rotation="$(adb shell settings get system accelerometer_rotation | tr -d '\r')"
saved_angle="$(adb shell settings get system user_rotation | tr -d '\r')"
save_animators=()
for option in window_animation_scale transition_animation_scale animator_duration_scale; do
  save_animators+=("$(adb shell settings get global "$option" | tr -d '\r')")
done

restore_setting() {
  local scope="$1" key="$2" value="$3"
  if [[ "$value" == null || -z "$value" ]]; then adb shell settings delete "$scope" "$key" >/dev/null
  else adb shell settings put "$scope" "$key" "$value" >/dev/null
  fi
}

restore() {
  adb shell wm size "${saved_size:-reset}" >/dev/null || true
  adb shell wm density "${saved_density:-reset}" >/dev/null || true
  restore_setting system font_scale "$saved_font" || true
  restore_setting secure show_ime_with_hard_keyboard "$saved_keyboard" || true
  restore_setting system accelerometer_rotation "$saved_rotation" || true
  restore_setting system user_rotation "$saved_angle" || true
  restore_setting global window_animation_scale "${save_animators[0]}" || true
  restore_setting global transition_animation_scale "${save_animators[1]}" || true
  restore_setting global animator_duration_scale "${save_animators[2]}" || true
}
trap restore EXIT

adb install -r -t app/build/outputs/apk/audit/app-audit.apk
adb install -r -t app/build/outputs/apk/androidTest/audit/app-audit-androidTest.apk
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell settings put system accelerometer_rotation 0
for option in window_animation_scale transition_animation_scale animator_duration_scale; do
  adb shell settings put global "$option" 0
done
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

profiles=("$profile")
if [[ "$profile" == all ]]; then profiles=(default compact wide); fi
failed=0
for selected in "${profiles[@]}"; do
  case "$selected" in
    default) size=900x1600; density=240; font=1.0; angle=0 ;;
    compact) size=660x1120; density=320; font=1.30; angle=0 ;;
    wide) size=800x1440; density=240; font=1.25; angle=1 ;;
    *) printf 'Unknown UI audit profile %s\n' "$selected" >&2; exit 2 ;;
  esac
  adb shell wm size "$size"
  adb shell wm density "$density"
  adb shell settings put system font_scale "$font"
  adb shell settings put system user_rotation "$angle"
  adb shell am force-stop "$target"
  adb shell pm clear "$target"
  stage="$output/$selected"
  mkdir -p "$stage"
  extra=()
  if [[ -n "$replay" ]]; then extra=(-e replay "$replay"); fi
  if ! timeout 240 adb shell am instrument -w -r -e profile "$selected" "${extra[@]}" "$runner" | tee "$stage/instrumentation.txt"; then
    failed=1
  fi
  mapfile -t files < <(adb shell run-as "$target" ls files/ui-audit 2>/dev/null | tr -d '\r')
  for file in "${files[@]}"; do
    if [[ "$file" =~ ^[a-zA-Z0-9_-]+\.(png|json)$ ]]; then
      adb exec-out run-as "$target" cat "files/ui-audit/$file" > "$stage/$file"
    fi
  done
  if ! python3 scripts/ui-audit-report.py check "$stage/report.json"; then failed=1; fi
done
if [[ "$profile" == all && -z "$replay" ]]; then
  for recording in scripts/ui-audit-regressions/*.json; do
    [[ -f "$recording" ]] || continue
    name="$(basename "$recording" .json)"
    if ! bash "$0" "${output}-regressions/$name" compact "$recording"; then failed=1; fi
  done
fi
exit "$failed"
