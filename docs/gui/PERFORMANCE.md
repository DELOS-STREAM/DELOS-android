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
| 2 | Decorative loops (the focused cover's pulse, bobbing chevrons, the play sweep, the stream menu's breathing ring, the PC dot) follow `LocalAmbientMotion`: off with the Animations setting and on a TV. Transitions and animated artwork are not affected. | TV |
| 3 | No blur at all: `backdropBlur`, `glass` and the context menu's `menuGlass` draw a dense plate (the tint 35 points denser, 60–92 %; the context menu 94 %), no `hazeSource` records anything, covers have no blur under their badges. What lies behind a menu or a loader stays put under the plate. | TV |
| 4 | No full-screen offscreen layer or big blurred shadow redrawn during motion: the library row has no edge fade (`anchorRowFade`); game info has no page mask, no `dropShadow` under its panels, flight card and dock, no glow blur and no scroll depth in its backdrop. | TV |
| 5 | The game background does not tilt and switches without a cross-fade (140 ms after the focus, as everywhere). Its blur is fixed at `TV_HERO_BLUR` (10 px; no Blur row): blurred it is one small cached bitmap, sharp it is a full-size draw. The backdrop is not put into an offscreen layer: measured, it saved nothing. | TV |
| 6 | Artwork is decoded, blurred and analysed on `ArtDecode.dispatcher`: half the cores at background priority. | everywhere |
| 7 | No battery indicator where the battery broadcast says there is no battery (`EXTRA_PRESENT` false). | everywhere |
| 8 | The intro is its end state faded in from black, without the film, its sound and the shockwave; it stands on the still background. A game's launch shows the calm scene of reduced motion in place of the hyperspace tunnel. | TV |
| 9 | The upscaler (SGSR) and frame generation are hidden in Settings, per-game settings and the stream menu. | TV |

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

Other screens before the game info and no-blur changes (interval p50 / p90): side menu 16.7 / 16.7 ms, context menu 16.7 / 33 ms,
a PC's library loading 33 ms, opening game info 50 / 67 ms, scrolling it 67 / 83 ms (GPU 97–120 ms).

The installed public build ran `verify` (not compiled); compiling it (`speed-profile`) halved composition and recording but did not
change the frame interval, which the GPU set. A baseline profile was therefore not added.

## Unverified

- The floor of the class (Mali-G31 MP2, PowerVR GE9215): not measured.
- Game info, a PC's library loading, the menus, the intro and the launch after the no-blur and game info changes: not yet measured
  on a TV. Settings and the stream menu: not measured.
