# Shell performance on TVs

How the shell reaches a steady 60 fps on Android TV and Google TV devices (TVs and TV boxes), and how it is measured. Owner
decision (2026-11-30, issue [#145](https://github.com/DELOS-STREAM/DELOS-android/issues/145)): one APK; optimisations that remove
or shorten a visual apply only where `isTvDevice` is true (the leanback feature); optimisations without a visual change apply
everywhere.

| Topic | Where |
|---|---|
| TV remote keys, the look of a new TV profile | [CONTROLS_AND_TEXT.md](CONTROLS_AND_TEXT.md), "TV remote control" |
| The backdrop, its layers and the hero | [SHELL_ARCHITECTURE.md](SHELL_ARCHITECTURE.md) |

## Target hardware

Most TVs and TV boxes have four Cortex-A53/A55 cores, a Mali GPU (G31 MP2 to G57) or a PowerVR GE9215, 2–4 GB of RAM and a
32-bit userspace (`armeabi-v7a`). The test TV is a TCL Smart TV Pro (MediaTek MT9689, Mali-G52, 2.4 GB, Android 14); the floor
of the class is Amlogic S905X4 / Mali-G31 MP2. A TV's own display runs at 60 Hz for apps: higher refresh rates and VRR exist
only for its HDMI inputs.

## Rules

| # | Rule | Applies |
|---|---|---|
| 1 | A static screen draws no frames. Nothing loops while nothing happens: `StillBackground` draws once, a circle runs its pulse only while it shows one. | everywhere |
| 2 | Decorative loops (the focused cover's pulse, bobbing chevrons, the stream menu's breathing ring, the PC dot) follow `LocalAmbientMotion`: off with the Animations setting and on a TV. Transitions, animated artwork and the Play pill's sweep are not affected. | TV |
| 3 | No blur at all: `backdropBlur` and `glass` draw `tvPlate` (the tint laid over the theme's background color, 60–92 %), the context menu's `menuGlass` a 94 % tint. The PC loader covers the screen with a solid near-black. No `hazeSource` records anything, covers have no blur under their badges. | TV |
| 4 | No full-screen offscreen layer or blurred shadow: the library row has no edge fade (`anchorRowFade`); `TvLook.on` turns off every `setShadowLayer` glow and box shadow (`drawBoxShadow`, focus glows, row plates); game info has no page mask, no `dropShadow`, no glow blur, no deep blur layer and no scroll depth in its backdrop. | TV |
| 5 | Every full-screen pass counts. Full-screen gradients (the game background's fades, the vignette, the still base, game info's shades) are drawn once into a quarter-size bitmap and scaled up (`smallBaked`): Mali paid for each gradient shader per pixel on every frame. Under a still game background the fade and the vignette share one bitmap and the still base is left out. The PC loader draws no rings, flash or gradient. The Play pill keeps its sweep, without its blurred halo. | TV |
| 6 | The game background does not tilt and switches without a cross-fade (140 ms after the focus, as everywhere), only once its blurred picture is ready, so the theme color never shows between two games. Its blur is fixed at `TV_HERO_BLUR` (10 px; no Blur row). The backdrop is not put into an offscreen layer: measured, it saved nothing. | TV |
| 7 | Artwork is decoded, blurred and analysed on `ArtDecode.dispatcher` (half the cores, background priority); the focused game's background on `ArtDecode.hero` (one thread, normal priority), so it does not queue behind the covers. While the new picture decodes, the previous background stays. | everywhere |
| 8 | No battery indicator where the battery broadcast says there is no battery (`EXTRA_PRESENT` false). | everywhere |
| 9 | The intro is its end state faded in from black, without the film, its sound and the shockwave; it stands on the still background. A game's launch shows the calm scene of reduced motion in place of the hyperspace tunnel. | TV |
| 10 | The upscaler (SGSR) and frame generation are hidden in Settings, per-game settings and the stream menu. | TV |

## Measuring

- **Build**: `tools/perf/install-bench.sh <serial> [abi]` builds the `bench` build (release speed: R8, not debuggable;
  profileable), signs it with the local debug key and installs it over the debug app, which keeps its pairings and settings.
  The debug build is interpreted and several times slower; never judge frame times on it. `-Pdelos.readableProfile` as the third
  argument keeps names and turns R8 optimisation off, for attributing a simpleperf profile (slower than release).
- **Frames**: `adb shell dumpsys gfxinfo <package> framestats` after a scripted scenario. Report the frame interval
  (`IntendedVsync` to the next frame's; 16.7 ms is 60 fps) and the phases: composition (`AnimationStart` to
  `PerformTraversalsStart`), recording (`DrawStart` to `SyncQueued`), command issue and GPU completion (`SwapBuffers` to
  `GpuCompleted`).
- **Profile**: simpleperf `app_profiler.py -p <package> -r "-e cpu-clock -f 2000 -g --duration 8"`, then
  `report_sample.py` and an inclusive count per method for the main thread and the background threads.
- **Compiled state**: a sideloaded APK runs `verify` (interpreted and JIT) until background dexopt; measure both
  (`adb shell cmd package compile -m speed-profile -f <package>`).
- **Input**: drive scenarios with key events only. A tap switches the shell to pointer input, after which D-pad keys move nothing
  (game info did not scroll). Close the TV's own screensaver with Back before a run.

## Measured

TCL Smart TV Pro, library with SteamGridDB artwork, eight focus moves to the right 0.45 s apart, bench build, frame interval p50:

| State | Interval | GPU after swap |
|---|---|---|
| 1.5.0 release (gfxinfo) | about 350 ms | - |
| glass blur under every pill | 50 ms | 70 ms |
| no glass blur, no edge fade, no cover glass | 50 ms | 70 ms |
| no game background | 16.7 ms | 34 ms |
| game background changes only on a rested focus | **16.7 ms** | 20 ms |

The cost left at 50 ms was the game background's 900 ms cross-fade: with moves 0.45 s apart it never ended, and two full-screen
pictures were blended on every frame. The game background now switches without one.

Every screen after rules 3–7, the same scenario (interval p50 / p90, GPU p50):

| Screen | Before | After |
|---|---|---|
| a PC's library loading | 50 / 67 ms, GPU 74 | **16.7** / 33 ms, GPU 15 |
| library moves | 50 / 67 ms, GPU 70 | **16.7 / 16.7** ms, GPU 23 |
| opening game info | 100 ms, GPU 177 | **16.7** / 33 ms, GPU 22 |
| scrolling game info | 67 / 83 ms, GPU 113 | **16.7** / 33 ms, GPU 21 |
| context menu | 50 / 83 ms, GPU 83 | **16.7** / 33 ms, GPU 28 |
| side menu | 50 / 83 ms, GPU 83 | **16.7** / 33 ms, GPU 26 |

The baked gradients alone took the library's GPU time from 70 ms to 32 ms; leaving out the still base and merging the vignette
into the fade took the remaining screens from 33 ms to 16.7 ms.

The installed public build ran `verify` (not compiled); compiling it (`speed-profile`) halved composition and recording but did not
change the frame interval, which the GPU set. A baseline profile was therefore not added.

## Unverified

- The floor of the class (Mali-G31 MP2, PowerVR GE9215): not measured.
- The intro, the launch, settings and the stream menu: not measured on a TV.
