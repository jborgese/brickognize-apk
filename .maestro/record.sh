#!/usr/bin/env bash
# Films user journeys of the debug app on an emulator. See .maestro/README.md.
set -euo pipefail

readonly APP_ID=com.frootsnoops.brickognize
MAESTRO_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
readonly MAESTRO_DIR
readonly REPO_ROOT=${MAESTRO_DIR%/*}
readonly VIDEOS_ROOT=${BRICKOGNIZE_FLOW_VIDEOS:-$HOME/Videos/brickognize-flows}
readonly BOOT_TIMEOUT=${BOOT_TIMEOUT:-120}
readonly DEVICE_BACKUP=/sdcard/Download/brickognize-demo-bins.json
readonly DEVICE_PHOTO=/sdcard/Pictures/brickognize-demo-part.jpg
readonly DEVICE_TAKE=/sdcard/brickognize-take.mp4
export MAESTRO_CLI_NO_ANALYTICS=1 MAESTRO_DISABLE_UPDATE_CHECK=1
readonly COMPARE_HEIGHT=1600
readonly LEAD_IN_SECONDS=0.7

install=1
compare=0
selectors=()
serial=
run_dir=
recorder_pid=
old_demo_allowed=
old_show_touches=
maestro_cmd=()

usage() {
  cat <<EOF
Usage: .maestro/record.sh [--no-install] [--compare] [FLOW_OR_TAG ...]

Records each selected flow on an emulator and saves the video under
$VIDEOS_ROOT/<flow>/.
With no FLOW_OR_TAG, records every flow. A tag selects every flow that
passes through that screen.

  --no-install  use the debug build already on the emulator
  --compare     also put each new take side by side with the previous one
EOF
}

die() {
  echo "record.sh: $*" >&2
  exit 2
}

all_flows() {
  local file
  for file in "$MAESTRO_DIR"/flows/*.yaml; do
    basename "$file" .yaml
  done
}

flow_tags() {
  sed '/^---$/q' "$MAESTRO_DIR/flows/$1.yaml" | sed -n 's/^  - //p'
}

flows_tagged() {
  local flow
  for flow in $(all_flows); do
    if flow_tags "$flow" | grep -qxF "$1"; then
      echo "$flow"
    fi
  done
}

unknown_selector() {
  local tags
  tags=$(for flow in $(all_flows); do flow_tags "$flow"; done | sort -u | tr '\n' ' ')
  die "no flow or tag named '$1'. Flows: $(all_flows | tr '\n' ' ')- tags: $tags"
}

resolve_flows() {
  local selector matches
  if (( ${#selectors[@]} == 0 )); then
    all_flows
    return
  fi
  for selector in "${selectors[@]}"; do
    matches=$(
      flows_tagged "$selector"
      if [[ -f $MAESTRO_DIR/flows/$selector.yaml ]]; then echo "$selector"; fi
    )
    [[ -n $matches ]] || unknown_selector "$selector"
    echo "$matches"
  done | sort -u
}

resolve_maestro() {
  if [[ -n ${MAESTRO_BIN:-} ]]; then
    maestro_cmd=("$MAESTRO_BIN")
  elif maestro --version >/dev/null 2>&1; then
    maestro_cmd=(maestro)
  elif mise x maestro@cli-2.12.1 -- maestro --version >/dev/null 2>&1; then
    maestro_cmd=(mise x maestro@cli-2.12.1 -- maestro)
  else
    die "Maestro not found. Install it (https://maestro.dev) or set MAESTRO_BIN"
  fi
  "${maestro_cmd[@]}" --version >/dev/null 2>&1 || die "'${maestro_cmd[*]} --version' failed"
}

check_tools() {
  local tool
  for tool in adb git ffmpeg; do
    command -v "$tool" >/dev/null || die "$tool not found on PATH"
  done
  if (( install )); then
    : "${JAVA_HOME:=/usr/lib/jvm/java-17-openjdk-amd64}"
    "$JAVA_HOME/bin/java" -version 2>&1 | grep -q 'version "17' \
      || die "JAVA_HOME ($JAVA_HOME) is not a JDK 17; Gradle 8.9 needs one"
    export JAVA_HOME
  fi
  resolve_maestro
}

pick_device() {
  local emulators
  if [[ -n ${ANDROID_SERIAL:-} ]]; then
    serial=$ANDROID_SERIAL
  else
    mapfile -t emulators < <(adb devices | awk 'NR > 1 && ($2 == "device" || $2 == "offline") && $1 ~ /^emulator-/ { print $1 }')
    case ${#emulators[@]} in
      0) die "no emulator attached. Start one, for example: emulator -avd <name> -no-window -no-snapshot" ;;
      1) serial=${emulators[0]} ;;
      *) die "several emulators attached (${emulators[*]}); set ANDROID_SERIAL to one of them" ;;
    esac
  fi
  [[ $serial == emulator-* ]] || die "$serial is not an emulator. Flows wipe the app's data, so only emulators are allowed"
  export ANDROID_SERIAL=$serial
  adb devices | awk 'NR > 1 { print $1 }' | grep -xF "$serial" >/dev/null || die "$serial is not attached"
}

wait_for_boot() {
  local waited=0
  until [[ $(adb get-state 2>/dev/null) == device \
    && $(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]; do
    (( waited < BOOT_TIMEOUT )) || die "$serial did not finish booting within ${BOOT_TIMEOUT}s"
    sleep 2
    waited=$((waited + 2))
  done
}

install_app() {
  if (( install )); then
    echo "Installing the debug build on $serial..."
    (cd "$REPO_ROOT" && ./gradlew -q :app:installDebug) \
      || die "installing the debug build failed. A release build on the emulator blocks it; remove it with: adb -s $serial uninstall $APP_ID"
  fi
  adb shell dumpsys package "$APP_ID" | grep 'pkgFlags=\[.*DEBUGGABLE' >/dev/null \
    || die "$APP_ID on $serial is missing or not a debug build; refusing to wipe its data"
}

push_if_changed() {
  local source=$1 target=$2 device_size
  device_size=$(adb shell stat -c %s "$target" 2>/dev/null | tr -d '\r') || true
  if [[ $device_size != "$(stat -c %s "$source")" ]]; then
    adb push "$source" "$target" >/dev/null
  fi
}

demo_command() {
  adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null
}

enter_demo_mode() {
  old_demo_allowed=$(adb shell settings get global sysui_demo_allowed | tr -d '\r')
  old_show_touches=$(adb shell settings get system show_touches | tr -d '\r')
  adb shell settings put global sysui_demo_allowed 1
  adb shell settings put system show_touches 1
  demo_command enter
  demo_command clock -e hhmm 1200
  demo_command battery -e level 100 -e plugged false
  demo_command network -e wifi show -e level 4 -e fully true
  demo_command network -e mobile show -e datatype none -e level 4 -e fully true
  demo_command notifications -e visible false
}

exit_demo_mode() {
  [[ -n $old_demo_allowed ]] || return 0
  demo_command exit || true
  restore_setting global sysui_demo_allowed "$old_demo_allowed"
  restore_setting system show_touches "$old_show_touches"
  old_demo_allowed=
}

restore_setting() {
  local namespace=$1 key=$2 value=$3
  if [[ $value == null || -z $value ]]; then
    adb shell settings delete "$namespace" "$key" >/dev/null || true
  else
    adb shell settings put "$namespace" "$key" "$value" || true
  fi
}

stop_recorder() {
  [[ -n $recorder_pid ]] || return 0
  adb shell pkill -INT screenrecord >/dev/null 2>&1 || true
  wait "$recorder_pid" 2>/dev/null || true
  recorder_pid=
}

cleanup() {
  trap '' INT TERM
  [[ -n $serial ]] || return 0
  stop_recorder
  adb shell rm -f "$DEVICE_TAKE" >/dev/null 2>&1 || true
  exit_demo_mode
  [[ -z $run_dir ]] || rm -rf "$run_dir"
}

run_maestro() {
  local label=$1 file=$2
  "${maestro_cmd[@]}" --device "$serial" test --test-output-dir "$run_dir/$label" \
    --debug-output "$run_dir/$label/maestro" "$file" >"$run_dir/$label.log" 2>&1
}

report_failure() {
  local label=$1 log_copy=$2 failed_step
  cp "$run_dir/$label.log" "$log_copy"
  cp -r "$run_dir/$label" "${log_copy%.log}-debug" 2>/dev/null || true
  failed_step=$(grep -m 1 -A 1 -- '\.\.\. FAILED$' "$log_copy") || failed_step=$(grep -v '^WARNING' "$log_copy" | tail -n 8)
  echo "  ✗ $label failed (log: $log_copy, Maestro debug output: ${log_copy%.log}-debug):" >&2
  printf '    %s\n' "${failed_step//$'\n'/$'\n'    }" >&2
}

opening_still_end() {
  ffmpeg -hide_banner -i "$1" -vf freezedetect=n=0.003:d=0.5 -map 0:v -f null - 2>&1 \
    | awk '/freeze_start: / { opening = ($NF < 0.5) } opening && /freeze_end: / { print $NF; exit }'
}

trim_lead_in() {
  local take=$1 still_end start
  still_end=$(opening_still_end "$take")
  [[ -n $still_end ]] || return 0
  start=$(awk -v end="$still_end" -v keep="$LEAD_IN_SECONDS" 'BEGIN { s = end - keep; print (s > 0 ? s : 0) }')
  ffmpeg -v error -ss "$start" -i "$take" -an -fps_mode passthrough -enc_time_base demux -c:v libx264 -crf 18 -preset veryfast -pix_fmt yuv420p \
    -y "$take.trimmed.mp4"
  mv "$take.trimmed.mp4" "$take"
}

previous_take() {
  local flow=$1 new=$2
  find "$VIDEOS_ROOT/$flow" -maxdepth 1 -name '*.mp4' ! -name '*_FAILED.mp4' ! -path "$new" \
    | sort | tail -n 1
}

compare_takes() {
  local flow=$1 new=$2 previous out
  previous=$(previous_take "$flow" "$new")
  if [[ -z $previous ]]; then
    echo "  no earlier passing take of $flow to compare with"
    return 0
  fi
  mkdir -p "$VIDEOS_ROOT/$flow/compare"
  out="$VIDEOS_ROOT/$flow/compare/$(basename "$new" .mp4)_vs_$(basename "$previous")"
  ffmpeg -v error -i "$new" -i "$previous" -filter_complex \
    "[0:v]fps=30,scale=-2:${COMPARE_HEIGHT}[new];[1:v]fps=30,scale=-2:${COMPARE_HEIGHT}[old];[new][old]hstack=inputs=2" \
    -an -c:v libx264 -crf 23 -preset veryfast -pix_fmt yuv420p -y "$out"
  echo "  side by side (new on the left): $out"
}

record_flow() {
  local flow=$1 stamp=$2 out_dir="$VIDEOS_ROOT/$1" status=0 name
  mkdir -p "$out_dir"
  echo "▶ $flow: setting up"
  if ! run_maestro "$flow-setup" "$MAESTRO_DIR/setup/$flow.yaml"; then
    report_failure "$flow-setup" "$out_dir/${stamp}_FAILED-setup.log"
    return 1
  fi
  echo "▶ $flow: recording"
  adb shell screenrecord --bit-rate 8000000 --time-limit 0 "$DEVICE_TAKE" &
  recorder_pid=$!
  sleep 1
  run_maestro "$flow" "$MAESTRO_DIR/flows/$flow.yaml" || status=$?
  sleep 1
  stop_recorder
  name=$stamp
  (( status == 0 )) || name=${stamp}_FAILED
  if ! adb pull "$DEVICE_TAKE" "$run_dir/take.mp4" >/dev/null 2>&1; then
    echo "  ✗ $flow: could not pull the recording from $serial" >&2
    return 1
  fi
  adb shell rm -f "$DEVICE_TAKE"
  trim_lead_in "$run_dir/take.mp4" || echo "  could not trim the opening still; keeping the full take" >&2
  mv "$run_dir/take.mp4" "$out_dir/$name.mp4" || return 1
  if (( status != 0 )); then
    report_failure "$flow" "$out_dir/$name.log"
    echo "  failed take: $out_dir/$name.mp4" >&2
    return 1
  fi
  echo "  ✓ $out_dir/$name.mp4"
  if (( compare )); then
    compare_takes "$flow" "$out_dir/$name.mp4"
  fi
}

main() {
  local arg flows flow stamp failures=0
  for arg in "$@"; do
    case $arg in
      --no-install) install=0 ;;
      --compare) compare=1 ;;
      -h | --help) usage; exit 0 ;;
      -*) usage >&2; exit 2 ;;
      *) selectors+=("$arg") ;;
    esac
  done

  flows=$(resolve_flows)
  for flow in $flows; do
    [[ -f $MAESTRO_DIR/setup/$flow.yaml ]] || die "flows/$flow.yaml has no setup/$flow.yaml"
  done

  check_tools
  pick_device
  trap cleanup EXIT
  trap 'echo "Stopping; restoring the emulator settings..." >&2; exit 130' INT TERM
  wait_for_boot
  install_app

  run_dir=$(mktemp -d)
  push_if_changed "$MAESTRO_DIR/fixtures/demo-bins.json" "$DEVICE_BACKUP"
  push_if_changed "$MAESTRO_DIR/fixtures/scan-photo.jpg" "$DEVICE_PHOTO"
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$DEVICE_PHOTO" >/dev/null
  enter_demo_mode

  stamp="$(date +%Y-%m-%d_%H%M%S)_$(git -C "$REPO_ROOT" describe --always --dirty)"
  (( install )) || stamp+=-noinstall
  for flow in $flows; do
    record_flow "$flow" "$stamp" || failures=$((failures + 1))
  done

  if (( failures > 0 )); then
    echo "$failures of $(wc -w <<<"$flows") flows failed" >&2
    exit 1
  fi
  echo "All $(wc -w <<<"$flows") flows recorded"
}

main "$@"
