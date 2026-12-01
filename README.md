# Seamless Studio — SEAMLESS-CAM

## Android build status — 2026-12-01

The latest Android GitHub Actions run (#59) did not reach Kotlin compilation. Gradle failed while resolving Kotlin classpath artifacts because Maven Central returned HTTP 429 Too Many Requests. The earlier TopWorkspaceBar parser error from runs #56–#58 has been corrected in the current source layout: the composable scopes close correctly. A bounded CI retry with backoff has been added for transient dependency/network failures.

This is not yet a green Android build. Follow docs/BUILD_DIAGNOSTICS.md and verify the next complete CI run before claiming compilation, tests or APK/AAB assembly passed.

## Edit preview and displacement

The Android app includes independent Edit-mode horizontal/vertical repeat preview switches, transparent PNG alpha preservation, the four-corner planar homography Perspective Pins tool, and calibrated GLES2 Parallax Occlusion Mapping (POM). See docs/DISPLACEMENT_AND_TILE_EDITING_SPEC.md. POM is a texture-space relief illusion, not true silhouette displacement.

## Independent PBR products

PBR-WEB is a separate offline-first web application; PBR-WINDOWS is a separate native Windows application. Keep their source, agent instructions, bookmarks, feature indexes and build processes independent. PBR-WEB's current starter implementation is incomplete; its source-audited rebuild requirements are in PBR-WEB/COMPLETION_AUDIT_AND_REBUILD_PLAN.md and PBR-WEB/AGENTS.md.
