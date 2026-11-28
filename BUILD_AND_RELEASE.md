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

`.github/workflows/android.yml` automatically runs `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`, and `bundleRelease` on pushes/PRs to `main`/`master` and manual `workflow_dispatch`, uploading APKs, AAB, lint HTML, and test XML results as downloadable build artifacts.
