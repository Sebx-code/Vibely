#!/usr/bin/env bash
# Lance uniquement un AVD local. Ne touche pas aux téléphones connectés.
set -euo pipefail
cd "$(dirname "$0")/.."
avd=${VIBELY_AVD:-Pixel_6_API_35}
apk=build/tasks/_androidApp_buildAndroidDebug/gradle-project-debug.apk
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/Library/Android/sdk"}}
export PATH="$PATH:$sdk/platform-tools:$sdk/emulator"

for url in http://127.0.0.1:8082/api/mobile-config http://127.0.0.1:54321/auth/v1/health; do
    curl --noproxy '*' -fsS --max-time 8 -o /dev/null "$url" || {
        echo "Service indisponible sur $url. Démarre Supabase et le serveur Vibely." >&2
        exit 1
    }
done

find_avd() {
    local device name
    for device in $(adb devices | awk '/^emulator-[0-9]+[[:space:]]+device$/ {print $1}'); do
        name=$(adb -s "$device" emu avd name | tr -d '\r' | sed -n '1p')
        if [[ "$name" == "$avd" ]]; then
            echo "$device"
            return
        fi
    done
    return 0
}

adb start-server
serial=$(find_avd)
if [[ -z "$serial" ]]; then
    emulator -list-avds | grep -Fxq "$avd" || {
        echo "AVD introuvable. Choisis VIBELY_AVD avec emulator -list-avds." >&2
        exit 1
    }
    log=$(mktemp "${TMPDIR:-/tmp}/vibely-emulator.XXXXXX")
    echo "Démarrage de $avd. Journal dans $log"
    nohup emulator -avd "$avd" -no-snapshot -no-boot-anim -gpu swiftshader \
        -feature -Vulkan -cores 4 -memory 3072 -no-audio -camera-back none \
        -camera-front none </dev/null >"$log" 2>&1 &
fi

deadline=$((SECONDS + 240))
until [[ -n "$serial" && "$(adb -s "$serial" shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do
    if (( SECONDS >= deadline )); then
        echo "Démarrage de $avd trop long. Vérifie adb devices." >&2
        exit 1
    fi
    sleep 3
    serial=$(find_avd)
done

if [[ ${1:-} != --no-build ]]; then
    ./kotlin build -m androidApp
fi
pixel() { adb -s "$serial" "$@"; }
pixel reverse tcp:8082 tcp:8082
pixel reverse tcp:54321 tcp:54321
pixel install -r "$apk"
pixel shell input keyevent KEYCODE_WAKEUP
pixel shell wm dismiss-keyguard
pixel shell am start -W -n com.sebxcode.vibely/.MainActivity
for attempt in {1..10}; do
    sleep 2
    if pixel shell dumpsys window | grep -E 'mCurrentFocus=.*com\.sebxcode\.vibely/.*MainActivity' >/dev/null; then
        echo "Vibely est ouverte sur $avd ($serial)."
        exit 0
    fi
done
echo "Vibely n’a pas pris le premier plan. Consulte adb -s $serial shell dumpsys activity exit-info com.sebxcode.vibely" >&2
exit 1
