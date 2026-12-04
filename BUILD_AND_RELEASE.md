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

## Android release signing

Android application signing uses a private keystore. It is not a software licence or a publicly trusted website certificate. Keep the private key out of Git source history.

### One-time setup

1. In **Repository Settings → Secrets and variables → Actions**, create one repository secret named `RELEASE_KEYSTORE_PASSWORD`. Use an exactly 8-character password as required by the current generator. This is a security compromise: anyone who obtains the encrypted keystore can attempt offline guessing, so a longer password is safer. Do not put it in workflow inputs, source files, commits or logs.
2. Open **Actions → Generate Android Signing Certificate and Release Build Workflow → Run workflow**.
3. Enter the certificate common name and organization. The workflow generates an RSA-3072 JKS keystore in a random hidden folder (for example `.szing-<random>`) and gives the keystore a random raw-looking `.bin` filename. A manifest records the true format, keystore filename, alias and SHA-256 certificate fingerprint.
4. The generator archives the complete `.szing-<random>` folder as a tar.gz file and uploads that archive as a 90-day Actions artifact. It does not commit the keystore or password.
5. The same run creates `.github/workflows/android-release-generated.yml`. This is a separate **manual-only** clone of Android CI, pinned to the certificate-generation run and artifact.
6. Open **Actions → Android Release Build (Generated) → Run workflow**. The generated workflow downloads and extracts the matching archive into the workspace, restores the original `.szing-<random>` hidden folder, and loads the keystore directly from that folder. It passes the keystore path, password and alias to Gradle; `app/build.gradle.kts` consumes those variables to sign the release APK/AAB. It then verifies the release APK certificate fingerprint.
7. Download and securely back up the generated artifact before its 90-day expiry. Keep the password in a separate secure password manager. The artifact is encrypted, but anyone who obtains it can attempt offline password guessing. An 8-character password is weaker than a longer passphrase; restrict access to the artifact and keep a secure offline backup.

### Restored Android CI and generated release workflow

- `.github/workflows/android.yml` has been restored to the original build pipeline: push, pull-request and manual triggers; JDK 17; Android SDK 36; Gradle setup; unit tests; lint; debug/release APK and release AAB builds; signature checks; artifacts and CI diagnostics. It continues to use a temporary CI-only key and does not depend on the production certificate.
- `.github/workflows/android-release-generated.yml` is created only after the certificate generator succeeds. It has only `workflow_dispatch`, downloads the artifact from that exact generator run, and performs the same Gradle build/test sequence with the generated production signing identity.
- In the generator form, `Delete this generator workflow after the manual-only Android release workflow has been created` defaults to false. Check it to have the generator delete its own workflow file after the generated build workflow has been committed. The reusable template remains at `docs/workflows/android-release-clone-template.yml`.
- A new generator run creates a new signing identity and updates the generated workflow to point at the new artifact. **Do not regenerate the key for an app that has already been distributed.** Reuse the original signing identity for compatible updates.
- The 90-day artifact is a transfer mechanism, not permanent storage. If it expires, the generated build workflow can no longer retrieve that artifact. Preserve an offline backup and do not assume re-running the generator recreates the same key.

### Reusing the workflow in another Android project

Copy:
- `.github/workflows/generate-android-signing-key.yml`
- `docs/workflows/android-release-clone-template.yml`
- The one-secret setup and operator instructions in this section.

Then update the package-specific Gradle tasks, output artifact paths, artifact labels and any project-specific build environment. Keep the generated workflow manual-only and preserve the keystore outside Git. The template is intentionally plain YAML so it can be copied and adapted without a third-party signing plugin.

## GitHub Actions

The Android workflow runs:
- `testDebugUnitTest`
- `lintDebug`
- `assembleDebug`
- `assembleRelease`
- `bundleRelease`
- APK signature verification (and production certificate fingerprint match when selected)
- Artifact upload for APKs, AAB, lint report, and JVM test XML

A requested task is not proof it completed. Gradle can stop at a failed prerequisite. Read the actual task execution list and first failure. Artifact upload may run with `if: always()`; it can succeed while no APK/AAB exists.

## CI investigation — 2026-11-29

