# Build and Release Guide

## Prerequisites

- JDK: Temurin / OpenJDK 17
- Android SDK: Platform 36 (`platforms;android-36`) and Build Tools `36.0.0`
- Gradle: committed Gradle 8.13 Wrapper (`./gradlew`)

## Local commands

```bash
chmod +x ./gradlew
./gradlew --no-daemon testDebugUnitTest
./gradlew --no-daemon lintDebug
./gradlew --no-daemon assembleDebug assembleRelease bundleRelease
```

Full CI-equivalent command:

```bash
./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
```

Run from the repository root. Do not substitute a globally installed Gradle version.

## Release signing and Android installation

Android package updates require the same signing identity as the installed package.

1. **Production release signing:** supply `SIGNING_KEYSTORE_PATH`, `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and `SIGNING_KEY_PASSWORD` through a secure local environment or GitHub Actions secrets.
2. **Temporary CI test signing:** when production signing secrets are absent, `.github/workflows/android.yml` generates a temporary PKCS12 certificate under `$RUNNER_TEMP/temp-release-test.p12`. The workflow verifies packaged APKs with `apksigner verify`.
3. **Local debug-signing fallback:** when release environment values are absent, `app/build.gradle.kts` uses the Android debug signing config unless `-PRELEASE_UNSIGNED=true` is passed.

Temporary certificates are for pre-release testing only. They are not production release credentials and do not provide a stable upgrade identity between CI runs. To install a test APK signed by a different key, uninstall the previously installed test build first. Never commit `.jks`, `.keystore`, or `.p12` files.

## GitHub Actions

The Android workflow runs:
- `testDebugUnitTest`
- `lintDebug`
- `assembleDebug`
- `assembleRelease`
- `bundleRelease`
- APK signature verification with `apksigner`
- Artifact upload for APKs, AAB, lint report, and JVM test XML

A requested task is not proof it completed. Gradle can stop at a failed prerequisite. Read the actual task execution list and first failure. Artifact upload may run with `if: always()`; it can succeed while no APK/AAB exists.

## CI investigation — 2026-11-29

The first compile blocker was the out-of-range Kotlin `Long` literal in `TileableNoise.hash01()`. It was corrected to `HASH_COORDINATE_MULTIPLIER = -7046029254386353131L`. The subsequent CI run on 2026-11-28 passed the then-current 15-test suite.

A later feature-upgrade run on 2026-11-29 compiled both debug and release Kotlin sources and started lint analysis, but failed `:app:testDebugUnitTest`: 19 tests ran and `test05_seamBlendingLevels0To5ReduceBoundaryDiscontinuity` failed at `SeamlessStudioTestSuite.kt:147`. The new Level 5 relaxation pass was breaking the opposite-edge equality produced by multiscale cross-fading. The source fix re-enforces pairwise periodic boundary equality after every relaxation iteration while preserving each pair's average. A new Level 5 regression test checks both horizontal and vertical edges.

**Verified status (2026-11-29):** Android CI run #12 passed on commit `0fd4a10ecfc6b7c1803454ecabc897b988f5811b`. The 20-test JVM suite, `lintDebug`, debug APK, release APK, release AAB, both APK signature checks, and artifact upload all completed successfully. Artifact: [run #12](https://github.com/dvs-studio/seamless-cam/actions/runs/46263774930), ID `15310509494`, eight files, 48,622,813 bytes. The run used temporary test signing, not a production signing identity. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).

## Toolchain policy

The latest run's Gradle 8.13 out-of-date/deprecation notice was informational and did not cause the failure. Do not upgrade Gradle, AGP, Kotlin, Java, SDK, or dependencies to address a unit-test assertion. Consider toolchain upgrades separately, with compatibility evidence and their own CI validation.


## Regression tests for image/PBR recovery

Add pure JVM tests to the existing \`testDebugUnitTest\` task for:
- Non-square texture allocation/UV scale math and 3×3 atlas generation.
- Periodic edge values and edge gradients for all five PBR maps.
- Deterministic PBR generation from one canonical source revision.
- Pause zoom/repetition coverage for gesture and button paths, portrait and landscape.
- Stale source/import/crop/PBR request rejection.
- Cancellation that never returns partial pixels as a completed image.
- WIP manifest/atomic persistence logic wherever it can remain pure JVM.

Photo Picker/SAF decoder behavior (including `*/*` extensionless/wrong-MIME platform codec coverage) and actual GLSurfaceView lifecycle/context loss need emulator/device verification. The current workflow does not run connectedAndroidTest, so do not claim those are covered by JVM CI. Meanwhile pure-JVM unit tests (`test01`–`test34`, including `test34_unrestrictedFormatInspectionIgnoresExtensionAndWrongMime`) cover processing, transforms, container magic-byte inspection, QA metrics, GL layout math, and WIP persistence.

Preserve the existing workflow, minSdk 24, SDK 36, JDK17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10 and GLES2. Do not introduce a new image codec dependency without separate API compatibility, licence, APK-size and release-package review. Full user-decision history is in [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).



## Latest Kotlin compile blocker — 2026-12-01

Android CI runs [#56](https://github.com/dvs-studio/seamless-cam/actions/runs/46629350662) and [#57](https://github.com/dvs-studio/seamless-cam/actions/runs/46632667537) both fail in `:app:compileDebugKotlin` and `:app:compileReleaseKotlin` at `MainActivity.kt:425:1`: `Syntax error: Expecting a top level declaration.`

The cause is a redundant closing brace in `TopWorkspaceBar()`, immediately after the screen-rotation `IconButton`. It prematurely closes the inner toolbar `Row` before the Appearance and About buttons. Remove that one brace and keep both buttons inside the same row. The diagnostic at line 425 is downstream; do not remove the reported final brace blindly.

The extra brace entered with commit [`5bab7b9`](https://github.com/dvs-studio/seamless-cam/commit/5bab7b9cbf04c1e8c3ea09dbad1e48f5788ce9f9). JDK/SDK/Gradle setup and temporary signing succeed, so do not change toolchain versions or signing to fix this Kotlin syntax error. Gradle cache reservation warnings are secondary. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for run IDs, full diagnosis and verification sequence.

**Documentation status:** diagnosis recorded; source correction still required; no passing CI run for the current failing head is claimed.
