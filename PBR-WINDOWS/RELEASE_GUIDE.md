# PBR-WINDOWS release guide

Status: no automatic release or public distribution.

## Owner-controlled release
1. Review security/dependency manifests and release notes.
2. Run Windows build and automated tests.
3. Execute manual runtime/GPU test matrix.
4. Use a separate production signing identity stored outside source control.
5. Manually approve the signed installer/package and distribution location.

GitHub workflow must not publish releases, packages or artifacts by default. The `enable_build` input controls only a validation build. A future installer/signing workflow requires explicit owner approval.