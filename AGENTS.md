# Agent Instructions

These instructions apply to AI coding agents and automated contributors working in this repository.

## Start with the repository, not assumptions

1. Read `README.md`, `ROADMAP.md`, `DEVELOPMENT.md`, `BUILD_AND_RELEASE.md`, `ANDROID_COMPATIBILITY.md`, `IMAGE_PROCESSING.md`, and `PBR_SYSTEM.md` before making architectural changes.
2. Inspect the actual source and build configuration related to the task. Documentation describes intent; source and test results establish current behavior.
3. Before diagnosing a build failure, inspect the current `.github/workflows/android.yml`, the latest workflow run, the failed job steps, and the complete relevant compiler excerpt. Do not rely only on the red/green status badge.
4. Keep the distinction clear between environment/setup failures, dependency-resolution failures, source compilation failures, test failures, lint failures, and packaging failures.

## Android build contract

- Use the Gradle wrapper committed in this repository; do not substitute a locally installed Gradle version.
- Current documented toolchain: JDK 17, Android compile/target SDK 36, Android Build Tools 36.0.0, Gradle wrapper 8.13, Android Gradle Plugin 8.10.1, and Kotlin 2.2.10.
- The canonical CI command is the command in `.github/workflows/android.yml`:
  
  ```bash
  ./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
  ```

- Do not claim that tests, lint, APK/AAB packaging, or artifact generation succeeded unless the corresponding task completed successfully in the logs.
- A failed prerequisite task can prevent dependent tasks from running. Read the task execution list, not just the final Gradle summary.
- After a source fix, run the relevant focused tests and then the full CI command. Verify the new GitHub Actions run, including produced artifact names and files.

## Kotlin numeric-literal safety

Kotlin `Long` literals are signed 64-bit values. A hexadecimal literal with an `L` suffix must fit the signed `Long` range unless the code deliberately uses a supported unsigned type. A bit pattern written as an unsigned-looking hexadecimal number may exceed `Long.MAX_VALUE` even when the intended operation is ordinary 64-bit hash arithmetic.

For the current `TileableNoise.kt` CI blocker, the bit pattern `0x9E3779B97F4A7C15` has the signed `Long` representation `-0x61C8864680B583EBL` (decimal `-7046029254386353131L`). Preserve that exact 64-bit pattern when correcting the x-coordinate multiplier. Do not switch the algorithm to a different multiplier merely to silence the compiler.

## Required handling of a build failure

- Record the workflow URL/run ID, commit SHA, failed job, failed Gradle task, source file/line, and exact compiler diagnostic in `BUILD_DIAGNOSTICS.md`.
- Explain the root cause and give a minimal, copyable code correction.
- State which later checks did not execute and whether artifact upload found any files.
- Update the relevant handover/build/roadmap documents so that they do not continue presenting a blocked build as verified.
- Keep the documentation honest: a proposed fix is not a verified fix. Mark the issue resolved only after a source change is built and the CI workflow passes.
- Do not change SDK, Gradle, Kotlin, or dependency versions in response to a source-level compiler diagnostic unless separate log evidence points to a toolchain incompatibility.

## Current build status

The latest inspected run is recorded in [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md). It reported a Kotlin out-of-range hexadecimal `Long` literal in `TileableNoise.hash01()`. The named-constant correction (`HASH_COORDINATE_MULTIPLIER = -7046029254386353131L`) has now been applied in `TileableNoise.kt`, and remains pending verification by the next Android CI run.
