# Reusable Android CI, Signing and Release Guide

This document is intended to be copied into any Android project and adapted by an AI coding agent or developer. It describes two distinct release-signing modes: a newly generated random signing identity and a fixed personalised identity that must remain stable for future updates.

## 1. Security rules

- Never commit a private Android keystore (`.jks`, `.keystore`, `.p12`, or disguised extensions such as `.bin`) to a public repository.
- Do not put signing passwords, private keys, base64 keystore data, or signing certificates with private-key material in source files, workflow YAML, logs, build artifacts intended for public download, or documentation.
- Store passwords as GitHub Actions secrets. Store the keystore in a restricted secret store or as a separately encrypted, access-controlled artifact. Keep an offline backup.
- An eight-character password is a convenience compromise, not strong protection. A leaked keystore protected by eight characters may be vulnerable to offline guessing. Prefer a long randomly generated password; if a short password is mandated, restrict access to the keystore and never publish its encrypted copy.
- Do not regenerate a signing key for an app already distributed. Android update compatibility depends on continuity of the signing identity (or a correctly configured supported signing-key upgrade).
- The signing key is not a software licence or public CA certificate. It signs Android APK/AAB packages.

## 2. Standard project adaptation

Before enabling workflows, inspect the target repository and identify:
- Gradle wrapper and Android Gradle Plugin versions.
- JDK version and Android compile/build-tools SDK versions.
- Actual module names and Gradle task names.
- APK/AAB output paths and application ID.
- Existing release-signing configuration and whether the app has already been distributed.

Keep the project's existing compatible toolchain unless there is evidence that an upgrade is required. Adapt the sample paths and tasks below to the actual project; do not assume every project uses an `app/` module.

## 3. Baseline CI workflow

Use a normal CI workflow for pushes, pull requests, and manual validation. It should:
1. Check out source.
2. Install the project's required JDK and Android SDK.
3. Set up the committed Gradle wrapper.
4. Run unit tests and lint.
5. Build debug and release APKs and, where applicable, the release AAB.
6. Verify APK signatures.
7. Upload build outputs and diagnostics, even on failure when useful.

The baseline CI should use temporary test signing only. It must not depend on production signing secrets for ordinary pull-request validation.

## 4. Mode A — random signing identity

Use this for a new app or an app that has not yet been distributed under a different key.

1. Add the certificate generator workflow and reusable manual release template.
2. Create the Actions secret `RELEASE_KEYSTORE_PASSWORD`. The current sample workflow expects exactly eight characters to match the operator's requested setup; for real releases, use a longer password wherever possible.
3. Manually run the generator. Supply a certificate common name and organisation.
4. The generator creates an RSA-3072 JKS keystore with a random alias, random filename, and a random hidden folder whose prefix is `.szing-`.
5. The generator stores a manifest beside the keystore. The manifest contains the keystore filename, alias, format and certificate SHA-256 fingerprint; it does not contain the password.
6. The generator packages the complete `.szing-<random>` folder as a tar.gz Actions artifact and creates a separate `workflow_dispatch`-only release workflow pinned to that generator run.
7. Manually run the generated release workflow. It downloads and extracts the archive into the workspace, restores the original `.szing-<random>` folder, uses the keystore directly from that folder to sign the build, and checks that the release APK fingerprint matches the manifest.
8. Download and securely back up the keystore. Actions artifacts expire; they are not permanent key storage.

Do not commit the generated `.szing-*` directory. The hidden folder name is cosmetic and does not provide security.

## 5. Mode B — fixed personalised signing identity

Use this when the app needs a stable developer/organisation identity or has already been released with that key.

1. Generate or obtain the signing keystore once, using a secure local machine or trusted key-management process.
2. Record the alias, keystore type, and certificate SHA-256 fingerprint.
3. Back up the keystore in at least two secure locations. Keep the password separately.
4. Add protected GitHub Actions secrets, for example:
   - `ANDROID_KEYSTORE_BASE64` — base64-encoded keystore file.
   - `ANDROID_KEYSTORE_PASSWORD` — keystore password.
   - `ANDROID_KEY_ALIAS` — key alias.
   - `ANDROID_KEY_PASSWORD` — private-key password (may equal the store password).
5. In the release workflow, decode the keystore into the runner's temporary directory, set the Gradle signing environment variables, build the release APK/AAB, verify the signature and compare its certificate fingerprint with the expected fingerprint.
6. Delete the temporary keystore from the runner after the build, including on failure where possible. Never print secret values.
7. Keep this identity unchanged for future app updates.

If the repository is public, do not place the keystore itself in the repository even if the filename is hidden or disguised. Git history retains committed files after deletion.

## 6. Gradle signing integration

The sample workflows expose these environment variables to Gradle:
- `SIGNING_KEYSTORE_PATH`
- `SIGNING_KEYSTORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

The project must explicitly read these variables in its Gradle signing configuration. If it does not, the workflow may build an unsigned or differently signed release. An AI agent must inspect and implement the project's existing Gradle configuration rather than assuming these variables are automatically consumed.

## 7. Required verification

A release is not complete merely because Gradle reports that a task was requested. Verify:
- Unit tests and lint completed successfully.
- Release APK and AAB files actually exist.
- `apksigner verify --verbose <apk>` succeeds.
- The release APK certificate SHA-256 fingerprint matches the intended signing identity.
- The signing identity is backed up and recoverable.
- No secret or keystore contents appear in logs, source control, or public artifacts.

## 8. Instructions for a future AI coding agent

Read this document and all existing project agent instructions before editing. Inspect the repository's Android/Gradle structure, preserve the current toolchain, and adapt module names, tasks, artifact paths, package identity and signing configuration to the actual project. Implement baseline CI plus the selected signing mode (random or fixed personalised). Keep release signing separate from pull-request CI. Add diagnostics, update the project's agentic and release documentation, run the workflows, inspect actual logs and artifacts, and report verified results. Never claim a successful release signature until the APK fingerprint check passes.


## Random hidden-folder build handoff

The generator packages the complete `.szing-<random>` directory as a tar.gz Actions artifact. The generated release workflow extracts it into the checked-out workspace, preserving the original random hidden folder name. It locates the single `.szing-*/manifest.env` and resolves the keystore relative to that manifest, so the signing build uses the certificate directly from its generated hidden folder. The keystore is not committed to the repository.
