# Android CI build diagnostics

Last inspected: 2026-12-04.

## Android signing workflow redesign — 2026-12-04

- Restored `.github/workflows/android.yml` from the pre-production-signing baseline at commit `e9efa1339cfdff64abf27632316d322bc221c5da`. It again handles push, pull-request and manual CI with temporary test signing.
- Reworked `.github/workflows/generate-android-signing-key.yml` into a manual-only certificate generator. It uses the single `RELEASE_KEYSTORE_PASSWORD` repository secret (exact 8 characters enforced by the workflow; prefer a longer password where supported), creates an RSA-3072 JKS in a random hidden directory with a random `.bin` filename, and writes a non-secret manifest containing file name, format, alias and certificate SHA-256.
- The generator uploads the encrypted keystore directory as a 90-day artifact, then creates `.github/workflows/android-release-generated.yml` from `docs/workflows/android-release-clone-template.yml`. The generated workflow is `workflow_dispatch`-only and embeds the generator run/artifact ID.
- The generated release workflow downloads the matching artifact, validates the JKS with the one repository password, exports the signing environment variables for Gradle, runs the same unit-test/lint/debug/release APK/AAB tasks as Android CI, and compares the release APK certificate fingerprint with the manifest fingerprint.
- Added the generator checkbox `delete_generator_after_setup`. When selected, the workflow deletes its own workflow file after successfully creating the generated release workflow. The reusable template remains in `docs/workflows/`.
- The repository is public, so the artifact must never contain the password. It contains only the password-protected keystore and non-secret manifest. Use a strong random password because the encrypted artifact can be downloaded by repository readers and attacked offline.
- **Verification pending:** workflow files are committed, but the new certificate generator and generated release workflow have not yet been run. The owner must add the single `RELEASE_KEYSTORE_PASSWORD` secret, run the generator, then manually run the generated Android release workflow. No production signing success is claimed.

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
