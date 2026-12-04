# Android CI build diagnostics

Last inspected: 2026-12-04.

## Production signing workflow update — 2026-12-04

- Added `.github/workflows/generate-android-signing-key.yml`, a manual-only workflow that generates an RSA-3072 JKS Android signing keystore.
- The keystore password is read from the repository secret `RELEASE_KEYSTORE_PASSWORD`; it is never collected as a workflow-dispatch input or printed in logs.
- The generated JKS and Base64 copy are uploaded as a one-day artifact. The workflow does not commit the key, delete itself, or overwrite a repository key.
- Updated `.github/workflows/android.yml` with a manual boolean input `use_release_signing` (default false). When checked, it requires `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`, then signs the release APK/AAB using Gradle's release signing configuration.
- When the checkbox is unchecked, and for automatic push/PR runs, CI generates a temporary test key. Missing production secrets when production signing is explicitly selected cause an early failure; there is no silent fallback to a different release identity.
- Added APK verification and a SHA-256 certificate fingerprint match against the selected production keystore for the release APK.
- This is a self-signed Android application signing identity, not a software licence or a publicly trusted website certificate. The user must configure repository secrets and securely back up the JKS/password.
- No signing key, password, Base64 private-key material, or certificate secret was committed.
- Workflow edits are committed but have not yet been executed by a fresh GitHub Actions run. See [BUILD_AND_RELEASE.md](BUILD_AND_RELEASE.md) for the setup steps and secret names.

## Latest run — #59: dependency resolution rate limit

- Workflow: https://github.com/dvs-studio/seamless-cam/actions/runs/46695429992
- Run ID: 46695429992
- Commit: 258cace6cf0e2bb73cd74c8672d131d9a1ba5862
- Job: Build and Test Android App, job ID 142813968080
- Failed step: Build and test application
- Stage: Gradle root-project classpath dependency resolution, before Kotlin source compilation.
- Exact diagnostic: Maven Central returned HTTP 429 Too Many Requests while Gradle attempted to download org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.1.0 and org.jetbrains.kotlin:kotlin-reflect:2.0.21.
- Environment setup, Android SDK installation and temporary CI test signing completed successfully.
- Kotlin compiler, JVM tests, lint, debug/release APK assembly, release AAB assembly and signing verification were not reached. No source-level compile result can be inferred from this run.

### Implemented CI mitigation

The Android workflow now uses gradle/actions/setup-gradle as the single Gradle cache owner; setup-java no longer separately enables its Gradle cache. The Gradle task group is retried up to three times only when the log contains transient 429/502/503/504 responses or common DNS/timeout/reset diagnostics, with 30s then 60s backoff. Deterministic compiler/test/lint failures exit immediately.

This reduces transient repository throttling risk; it does not alter Kotlin, Gradle, AGP, JDK, signing or dependency versions. It is not a substitute for a successful CI run.

## Historical source compilation failure — runs #56–#58

- Run #56: https://github.com/dvs-studio/seamless-cam/actions/runs/46629350662
- Run #57: https://github.com/dvs-studio/seamless-cam/actions/runs/46632667537
- Run #58: https://github.com/dvs-studio/seamless-cam/actions/runs/46635138516

All three reported: app/src/main/java/com/seamlesstexture/studio/MainActivity.kt:425:1 Syntax error: Expecting a top level declaration.

The source audit traced this to an extra closing brace in the nested TopWorkspaceBar composable. It prematurely closed the toolbar Row before the Appearance and About controls. The structural repair keeps logo, orientation, Appearance and About controls inside the same leading Row, then closes the tab Row, outer Row, Surface and function exactly once.

### Current source re-check

At current main commit 258cace6cf0e2bb73cd74c8672d131d9a1ba5862, TopWorkspaceBar begins at line 301. Its inner tab label Row and tab Box close at lines 418–420; the tab-strip Row closes at 421, outer Row at 422, Surface at 423 and function at 424. Line 425 is blank. Do not fix this historical error by upgrading the build toolchain or changing signing.

## Required next verification

On the next fresh Android workflow run, verify: Gradle resolves plugins and classpath artifacts; Kotlin compilation completes; testDebugUnitTest passes; lintDebug passes; assembleDebug and assembleRelease pass; bundleRelease passes; APK signatures verify; APK/AAB artifacts upload. Record each result separately. If a new failure occurs, classify its stage from the exact log. A dependency-resolution failure is not a Kotlin compile failure; successful compilation is not a passing test/package result. Camera, SAF, GLES and visual seam checks remain separate from GitHub CI.

## Run #60 — dependency resolution passed; unit-test source compilation failed

- Workflow: https://github.com/dvs-studio/seamless-cam/actions/runs/46720365721
- Commit: 4eea64a8a34d8c49a46c4ea0e81f4b4062d63108
- Build step successfully resolved dependencies and advanced through Android tasks to :app:compileDebugUnitTestKotlin. The 429 retry path was not needed in this run.
- Exact Kotlin errors:
  - SeamlessStudioTestSuite.kt:1124 and :1125 — no parameter named seed exists on HeightMapGenerator.generate. Its public signature is generate(baseTexture, params); the function is deterministic and has no seed.
  - SeamlessStudioTestSuite.kt:1199 — unresolved reference blend. The public API is SeamBlender.blendSeams(source, params, onProgress?, isCancelled?).
- This is a stale test-to-production API mismatch, not a failure in the fixed TopWorkspaceBar. The two seed arguments were removed and the SeamBlender call was changed to blendSeams.
- The unit-test Kotlin compilation failed, so the full CI run is not green. APK signing verification was skipped; diagnostic and build artifacts were uploaded.
- Next action: verify the corrected test source in a fresh full workflow run. If compilation passes, inspect actual test, lint, assemble, bundle and signing results independently.
