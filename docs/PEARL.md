# DELOS Pearl

## Purpose

DELOS Pearl is the upscaler (`list_sgsr_quality=pearl`, issue #116): DELOS's own edge-adaptive upscaler for stream
video. It enlarges the picture with sharp edges, removes the decoder's 8 px block grid first and leaves compression
noise in flat areas unsharpened. The owner made it the one upscaler under this name on 2026-12-06 (the SGSR 1 and
SGSR2-DV modes were removed, Sharpen only stays) and on 2026-12-11, after the MetalFX study below, chose this design
over the FSRCNNX network Pearl ran from 2026-12-06 (never released).

## Behavior

1. The feature is named **DELOS Pearl** everywhere (Settings row, stream menu page, statistics "Pearl"; the stream menu tile says "Upscaler", like Tide's tile),
   with "Upscaler" as the subtitle under the name like DELOS Tide's "Frame Generation"; settings search still finds
   it by "upscaler". Its Mode row offers **Pearl** and Sharpen only, with the Enabled switch, Sharpness and
   supersampling. A stored value of the removed SGSR modes reads as Pearl.
2. MediaCodec streams run it (`binding/video/Pearl.java`). PyroWave streams have no Vulkan version yet and upscale
   with their SGSR 1 (Normal) pass while Pearl is chosen.
3. Pearl always sharpens on its own (owner, 2026-12-06): a limited sharpen behind a noise gate, no setting changes it.
   The Sharpness setting (default 0) is a gated extra sharpening on top, mapped linearly (see
   [Sharpness](#sharpness)); in Sharpen only it adds to that mode's own 50 % (`effectiveSharpness`: 50 + setting / 2).
   Without the upscaler (frame generation's pass-through) nothing is sharpened.
4. The help texts describe it in plain words: sharp upscaling that hides compression blocks.
5. The code is DELOS's own. The design follows the published idea of AMD FidelityFX Super Resolution 1 (an
   edge-adaptive 12-tap upscale, then a limited contrast-adaptive sharpen), which the study measured to be what MetalFX
   Spatial runs; no third-party code or licence is involved.

## Pipeline

Three passes after the stream copy, each the GLSL twin of a step of `PearlFilter` (the CPU reference that documents the
constants; `PearlFilterTest` checks the shaders carry the same ones). All values stay in the stream's encoding (SDR gamma,
or HDR PQ/HLG code values), per colour channel.

| Pass | Size | What it does |
|---|---|---|
| Stream copy | stream | The decoder's picture resolved to a 2D texture (RGBA8; RGBA16F for ten-bit video), drawn upright: with the usual flipped SurfaceTexture transform the picture's top row is the texture's last row (`transform[5] < 0`), which the deblocking needs to find the grid |
| Deblock (`delos/pearl_deblock.frag`) | stream | At every 8 px block border (columns, then rows, counted from the picture's left and top) where the BT.709 luma step is below 0.06 and both sides are flat (below 0.012 to the next pixel), the two border pixels move towards each other by the H.264 in-loop filter's estimate, (4 (q0 − p0) + (p1 − q1)) / 8, at most 0.03. Luma decides, R, G and B move. Real edges, texture and steps off the grid stay |
| Upscale (`delos/pearl_upscale.frag`) | upscaler's internal size | Twelve source pixels around the target position's 2×2 quad. The gradient of a 0.5 R + G + 0.5 B luma, weighted bilinearly over the quad, gives the edge's direction; how steadily each quad pixel's neighbours step gives how much of an edge it is. The Lanczos-2-like kernel (two polynomial factors) narrows across the edge and lengthens along it as that grows, its negative lobe deepening; the result is clamped to the quad's range so this pass never rings. Into an RGBA8 texture for SDR (RGBA16F for ten-bit video) |
| Sharpen (`delos/pearl_sharpen.frag`) | upscaler's internal size | The limited sharpen on the five-pixel cross: the strongest negative lobe that keeps every channel inside 0..1, at most 0.1875, then 0.2 stops weaker (one lobe for all channels). Faded in by the noise gate: smoothstep from 1/255 to 6/255 of the cross's BT.709 luma range, so flat-area noise, banding steps and mosquito are not sharpened. With a Sharpness above 0, Sharpen only's contrast-adaptive sharpen of that result behind the same gate |
| Presentation (`delos/supersample_present.frag`) | display | Bilinear resample of Pearl's picture (the downscale with supersampling); no sharpening of its own |

The output sizes and supersampling are the DELOS output's (`DelosOutputDimensions`). The stage's GPU time, read from
its frame fences, includes Pearl's passes: it is the statistics' "Upscaling" row and the overload detector's input.

### Sharpness

| Setting | Extra sharpening (`PearlFilter.extraStrength`) | Look in the study |
|---|---|---|
| 0 (default) | none | C2: deblocking + gated limited sharpen |
| 50 | Sharpen only's filter at 25 % (peak lobe 0.1) behind the gate | between |
| 100 | Sharpen only's filter at 50 % (peak lobe 0.141) behind the gate | C5: the iPad's MetalFX + 50 % look without its artefact gain |

The extra strength is 0.5 × setting / 100, linear in the filter's own strength (whose peak lobe is 0.2 × √strength,
`SharpenOnly.peak`).

### HDR

Ten-bit streams run the same passes on the PQ (or HLG) code values in RGBA16F textures, as the stream copy holds them;
the thresholds (0.06 and 0.012 for the deblocking, 1/255 to 6/255 for the gate) are code-value steps there too. The study
measured C2 on a real HDR capture in PQ values (GTA 6, 11 Mbps): blockiness 0.093 against MetalFX's 0.414 and
flat-area frame change 0.19 against 0.37.

## Evidence (2026-12-11): the MetalFX study

Local research on the Mac (`build/sr-bench/out/metalfx.md` and `build/sr-bench/metalfx/`, not in git): MetalFX Spatial
is FSR 1's two passes at sharpness 0.2 stops; a port reproduces it at 52.5–54 dB. On stream frames (Mac HEVC encoder,
real-time CBR, no B-frames) it passes on more compression error than the FSRCNNX Pearl; the deblocking and the noise
gate remove that. Artefact measures are RMS of method(decoded) − method(uncompressed) in 1/255; block is the error's step
across the 8 px grid minus elsewhere (0 = no grid).

Returnal, 1080p at 10 Mbps → 2880×1620:

| Method | PSNR-Y | LPIPS | Acutance | Flat noise | Edge ring | Block | Flicker |
|---|---|---|---|---|---|---|---|
| Pearl with FSRCNNX (2026-12-06) | 38.34 | 0.1528 | 0.92 | 1.29 | 3.79 | 0.145 | 3.58 |
| MetalFX | 38.07 | 0.1368 | 0.97 | 1.67 | 4.72 | 0.309 | 4.31 |
| MetalFX + DELOS CAS 50 % (the iPad) | 37.80 | 0.1234 | 1.13 | 2.54 | 7.07 | 0.476 | 6.30 |
| **C2: Pearl at Sharpness 0** | **38.15** | 0.1500 | 0.96 | **1.29** | 4.51 | **−0.058** | **3.90** |
| C5: Pearl at Sharpness 100 | 38.02 | 0.1430 | 1.12 | 1.35 | 6.58 | −0.011 | 5.28 |

Returnal, 720p at 5 Mbps → 1080p:

| Method | PSNR-Y | LPIPS | Acutance | Flat noise | Edge ring | Block | Flicker |
|---|---|---|---|---|---|---|---|
| Pearl with FSRCNNX (2026-12-06) | 36.83 | 0.2280 | 0.75 | 1.23 | 3.42 | 0.352 | 3.63 |
| MetalFX | 35.70 | 0.1992 | 0.78 | 1.59 | 4.30 | 0.494 | 4.29 |
| **C2: Pearl at Sharpness 0** | **35.81** | 0.2218 | 0.77 | **1.22** | 4.06 | **0.003** | **3.89** |
| C5: Pearl at Sharpness 100 | 35.25 | 0.1986 | 0.92 | 1.26 | 5.93 | 0.014 | 5.36 |

Cost on the Mac (M6, unoptimised Metal port of the two FSR 1 passes): 0.32 ms at 1080p output, 0.80 ms at 1620p. The
FSRCNNX Pearl measured 4.29 ms (540p → 1080p) and 6.84 ms (720p → 1080p) on the Odin.

### The port

- `PearlFilter` against the bench's torch FSR 1 port with exact reciprocals (`fsr1.py`, `APPROX = False`) plus its
  `deblock`, gate and `delos_cas` (`combo.py`): deblocking identical, upscale within 2.2e-4, sharpen within 3e-7 (float
  rounding), on a 64×64 random picture at 2× and 1.5×.
- The three shaders on the Mac's OpenGL 4.1 (`moderngl`, version line replaced) against `PearlFilter`: within 2.6e-5
  with float intermediates, both row orders, on a random picture and a 124×100 crop of a 720p 5 Mbps frame (where the
  deblocking changes 1246 pixels and the height is not a multiple of 8); 56–58 dB with the RGBA8 intermediate of the SDR
  path (its 8-bit rounding, as the study's measurements had).
- The study's C2/C5 rows used AMD's approximate reciprocals (`fsr1.APPROX = True`); Pearl divides exactly, which the
  study's fit put 2.6 dB further from MetalFX's own output (50.71 against 53.33 dB). The artefact rows were not
  re-measured with exact division.

## Device checks (debug build, headless)

- GPU time: `adb shell am instrument -w io.github.meitoncz.delos.debug/com.limelight.binding.video.PearlGpuInstrumentation`
  reports median and p95 wall time per frame (`glFinish` after each) for 540p → 1080p, 720p → 1080p, 720p → 1440p and
  1080p → 1440p, at Sharpness 0 and 100.
- Output: push 8-bit RGB PNGs to `/sdcard/Android/data/io.github.meitoncz.delos.debug/files/pearl/in/`, run
  `adb shell am instrument -w [-e size 1920x1080] [-e sharpness 0,100] io.github.meitoncz.delos.debug/com.limelight.binding.video.PearlDumpInstrumentation`
  and pull `files/pearl/out/<name>_s<sharpness>.png` (default: twice the picture's size, Sharpness 0 and 100). The
  bench's counterpart is `combo.delos(lr, H, W, cas=0.5 * sharpness / 100)` with `fsr1.APPROX = False` (its `q8` steps
  are the RGBA8 intermediate and output). The pictures are uploaded top row first, so the grid starts at the texture's
  first row there.

## History: the FSRCNNX Pearl (2026-12-06 to 2026-12-11)

Pearl first ran igv's pretrained FSRCNNX_x2_8-0-4-1 network on the luma. Offline on 30 held-out game screenshots
(stream-degraded with libx265 CRF 23) it had the best luma PSNR of the candidates then (720p → 1080p: FSRCNNX 35.80 dB,
XLSR 35.42, Lanczos 3 35.22, SGSR 2 34.84, SGSR 1 34.63, bilinear 34.22), at 4.3–11.9 ms per frame on the Odin. The
MetalFX study then showed it passing on compression artefacts that the deblocking and the noise gate remove, at a
fraction of the cost.

## Not verified

- Everything on a device: the Odin's output against the reference (`PearlDumpInstrumentation`), its GPU time
  (estimated 1–1.3 ms at 1080p output on the Adreno 740 [INFERENCE: the Mac port's time scaled by the Odin/Mac ratio of a
  sharpen pass]), a real stream's look and frame pacing.
- That every device's SurfaceTexture transform flips rows as the Odin's does; with an unflipped one the deblocking
  follows it (`transform[5]`), with a crop at the top the grid would be off [INFERENCE: decoders crop at the bottom].
- HDR on a device; the thresholds in PQ code values were measured only on the one GTA 6 capture.
- The owner's A/B of C2 and C5 against MetalFX + CAS on the iPad and the Odin with a ~20 Mbps stream.
