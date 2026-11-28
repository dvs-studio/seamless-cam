# Build Diagnostics and Known CI Blocker

**Status:** Source fix applied locally — awaiting GitHub Actions CI verification  
**Last inspected:** 2026-11-28  
**Branch:** `main`

## Latest GitHub Actions failure

- **Workflow:** Android CI
- **Run:** [Run #1](https://github.com/dvs-studio/seamless-cam/actions/runs/46166248665)
- **Run ID:** `46166248665`
- **Commit:** `1e1e9111a03eaf3b8ad6ab55a69c00943d62183b` (`feat: initialize Seamless Texture Studio project`)
- **Job:** Build and Test Android App
- **Job ID:** `141044312700`
- **Failed Gradle task:** `:app:compileDebugKotlin`
- **Source diagnostic:** `app/src/main/java/com/seamlesstexture/studio/processing/core/TileableNoise.kt:64:40`

The compiler emitted:

```text
e: .../TileableNoise.kt:64:40 Value out of range.
> Task :app:compileDebugKotlin FAILED
Execution failed for task ':app:compileDebugKotlin'.
Compilation error. See log for more details
```

The runner successfully checked out the repository, installed/configured Java 17 and the Android SDK, installed the requested SDK packages, configured Gradle 8.13, and ran the environment verification step. The failure is therefore a Kotlin source compilation error, not evidence of a missing SDK package, broken Gradle wrapper, or Java setup problem.

## Root cause

In `TileableNoise.hash01()`, the x-coordinate hash multiplier is written as:

```kotlin
0x9E3779B97F4A7C15L
```

That hexadecimal value is `11400714819323198485`, which is greater than the maximum signed Kotlin `Long` value (`9223372036854775807`). The Kotlin compiler correctly rejects the literal with `Value out of range`.

The intended 64-bit bit pattern is representable as a signed `Long` using its two's-complement value:

- Hexadecimal signed form: `-0x61C8864680B583EBL`
- Decimal signed form: `-7046029254386353131L`

The y-coordinate multiplier already uses `-0x61C8864680B583EBL`. That is the same 64-bit bit pattern as the intended x multiplier. The minimal correction is therefore to express the x multiplier using the same valid signed literal. Do not change the hash algorithm or use a different multiplier.

## Proposed source correction

In `TileableNoise.kt`, replace the current `var h` expression:

```kotlin
var h = seed xor (x.toLong() * 0x9E3779B97F4A7C15L) xor (y.toLong() * -0x61C8864680B583EBL)
```

with this compile-safe equivalent:

```kotlin
var h = seed xor
    (x.toLong() * -0x61C8864680B583EBL) xor
    (y.toLong() * -0x61C8864680B583EBL)
```

Alternatively, make the constant explicit and named so that future edits cannot accidentally reintroduce an out-of-range literal:

```kotlin
private const val HASH_COORDINATE_MULTIPLIER = -7046029254386353131L

private fun hash01(x: Int, y: Int, seed: Long): Float {
    var h = seed xor
        (x.toLong() * HASH_COORDINATE_MULTIPLIER) xor
        (y.toLong() * HASH_COORDINATE_MULTIPLIER)
    // Keep the remaining mixing and normalization operations unchanged.
    h = (h xor (h ushr 30)) * -0x40A7B892E31B1A47L
    h = (h xor (h ushr 27)) * -0x6B2FB644ECACE571L
    h = h xor (h ushr 31)
    val positive = (h ushr 40) and 0xFFFFFFL
    return positive.toFloat() / 16777215.0f
}
```

Use one of these equivalent corrections, not both. The named-constant variant is easier to audit; if used, declare the constant inside `TileableNoise` and retain the existing mixing steps exactly.

## What the failed run did and did not verify

The workflow completed checkout, Java/SDK setup, Gradle setup, and environment verification. Gradle then reached `:app:compileDebugKotlin` and stopped on the literal above.

The log does **not** show successful completion of:

- `testDebugUnitTest`
- `lintDebug`
- `assembleDebug`
- `assembleRelease`
- `bundleRelease`

Those tasks must not be reported as passing. They were requested by the workflow command but the compilation failure prevented the relevant downstream work from completing.

The final artifact-upload step ran because it is configured with `if: always()`. It warned that no files matched the APK, AAB, lint-report, or test-result paths. This is a downstream consequence of the build stopping before outputs were produced, not the root cause of the failed run.

## Verification procedure after applying the source fix

Run from the repository root with JDK 17 and the Android SDK packages documented in [BUILD_AND_RELEASE.md](BUILD_AND_RELEASE.md):

```bash
./gradlew --no-daemon clean testDebugUnitTest
./gradlew --no-daemon lintDebug
./gradlew --no-daemon assembleDebug assembleRelease bundleRelease
```

Then run the complete command used by CI:

```bash
./gradlew --no-daemon clean testDebugUnitTest lintDebug assembleDebug assembleRelease bundleRelease
```

Confirm all of the following before marking this issue resolved:

1. Kotlin compilation completes without an out-of-range literal diagnostic.
2. All 15 existing JVM QA tests complete successfully, including periodic noise and deterministic seed tests.
3. Android lint completes successfully.
4. Debug APK, release APK, and release AAB are generated.
5. The next GitHub Actions run passes and the artifact-upload step contains actual build files.

If a later compile/test/lint/package error appears after this correction, record it as a separate diagnostic. Do not assume this is the only possible issue in a newly initialized project.

## Scope of this report

This audit changes documentation only. It does not modify `TileableNoise.kt`, the Gradle files, or the workflow. The proposed correction must be applied to source and verified by a subsequent build before the CI status can be called fixed.
