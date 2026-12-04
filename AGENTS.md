## Android signing key security and workflow

- Keep all Android signing keystores, passwords and Base64 private-key material out of Git. Do not add a keystore to a repository artifact committed to source control.
- The manual generator is `.github/workflows/generate-android-signing-key.yml`. It reads `RELEASE_KEYSTORE_PASSWORD` from Actions secrets and uploads a one-day protected JKS backup artifact; it must never accept a password as a plain workflow input, print secrets, auto-delete its workflow or commit the keystore.
- The Android build workflow's `use_release_signing` manual checkbox defaults false. If selected, require and validate `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`; fail rather than silently falling back if any are missing.
- Push/PR builds and manual runs with the checkbox unchecked use a temporary CI-only signing key. Never treat that identity as a production release key.
- Gradle signs APK/AAB outputs during `assembleRelease` / `bundleRelease`; verify the resulting APK signatures and, for production signing, compare the release APK SHA-256 certificate fingerprint with the selected keystore certificate.
- The signing key is not a software licence. Losing a production key can prevent compatible app updates unless an applicable Play App Signing recovery/upgrade path exists. Require secure offline backups and never publish the key/password together.
- See `BUILD_AND_RELEASE.md` for setup, GitHub secrets and operator steps. Do not claim production signing is configured until the owner adds the repository secrets and a manual build verifies the selected fingerprint.
