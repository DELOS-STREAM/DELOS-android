# DELOS Pearl

## Purpose

DELOS Pearl is the upscaler (`list_sgsr_quality=pearl`, issue #116), built on igv's pretrained FSRCNNX network. It
upscales the stream picture's luma with a small convolutional network and keeps the colour of a bilinear upscale. The
owner chose FSRCNNX over SGSR on 2026-12-06 after the offline comparison below, and the same day made it the one
upscaler under this name: the SGSR 1 and SGSR2-DV modes were removed, Sharpen only stays.

## Behavior

1. The feature is named **DELOS Pearl** everywhere (Settings row, stream menu page, statistics "Pearl"; the stream menu tile says "Upscaler", like Tide's tile),
   with "Upscaler" as the subtitle under the name like DELOS Tide's "Frame Generation"; settings search still finds
   it by "upscaler". Its Mode row offers **Pearl** and Sharpen only, with the Enabled switch, Sharpness and
   supersampling. A stored value of the removed SGSR modes reads as Pearl.
2. MediaCodec streams run it (`binding/video/Pearl.java`). PyroWave streams have no Vulkan version yet and upscale
   with their SGSR 1 (Normal) pass while Pearl is chosen.
3. Pearl sharpens on its own (owner, 2026-12-06): the combine pass runs the presentation's bounded cross filter at a
   fixed 50 % on the network's luma (`Pearl.OWN_SHARPNESS`); no setting changes it. The Sharpness setting (default 0)
   is extra sharpening on top; in Sharpen only it adds to that mode's own 50 % (`effectiveSharpness`:
   50 + setting / 2). Without the upscaler (frame generation's pass-through) nothing is sharpened.
4. The help texts say what it is built on: FSRCNNX, an open neural upscaler by igv.
5. The network is the unchanged `FSRCNNX_x2_8-0-4-1.glsl` of release 1.1 (LGPL-3.0), bundled in
   `app/src/main/assets/fsrcnnx/`. The licence text is `assets/licenses/FSRCNNX-LGPL-3.0.txt`.

## Pipeline

| Stage | Size | What it does |
|---|---|---|
| Luma | stream | BT.709 luma of the resolved picture into an R16F texture |
| Network passes | stream | Every pass of the mpv file, turned into a GLES fragment shader at start: bias plus the weighted `textureOffset` taps (the edge clamp is the texture's), then PReLU where the file has one, in half precision. The two 4-channel passes of each 8-channel layer read the same textures and are drawn as one with two outputs. Nine RGBA16F textures hold the feature maps; the last pass holds the four 2× sub-pixels of each stream pixel |
| Combine | upscaler's internal size | The target pixel's luma, bilinear over the 2× grid of the sub-pixels; the colour from a bilinear read of the stream picture, plus the luma difference. Replaces the file's own aggregation pass, so one pass serves any output size |
| Presentation | display | The supersampling present pass with the sharpness slider, as for SGSR 1 |

## Evidence (2026-12-06): offline comparison

Script: `build/sr-bench/bench.py` (local, not in git). 30 Steam store screenshots of 5 games not used for anything else
(Alan Wake 2, Returnal, Cuphead, Ratchet & Clank: Rift Apart, Lies of P), degraded like a stream: area downscale,
libx265 CRF 23, 4:2:0, decoded. Metrics on BT.709 luma against the 1080p original. SGSR 1 and SGSR 2 are line-by-line
ports of `assets/sgsr/sgsr1.frag` and of `sgsr2_video.frag`'s reconstruction (motionless, converged history: on a still
picture with zero jitter the history adds no samples). XLSR is Qualcomm AI Hub's pretrained 4× RGB model (BSD-3), area
downscaled to 1080p.

| Method | 720p → 1080p PSNR (dB) | SSIM | 540p → 1080p PSNR (dB) | SSIM |
|---|---|---|---|---|
| Bilinear | 34.22 | 0.9204 | 32.66 | 0.9001 |
| SGSR 1 | 34.63 | 0.9252 | 33.08 | 0.9052 |
| SGSR 2 (spatial) | 34.84 | 0.9257 | 33.29 | 0.9053 |
| Lanczos 3 | 35.22 | 0.9278 | 33.66 | 0.9085 |
| Lanczos 3 + CAS | 35.29 | 0.9266 | 33.67 | 0.9074 |
| XLSR | 35.42 | 0.9289 | 33.91 | 0.9098 |
| **FSRCNNX** | **35.80** | **0.9317** | **34.04** | **0.9126** |

XLSR was not taken: it is second and about ten times the work per stream pixel (a 4× RGB network).

## Evidence (2026-12-06): the Odin

`PearlGpuInstrumentation` (debug build, headless:
`adb shell am instrument -w io.github.meitoncz.delos.debug/com.limelight.binding.video.PearlGpuInstrumentation`), Adreno
740, 60 frames after 10 warm-up, `glFinish` after each frame (wall time, so slightly above the GPU time):

| Stream → target | Median (ms) | p95 (ms) |
|---|---|---|
| 960×540 → 1920×1080 | 4.29 | 5.04 |
| 1280×720 → 1920×1080 | 6.84 | 7.46 |
| 1280×720 → 2560×1440 | 7.32 | 7.79 |
| 1920×1080 → 2560×1440 | 11.94 | 13.79 |

The first port (full precision, clamped `texelFetch`, one draw per pass) took 6.87 / 9.37 / 9.47 / 16.03 ms.

The device's output matches the reference: with `-e image <name>.png` the instrumentation upscales a picture from the
app's external files folder. Three of the 540p stream-degraded evaluation pictures, luma PSNR against the 1080p original:

| Picture | Odin (dB) | Reference port (dB) | Bilinear (dB) | Odin against the reference (dB) |
|---|---|---|---|---|
| alanwake2_0 | 39.63 | 39.66 | 38.85 | 61.8 |
| cuphead_1 | 36.02 | 36.04 | 35.11 | 60.0 |
| returnal_2 | 27.60 | 27.60 | 26.73 | 59.9 |

## Not verified

- A stream on the Odin (picture, frame pacing at 120 FPS, where a 720p stream's Pearl takes most of the 8.3 ms frame).
- HDR: the network sees PQ-encoded luma; trained on SDR pictures.
- Comparison on moving game video (the table is still pictures).
