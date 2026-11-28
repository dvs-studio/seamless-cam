# Build and Release Guide

## Prerequisites

- **JDK**: Temurin / OpenJDK 17
- **Android SDK**: Platform 36 (`platforms;android-36`) and Build Tools `36.0.0`
- **Gradle**: Included via Gradle 8.13 Wrapper (`./gradlew`)

## Local Commands

```bash
chmod +x ./gradlew

# Run JVM unit tests (15 automated QA scenarios)
./gradlew --no-daemon testDebugUnitTest

# Run Android Lint
./gradlew --no-daemon lintDebug

# Build Debug APK, Release APK, and Release AAB
./gradlew --no-daemon assembleDebug assembleRelease bundleRelease
```

## Optional Release Signing

Release artifacts build unsigned by default when signing credentials are not set. To sign release builds in CI or locally, export:

- `SIGNING_KEYSTORE_PATH`
- `SIGNING_KEYSTORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

Never commit `.jks` or `.keystore` files into the repository.

## GitHub Actions CI

`.github/workflows/android.yml` automatically requests `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`, and `bundleRelease` on pushes/PRs to `main`/`master` and manual `workflow_dispatch`. The workflow uploads APKs, AAB, lint HTML, and test XML results as downloadable build artifacts when those files exist.

A requested Gradle task is not proof that it ran successfully. Gradle may stop at a failed prerequisite (for example, Kotlin compilation) before test, lint, or packaging tasks finish. Always inspect the task list and failure diagnostic in the job log before reporting the build as successful.

## Current CI Blocker — 2026-11-28

The first recorded workflow run, [Android CI run #1](https://github.com/dvs-studio/seamless-cam/actions/runs/46166248665), completed Java setup, Android SDK setup, Gradle setup, and environment verification. It failed at `:app:compileDebugKotlin` with:

```text
TileableNoise.kt:64:40 Value out of range.
```

The cause is the signed Kotlin `Long` literal `0x9E3779B97F4A7C15L` in `TileableNoise.hash01()`. Its positive value exceeds `Long.MAX_VALUE`. Replace that x-coordinate multiplier with the same signed representation already used by the y-coordinate multiplier:

```kotlin
var h = seed xor
    (x.toLong() * -0x61C8864680B583EBL) xor
    (y.toLong() * -0x61C8864680B583EBL)
```

This retains the intended 64-bit hash bit pattern. Do not respond to this particular diagnostic by upgrading the Android SDK, Gradle, Kotlin, or Java; the evidence points to a source literal, not a toolchain setup failure.

The failed compilation prevented the workflow from completing the downstream unit-test, lint, APK, and AAB tasks. Artifact upload still ran because it is configured with `if: always()`, but the log warned that no matching APK/AAB/report files existed. This is a consequence of the early build failure.

**Important:** this is a proposed correction recorded for the next source edit, not a claim that the source or CI has already been fixed. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for the run/job identifiers, full explanation, alternative named-constant correction, and verification checklist.

## Full CI Command

After applying a source fix, run the same complete command as the workflow:

```bash
./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
```

Confirm each task and inspect the output folders before treating the release as ready.