The first compile blocker was the out-of-range Kotlin `Long` literal in `TileableNoise.hash01()`. It was corrected to `HASH_COORDINATE_MULTIPLIER = -7046029254386353131L`. The subsequent CI run on 2026-11-28 passed the then-current 15-test suite.

A later feature-upgrade run on 2026-11-29 compiled both debug and release Kotlin sources and started lint analysis, but failed `:app:testDebugUnitTest`: 19 tests ran and `test05_seamBlendingLevels0To5ReduceBoundaryDiscontinuity` failed at `SeamlessStudioTestSuite.kt:147`. The new Level 5 relaxation pass was breaking the opposite-edge equality produced by multiscale cross-fading. The source fix re-enforces pairwise periodic boundary equality after every relaxation iteration while preserving each pair's average. A new Level 5 regression test checks both horizontal and vertical edges.

**Verified status (2026-11-29):** Android CI run #12 passed on commit `0fd4a10ecfc6b7c1803454ecabc897b988f5811b`. The 20-test JVM suite, `lintDebug`, debug APK, release APK, release AAB, both APK signature checks, and artifact upload all completed successfully. Artifact: [run #12](https://github.com/dvs-studio/seamless-cam/actions/runs/46263774930), ID `15310509494`, eight files, 48,622,813 bytes. The run used temporary test signing, not a production signing identity. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md).

## Toolchain policy

The latest run's Gradle 8.13 out-of-date/deprecation notice was informational and did not cause the failure. Do not upgrade Gradle, AGP, Kotlin, Java, SDK, or dependencies to address a unit-test assertion. Consider toolchain upgrades separately, with compatibility evidence and their own CI validation.

## Regression tests for image/PBR recovery

Add pure JVM tests to the existing `testDebugUnitTest` task for:
- Non-square texture allocation/UV scale math and 3×3 atlas generation.
- Periodic edge values and edge gradients for all five PBR maps.
- Deterministic PBR generation from one canonical source revision.
- Pause zoom/repetition coverage for gesture and button paths, portrait and landscape.
- Stale source/import/crop/PBR request rejection.
- Cancellation that never returns partial pixels as a completed image.
- WIP manifest/atomic persistence logic wherever it can remain pure JVM.

Photo Picker/SAF decoder behavior (including `*/*` extensionless/wrong-MIME platform codec coverage) and actual GLSurfaceView lifecycle/context loss need emulator/device verification. The current workflow does not run connectedAndroidTest, so do not claim those are covered by JVM CI. Meanwhile pure-JVM unit tests cover processing, transforms, container magic-byte inspection, QA metrics, GL layout math, and WIP persistence.

Preserve the existing workflow, minSdk 24, SDK 36, JDK17, Gradle 8.13, AGP 8.10.1, Kotlin 2.2.10 and GLES2. Do not introduce a new image codec dependency without separate API compatibility, licence, APK-size and release-package review. Full user-decision history is in [CONVERSATION_HISTORY.md](CONVERSATION_HISTORY.md).

## Latest Kotlin compile blocker — 2026-12-01

Android CI runs [#56](https://github.com/dvs-studio/seamless-cam/actions/runs/46629350662) and [#57](https://github.com/dvs-studio/seamless-cam/actions/runs/46632667537) both fail in `:app:compileDebugKotlin` and `:app:compileReleaseKotlin` at `MainActivity.kt:425:1`: `Syntax error: Expecting a top level declaration.`

The cause is a redundant closing brace in `TopWorkspaceBar()`, immediately after the screen-rotation `IconButton`. It prematurely closes the inner toolbar `Row` before the Appearance and About buttons. Remove that one brace and keep both buttons inside the same row. The diagnostic at line 425 is downstream; do not remove the reported final brace blindly.

The extra brace entered with commit [`5bab7b9`](https://github.com/dvs-studio/seamless-cam/commit/5bab7b9cbf04c1e8c3ea09dbad1e48f5788ce9f9). JDK/SDK/Gradle setup and temporary signing succeed, so do not change toolchain versions or signing to fix this Kotlin syntax error. Gradle cache reservation warnings are secondary. See [BUILD_DIAGNOSTICS.md](BUILD_DIAGNOSTICS.md) for run IDs, full diagnosis and verification sequence.

**Documentation status:** diagnosis recorded; source correction still required; no passing CI run for the current failing head is claimed.
