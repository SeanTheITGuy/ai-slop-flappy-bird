# AGENTS.md — Flappy Clone

Instructions for AI agents working in this repository. Follow them across sessions.

## Project overview

- Flappy Bird-inspired Android game: native Java, `SurfaceView` + `SoundPool`, no third-party game engine.
- Entry point: `app/src/main/java/com/example/flappyclone/MainActivity.java` (hosts `GameView`).
- All game logic, physics, rendering, scoring, and sound synthesis: `app/src/main/java/com/example/flappyclone/GameView.java`.
- All art is generated programmatically by `tools/generate_assets.py` (requires Pillow) into `app/src/main/res/drawable/`.
- Package / namespace: `com.example.flappyclone`. `compileSdk`/`targetSdk` 34, `minSdk` 24, Java 17, AGP 8.5.2, Gradle wrapper 8.11.1.

## Working style

- Work autonomously: resolve remaining dependencies, fix compilation errors, build, install, and verify without asking questions unless a decision is truly critical.
- After any code change, rebuild, reinstall, relaunch, and verify (see Build & verify below). Do not report a change as done until it has been built and installed successfully.
- Keep answers short and impersonal.

## Build & verify

```bash
./gradlew assembleDebug --no-daemon
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am force-stop com.example.flappyclone
adb shell monkey -p com.example.flappyclone -c android.intent.category.LAUNCHER 1
sleep 2
adb shell pidof com.example.flappyclone
adb logcat -d --pid=$(adb shell pidof com.example.flappyclone) | grep -iE 'FATAL|AndroidRuntime' || echo "no fatal errors"
```

- Environment: JDK 17, `ANDROID_HOME=/home/smurphy/Android/Sdk`, connected device `T80NEU000000762` (800×1280, density 2.13).
- Build success alone is not enough — smoke-test the launch (a bad theme once crashed the app after a clean build).

## README maintenance (required)

- Whenever a change is made after the initial build/deploy/run, append it to the **"Changes made past initial build/deploy/run"** section of `README.md`, in the same style as the existing entries: a bold-ish heading line for the change, then bullet points describing what changed and why.
- Update other README sections (Features, Tuning, Build) when a change affects them.
- Do not rewrite or reorder existing entries; append new ones at the end of the section.

## Codebase conventions & gotchas

- **Game loop:** capped at 60 fps via `FRAME_INTERVAL_NS = 16_666_667L` — the render thread sleeps for the remainder of each frame budget after `update()`/`draw()`. Keep the `dt` clamp at `0.033f`. Do not revert to a busy-wait loop.
- **Collision hitbox:** use `HITBOX_RADIUS_FRACTION` (0.72× bird radius) for pipe and ground collision — it matches the drawn body sprite (~0.73×). Do not use the full bitmap radius; that reintroduces invisible padding.
- **Text paints:** `textPaint` is white and is only for text on the sky background (score, ready screen, "Tap to play again"). Text on the light game-over panel must use the dark `panelTextPaint`. Never change `textPaint`'s color globally to fix one screen.
- **Theme:** `Theme.FlappyClone` must extend `Theme.AppCompat.NoActionBar` (the activity is an `AppCompatActivity`); a plain `android:Theme.*` parent crashes on launch.
- **Adaptive icons:** `app/src/main/res/mipmap-anydpi-v26/` must contain XML only (`ic_launcher.xml`, `ic_launcher_round.xml`) — PNGs there break the build.
- **Dependencies:** only `androidx.appcompat:appcompat:1.7.0` is used. `app/build.gradle.kts` forces all `kotlin-stdlib*` artifacts to 1.8.22 to avoid duplicate-class failures from old transitive coroutines — keep that block.
- **Asset regeneration:** `tools/generate_assets.py` still writes erroneous anydpi PNGs if re-run; fix the script before regenerating, or clean up the generated `mipmap-anydpi-v26/` PNGs afterwards.
- **Tuning constants** live at the top of `GameView.java` (`GRAVITY_DP_S2`, `FLAP_VELOCITY_DP_S`, `PIPE_GAP_DP`, `PIPE_SPEED_DP_S`, ...). Prefer changing constants over restructuring physics.
