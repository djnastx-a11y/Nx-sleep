#!/usr/bin/env bash
# Tests sur émulateur : tests instrumentés + scénario de bout en bout de l'APK release
# (installation, permissions, navigation, nuit écran verrouillé, plantage forcé puis récupération).
set -u
API="${1:-35}"
OUT=device-out; mkdir -p "$OUT/screens"
PKG=com.nxempire.sleep
RESULT=0
log() { echo "== $*"; echo "$(date +%T) $*" >> "$OUT/e2e.log"; }
shot() { adb exec-out screencap -p > "$OUT/screens/$1.png"; log "capture $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml; }
has() { dump | grep -q "$1"; }
tap() { # tap sur l'élément dont le texte ou la description contient $1
  local xml b; xml=$(dump)
  b=$(echo "$xml" | tr '>' '\n' | grep -E "(text|content-desc)=\"[^\"]*$1" | head -1 | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
  if [ -z "$b" ]; then log "ÉCHEC : élément « $1 » introuvable"; RESULT=1; return 1; fi
  set -- $b; adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )); sleep 2
}
hold() { # appui long via événements DOWN / UP explicites
  local xml b; xml=$(dump)
  b=$(echo "$xml" | tr '>' '\n' | grep -E "(text|content-desc)=\"[^\"]*$1" | head -1 | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+' | tr '\n' ' ')
  [ -z "$b" ] && { log "ÉCHEC : « $1 » introuvable pour l'appui long"; RESULT=1; return 1; }
  set -- $b; local x=$(( ($1+$3)/2 )) y=$(( ($2+$4)/2 ))
  adb shell input motionevent DOWN $x $y; sleep 3; adb shell input motionevent UP $x $y; sleep 3; }
expect() { if has "$1"; then log "OK : « $1 » affiché"; else log "ÉCHEC : « $1 » absent"; RESULT=1; fi }

adb logcat -c
# ---------- 1. Tests instrumentés (debug) ----------
adb install -r -g apks/debug/app-debug.apk
adb install -r -g apks/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e debug false com.nxempire.sleep.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/instrumented.txt"
grep -qE "^OK \(" "$OUT/instrumented.txt" || { log "ÉCHEC tests instrumentés"; RESULT=1; }
adb pull /sdcard/Android/data/$PKG/files/test-results "$OUT/" 2>/dev/null || true
adb uninstall $PKG.test >/dev/null 2>&1; adb uninstall $PKG >/dev/null 2>&1

# ---------- 2. Bout en bout sur l'APK release ----------
adb install apks/release/app-release.apk || { log "ÉCHEC installation release"; exit 1; }
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell dumpsys deviceidle whitelist +$PKG >/dev/null
adb shell am start -W -n $PKG/com.nx.sleep.MainActivity; sleep 4
shot 01-onboarding-1; tap "Continuer"; shot 02-onboarding-2; tap "Continuer"; shot 03-onboarding-3; tap "Commencer"
expect "Votre première nuit vous attend"; shot 04-accueil-vide
for t in Analyse Sons Historique "Réglages"; do tap "$t"; shot "05-onglet-$t"; done
expect "Sensibilit"
tap "Accueil"; tap "Démarrer ma nuit"; sleep 8
expect "Micro actif"; shot 06-nuit-en-cours
log "verrouillage de l'écran pendant 75 s"
adb shell input keyevent KEYCODE_SLEEP; sleep 75
adb shell dumpsys activity services $PKG | grep -q RecordingService && log "OK : service actif écran verrouillé" || { log "ÉCHEC : service arrêté écran verrouillé"; RESULT=1; }
adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 2
adb shell am start -n $PKG/com.nx.sleep.MainActivity --ez open_recording true; sleep 3
shot 07-nuit-apres-verrouillage
log "plantage forcé du processus pendant la nuit"
PID=$(adb shell pidof $PKG); adb shell am crash $PKG || { adb root; sleep 3; adb shell kill -9 "$PID"; }; sleep 5; adb shell input keyevent KEYCODE_BACK
adb shell pidof $PKG && log "processus encore présent" || log "processus tué"
adb shell am start -W -n $PKG/com.nx.sleep.MainActivity; sleep 5
expect "récupérées"; shot 08-recuperation
tap "Historique"; sleep 2; shot 09-historique-apres-nuit
tap "Analyse"; sleep 2; shot 10-analyse-nuit-reelle
tap "Ronflements"; shot 11-analyse-ronflements
tap "Respiration"; shot 12-analyse-respiration
# Deuxième nuit arrêtée proprement (maintien 2,6 s du bouton)
tap "Accueil"; tap "Démarrer ma nuit"; sleep 40
adb shell input tap 540 1200; sleep 2; hold "Maintenir pour terminer"; sleep 6
expect "Respiration"; shot 13-fin-de-nuit
adb shell dumpsys meminfo $PKG | grep -E "TOTAL|Native Heap|Dalvik Heap" > "$OUT/meminfo.txt" || true
adb logcat -d | grep -iE "nxsleep|AndroidRuntime|FATAL" > "$OUT/logcat.txt" || true
log "résultat : $RESULT"
exit $RESULT
