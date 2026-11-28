# Image Processing Engine

## 1. Non-Destructive Cropping (`CropEngine`)

Raw camera captures and imported gallery photos are preserved uncropped in memory or app-private storage. `CropSpec` stores `AspectRatioOption` (`1:1`, `3:2`, `2:3`, `5:4`, `4:5`, `16:9`, `9:16`), `zoom` (`1.0..8.0`), and normalized `panX`/`panY` (`-1.0..1.0`). Cropped sampling uses clamped bilinear interpolation.

## 2. Periodic Tileable Noise (`TileableNoise`)

Value noise and 3-octave FBM map `[0, 1) × [0, 1)` onto an integer lattice of size `period = max(2, round(noiseScale))`, wrapping lattice indices modulo `period` via `wrapIndex`. Quintic smoothstep interpolation guarantees `C2` continuity and exact mathematical periodicity across X=0/1 and Y=0/1.

## 3. Periodic Curl & Edge Deformation (`PeriodicDeformation`)

Deformation offsets `(du, dv)` combine integer-harmonic sine/cosine torus waves (scaled by `curlFrequency` and `curlIntensity`) with two independent periodic FBM channels (scaled by `noiseAmount` and `noiseScale`, seeded deterministically from `seed`). Coordinates wrap modulo `1.0` before periodic bilinear sampling.

## 4. Seam Blending Levels 0–5 (`SeamBlender`)

Both live GPU preview (`SeamlessPreviewRenderer`) and full-resolution CPU export (`SeamBlender`) implement progressive seam repair while keeping interior pixels intact:
- **Level 0**: No additional blending (pure periodic warp).
- **Level 1**: Narrow smoothstep edge bleed across horizontal and vertical wrap margins.
- **Level 2**: Stronger bidirectional cosine cross-fade controlled by `blendWidth` and `blendSoftness`.
- **Level 3**: Multiscale frequency decomposition separating low-frequency color drift (wide blend) from high-frequency surface detail (tight edge blend).
- **Level 4**: 3-band multiscale blend plus 6 passes of iterative Jacobi boundary-difference relaxation.
- **Level 5**: Maximum iterative seam repair (3-band multiscale blend + 14 passes of boundary relaxation clamped outside the seam zone).
