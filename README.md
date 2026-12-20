# Flappy Clone

A Flappy Bird-inspired Android game (native Java, `SurfaceView` + `SoundPool`, no third-party game engine). 100% locally generated AI slop. No cloud models were harmed in the making of this game.

## Disclaimer
NOT INTENDED FOR PUBLIC CONSUMPTION. This is entirely a test of AI coding, the good and the bad, and not meant to be an actual game you play.

## Features
- Tap to flap, gravity physics, bird tilts with velocity, 3-frame wing animation
- Scrolling parallax-style background, tileable ground, capped pipes
- Score, persistent best score (`SharedPreferences`), medal at 10+ points
- Ready / Playing / Game Over states, synthesized sound effects
- All art and sound generated programmatically — see `tools/generate_assets.py`

## Build
Requires Android Studio (Hedgehog+) or JDK 17 + Android SDK (API 34).

```bash
# Android Studio: open this folder and Run ▶
# Command line (after installing the Gradle wrapper via Android Studio, or):
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Regenerate assets
```bash
python3 tools/generate_assets.py   # requires Pillow
```

## Tuning
Physics constants live at the top of `GameView.java` (`GRAVITY_DP_S2`, `FLAP_VELOCITY_DP_S`, `PIPE_GAP_DP`, `PIPE_SPEED_DP_S`, ...).
