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
| 2 | Decorative loops (the focused cover's pulse, bobbing chevrons, the stream menu's breathing ring, the PC dot) follow `LocalAmbientMotion`: off with the Animations setting and on a TV. A TV also has no focus sweep over the focused cover. Transitions, animated artwork and the Play pill's sweep are not affected. | TV |
| 3 | No blur at all: `backdropBlur` and `glass` draw `tvPlate` (the tint laid over the theme's background color, 60–92 %), the context menu's `menuGlass` a 94 % tint. No `hazeSource` records anything, covers have no blur under their badges. | TV |
| 4 | No full-screen offscreen layer redrawn during motion and no blurred shadow: the library row has no edge fade (`anchorRowFade`); `TvLook.on` turns off every `setShadowLayer` glow and box shadow (`drawBoxShadow`, focus glows, row plates); game info has no page mask, no `dropShadow`, no glow blur, no deep blur layer and no scroll depth in its backdrop. | TV |
| 5 | Every full-screen pass counts. Full-screen gradients are drawn once and reused: the still base and game info's shades from a quarter-size bitmap (`smallBaked`), and under a game background the fade, the still Contour lines (palette colors) and the vignette from one offscreen layer (`TvHeroOverlay`); the background kind itself is left out there. The shell's backdrop records into an offscreen texture (`backdropMirrorSource`), redrawn only when it changes, and game info does not draw its copy a second time. | TV |
| 6 | The look is fixed except the palette (Settings shows no Background, Blur or Opacity rows): the background is one still frame of Contour (`STILL_BACKGROUND_T`), no frame loop; the game background's blur is `TV_HERO_BLUR` (10 px) and its opacity the default. It does not tilt and switches without a cross-fade 140 ms after the focus, only once its blurred picture is ready; that blur runs during the 140 ms, and the neighbours' pictures are decoded and blurred ahead. | TV |
| 7 | Artwork is decoded, blurred and analysed on `ArtDecode.dispatcher` (half the cores, background priority); the focused game's background on `ArtDecode.hero` (one thread, normal priority), so it does not queue behind the covers. While the new picture decodes, the previous background stays. | everywhere |
| 8 | A focus move recomposes only the two covers whose focus changed (each reads the focused index through `derivedStateOf`); the library's info block follows one frame later. | everywhere |
| 9 | No battery indicator where the battery broadcast says there is no battery (`EXTRA_PRESENT` false). | everywhere |
| 10 | One loader (`TvLoader`, prototype A): a PC's library loading, a wake and a game's launch show a solid darker shade of the palette's background, a 220 px circle with the PC, console or game glyph and one accent arc orbiting inside it, and the title, status and stream parameters. The intro is its end state faded in from black. | TV |
| 11 | The upscaler (SGSR) and frame generation are hidden in Settings, per-game settings and the stream menu. | TV |
| 12 | Every key press reports a late frame to an ADPF hint session for the main and render threads (`InputBoost`), and each frame reports its CPU time; it asks for higher clocks before a move's first frame. | everywhere (Android 12+) |
| 13 | Artwork is still: SteamGridDB is asked for static covers, wide covers and backgrounds only (the artwork screen has no Animated filter), and an animated image chosen before shows its first frame (`ArtFilterRules.hasType`, `ArtworkStore.animatedFile`). | TV |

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
- **On screen**: debug and bench builds show `GUI <frames> fps · worst <ms> · late <n>` in the top-left corner (`FpsMeter`): the
  frames the window drew in the last second, the longest interval between two of them while it was drawing, and the late ones. A
  still screen draws nothing and shows 0–2 fps.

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

Every screen after rules 3–8 and 12, the same scenario (interval p50 / p90, frames slower than 16.7 ms, GPU p50):

| Screen | Before | After |
|---|---|---|
| a PC's library loading | 50 / 67 ms, GPU 74 | **16.7 / 16.7** ms, 9 of 120, GPU 15 |
| library moves | 50 / 67 ms, GPU 70 | **16.7 / 16.7** ms, 7 of 120, GPU 18 |
| opening game info | 100 ms, GPU 177 | **16.7 / 16.7** ms, 2 of 89, GPU 13 |
| scrolling game info | 67 / 83 ms, GPU 113 | **16.7** / 33 ms, 16 of 120, GPU 16 |
| context menu, moving | 50 / 83 ms, GPU 83 | **16.7 / 16.7** ms, 9 of 109, GPU 22 |
| side menu, opening | 50 / 83 ms, GPU 83 | **16.7 / 16.7** ms, 4 of 48, GPU 20 |

The baked gradients took the library's GPU time from 70 ms to 32 ms, the backdrop texture from 21 ms to 9 ms; game info without
its second copy of the backdrop from 20.5 ms to 16.3 ms. A move's first frame still composes for about 25 ms (the info block, two
covers); the ADPF hint did not shorten it measurably.

The installed public build ran `verify` (not compiled); compiling it (`speed-profile`) halved composition and recording but did not
change the frame interval, which the GPU set. A baseline profile was therefore not added.

## Unverified

- The floor of the class (Mali-G31 MP2, PowerVR GE9215): not measured.
- A game's launch and the stream menu: not measured on a TV. The intro (its fade from black) ran at 16.7 ms p50 with 7 of 60 frames
  late.
