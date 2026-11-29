# Agent Instructions — Seamless Texture Studio

These rules apply to AI coding agents and automated contributors working in this repository.

## Required repository inspection

Before substantial work, read:
- `README.md`
- `ROADMAP.md`
- `DEVELOPMENT.md`
- `BUILD_AND_RELEASE.md`
- `ANDROID_COMPATIBILITY.md`
- `IMAGE_PROCESSING.md`
- `PBR_SYSTEM.md`
- `BUILD_DIAGNOSTICS.md`
- `CHANGELOG.md`

Then inspect the actual source, tests, Gradle configuration, version catalog, and Android workflow affected by the task. Documentation describes intent; source and completed test results establish actual behaviour.

## Architecture and project boundaries

- Native Android app: Kotlin, Jetpack Compose, CameraX, OpenGL ES 2.0.
- Minimum SDK API 24; compile/target SDK 36.
- Preserve the separation between Compose UI/state, pure JVM-testable processing core, Android bitmap bridge, CameraX integration, OpenGL renderers, project storage, and export.
- Keep the core pixel-processing package free of Android framework dependencies so it remains testable on the JVM.
- Preserve seamless periodicity, deterministic seed behaviour, image dimensions, PBR map semantics, capture/pause/inspection state transitions, project persistence, and export compatibility.
- Do not replace or redesign an existing algorithm just to make a test pass. Find the failing invariant and make the smallest correct source change.

## Android build contract

- Use the committed Gradle wrapper, not a locally installed Gradle.
- Current toolchain: JDK 17, Gradle wrapper 8.13, AGP 8.10.1, Kotlin 2.2.10, Android SDK 36, Build Tools 36.0.0.
- Canonical CI command:
  ```bash
  ./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
  ```
- Do not upgrade SDK, Gradle, AGP, Kotlin, or dependencies merely because Gradle prints a non-fatal deprecation/out-of-date notice. Require a concrete compatibility diagnostic before changing toolchain versions.
- Keep production signing credentials out of the repository. Temporary CI signing is for test distribution only and is not a production release identity.
- Treat debug-signed or ephemeral-signed release APKs as test builds. A package signed with a different key cannot be installed as an in-place upgrade over an app signed by another key; uninstall the old test app or use the original signing identity.

## Kotlin numeric-literal rule

Kotlin `Long` is signed 64-bit. The hash bit pattern `0x9E3779B97F4A7C15` must be represented as `-7046029254386353131L` (or `-0x61C8864680B583EBL`). Preserve that exact bit pattern in `TileableNoise.HASH_COORDINATE_MULTIPLIER`.

## CI failure investigation requirements

For each unsuccessful Android run:
1. Inspect the newest workflow run, exact commit SHA, job, all step conclusions, and complete job log.
2. Identify the first failing Gradle task and exact diagnostic. Do not confuse a source compilation error with a unit-test, lint, signing, packaging, or environment failure.
3. For unit-test failures, record the test class/method, source line, assertion, test count, and any useful XML/report details.
4. Read the failing implementation and the test's expected invariant. Reproduce the behaviour independently where useful, but clearly label any local simulation that is not an Android/Gradle test.
5. Implement the smallest correct source fix and add/extend a regression test for the invariant.
6. Update `BUILD_DIAGNOSTICS.md`, `BUILD_AND_RELEASE.md`, `DEVELOPMENT.md`, `ROADMAP.md`, `README.md`, and `CHANGELOG.md` as appropriate. Keep historical incidents rather than silently replacing them.
7. State which downstream tasks ran, were skipped, or were only partially analysed. Artifact upload success does not mean APK/AAB generation succeeded.
8. Verify a fresh GitHub Actions run through unit tests, lint, debug/release APK, release AAB, signing verification, and artifact upload before calling the issue resolved.

## Seam blending invariant

Every seam-blend level that claims periodic output must maintain matching opposite boundary samples after all post-processing. Iterative relaxation must not independently move the left/right or top/bottom edge pairs apart. Preserve the average colour when enforcing pair equality; do not simply overwrite one edge with the other.

The 2026-11-29 Level 5 regression and correction are documented in [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).

## Current verification status

**Verified green on 2026-11-29:** Android CI run #12 passed on commit `0fd4a10ecfc6b7c1803454ecabc897b988f5811b` with the 20-test suite. The workflow completed `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`, and `bundleRelease`; both debug and release APKs passed `apksigner verify`; the Android artifact upload succeeded (8 files, 48,622,813 bytes). See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).

Run #12 validates the Level 5 periodic-boundary correction and test20. It does not replace physical-device testing or provide a stable production signing identity. When making later source changes, run the full CI contract again; do not assume this historical green run verifies new commits.


## Mandatory handoff — current import, preview and PBR recovery task

Before touching branding, image import, Edit, pause/inspection, preview, PBR or project persistence, read \`docs/RECOVERY_AND_REPAIR_PLAN.md\` plus IMAGE_PROCESSING.md, PBR_SYSTEM.md, ANDROID_COMPATIBILITY.md, DEVELOPMENT.md and BUILD_AND_RELEASE.md.

Non-negotiable findings and constraints:
- The launcher currently uses a generic vector, not the user's supplied logo. Recover the exact artwork; do not invent a substitute.
- The live GLSL preview and full CPU SeamlessProcessor are not the same algorithm. The committed CPU result must drive final Edit preview, all five maps and PBR.
- Preserve the active imported source as WIP. The async procedural starter must never overwrite a real project.
- Support real phone-gallery formats through API-aware decoders and tested Photo Picker/SAF paths; don't overclaim formats.
- The current GL upload stretches non-square maps to 512×512; preserve aspect and periodic GLES2 wrap.
- Pause zoom-out must reveal more repetitions. Button and gesture paths must update tile coverage.
- PBR pre-tiling is a 3×3 QA/preview derivative, not the input to the five map generators.
- Preserve Level 5 edge-pair equality, deterministic seed, pure JVM core, minSdk 24, SDK 36, JDK17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10 and GLES2.
- Keep the current Android workflow; add pure JVM tests to its existing unit-test stage. Do not claim it runs device instrumentation tests.
