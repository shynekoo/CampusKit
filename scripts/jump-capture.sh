#!/usr/bin/env bash
# SPDX-License-Identifier: MPL-2.0
# Sourced by the isolated Android 34 runner. Only the disposable playtest package is used.
package=io.qzxy.lite.statstest
activity=$package/io.qzxy.lite.preview.MoreActivity
prefs=/data/user/0/$package/shared_prefs/jump-game.xml
launch_jump() {
  adb_run shell am start -W -n "$activity" --ez io.qzxy.lite.preview.JUMP_GAME true "$@"
  sleep 2
}
# Seed an old save, without any of the new accuracy or quality keys.
sky_fixture() {
  adb_run shell am force-stop "$package"
  printf '<map><string name="sky">%s</string><string name="skin">%s</string><int name="best" value="237"/><int name="total_score" value="932"/></map>\n' "$1" "$2" > "$RUNNER_TEMP/jump.xml"
  adb_run push "$RUNNER_TEMP/jump.xml" /data/local/tmp/jump.xml
  adb_run shell "mkdir -p $(dirname "$prefs"); cp /data/local/tmp/jump.xml $prefs; chown \$(stat -c %u:%g /data/user/0/$package) $prefs; chmod 660 $prefs; restorecon $prefs"
  launch_jump --ei campuskit.jump.seed "${3:--1}"
}
jump() {
  adb_run shell input swipe 265 613 265 613 "$1"
  sleep 1.25
}
back() {
  adb_run shell input keyevent 4
  sleep .7
}
shot fresh
adb_run shell am force-stop "$package"
launch_jump --ez campuskit.jump.cat_gallery true
shot cat
adb_run shell wm size 720x1440
adb_run shell wm density 320
for sky in DAWN DAY SUNSET NIGHT BLOOM SNOW; do
  hero=PAWN
  if [[ "$sky" == NIGHT || "$sky" == SNOW ]]; then hero=ROBOT; fi
  case "$sky" in
    DAWN) seed=10 ;;
    DAY) seed=9 ;;
    SUNSET) seed=12 ;;
    NIGHT) seed=2 ;;
    BLOOM) seed=0 ;;
    SNOW) seed=6 ;;
  esac
  sky_fixture "$sky" "$hero" "$seed"
  shot "$sky"
done
for seed in 23 11 17; do
  sky_fixture DAY ROBOT "$seed"
  shot "special-$seed"
done
adb_run shell wm size 540x1080
adb_run shell wm density 160
adb_run shell cmd uimode night yes
sky_fixture DAY PAWN 10
shot tablet
adb_run shell dumpsys gfxinfo "$package" reset >/dev/null
sleep 12
adb_run shell dumpsys gfxinfo "$package" framestats > screenshots/idle.txt
adb_run shell dumpsys meminfo "$package" > screenshots/memory.txt
adb_run shell am force-stop "$package"
launch_jump --ei campuskit.jump.seed 316
adb_run shell dumpsys gfxinfo "$package" reset >/dev/null
for duration in 689 661 645 552 699 659 673 603; do
  adb_run shell input swipe 390 613 390 613 "$duration"
  sleep 1.25
done
adb_run shell dumpsys gfxinfo "$package" framestats > screenshots/active.txt
shot fork-route
adb_run shell am force-stop "$package"
launch_jump --ei campuskit.jump.seed 316
adb_run shell dumpsys gfxinfo "$package" reset >/dev/null
adb_run shell screenrecord --bit-rate 4500000 --time-limit 38 /sdcard/game.mp4 &
recording=$!
sleep 2
# Timed gestures against a fixed random seed. Scoring, forks and collision still use JumpGame.
for duration in 689 661 645 552 699 659 673 603 638 656 661 579 719 710 687 713 715 571; do
  adb_run shell input swipe 390 613 390 613 "$duration"
  sleep 1.25
done
wait "$recording"
adb_run pull /sdcard/game.mp4 screenshots/game.mp4
adb_run shell dumpsys gfxinfo "$package" framestats > screenshots/play.txt
adb_run shell cmd uimode night no
shot route
sky_fixture BLOOM PAWN 316
jump 689
jump 661
jump 645
adb_run shell input swipe 270 570 270 570 2300 &
touch=$!
sleep .85
adb_run exec-out screencap -p > screenshots/charge.png
wait "$touch"
sleep 2
shot result
tap_ui 分享成绩
shot share
tap_ui 保存高清图
sleep 2
adb_run pull /sdcard/Pictures/CampusKit screenshots/posters || true
back
tap_ui 再来一局
sleep 1
tap_ui 暂停游戏
shot pause
tap_ui 设置
shot settings
tap_ui '选择场景  ·  樱花春日'
shot picker
back
back
tap_ui 数据
shot stats
back
tap_ui 皮肤
shot pawn
tap_ui 小机器人
shot robot
tap_ui 装备
back
tap_ui 继续游戏
shot equipped
adb_run shell cat "$prefs" > screenshots/compatibility.xml
grep -q 'name="best" value="237"' screenshots/compatibility.xml
grep -q 'ROBOT' screenshots/compatibility.xml
