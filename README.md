# Flappy Clone

A Flappy Bird-inspired Android game (native Java, `SurfaceView` + `SoundPool`, no third-party game engine). 100% locally generated AI slop. No cloud models were harmed in the making of this game.

## Disclaimer
NOT INTENDED FOR PUBLIC CONSUMPTION. This is entirely a test of AI coding, the good and the bad, and not meant to be an actual game you play.

## Project Notes
- Initial Prompt: "Create a flappy bird inspired game for android including all art assets. For this first draft, ask no further questions and make sensible assumptions unless at a critical functionality juncture." 
- Model: Meta Muse Glimmer 1.5, 30B parameters, Q4_K_S GGUF.
- Inference: Local llama.cpp server.
- Agent harness: Native VS Code Agent mode.
- Starting point: An empty directory.
- Human intervention: Installing the Android toolchain, playtesting, reporting bugs and requesting gameplay adjustments.
- Unexpected agent behaviour: Independently discovering and deploying to a connected Android tablet.

## Changes made past initial build/deploy/run
- Difficulty / first-obstacle fix
  - Reduced the bird's collision hitbox from 0.85× to 0.72× the bird radius, matching the drawn body sprite (~0.73×) and removing the invisible padding.
  - Applied the reduced hitbox to both pipe collision and ground collision.
  - Reduced flap velocity from -620 to -480 dp/s, cutting the rise per flap from ~107 dp to ~64 dp.
  - Increased the pipe gap from 165 to 175 dp.
- 60 fps cap
  - Added a 16,666,667 ns frame budget (FRAME_INTERVAL_NS) to the game loop.
  - The render thread now sleeps for the remainder of each frame budget after update()/draw() instead of busy-spinning.
  - Switched loop timing from SystemClock.uptimeMillis() to System.nanoTime().
  - Retained the dt clamp at 0.033f so physics do not jump if a frame overruns.
- Game-over screen text contrast
  - Added a dedicated dark `panelTextPaint` (dark brown, bold, centered) for text drawn on the light game-over panel.
  - "GAME OVER", "Score", score, "Best", and best score now use the dark paint instead of the white `textPaint`, which was invisible on the white panel.
  - "Tap to play again" (drawn below the panel on the sky) and the in-game/ready-screen text remain white.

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
