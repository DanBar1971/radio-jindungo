# Permanent Android signing

Do this once on a trusted local machine with JDK 17+ and keytool. Do not generate a key in ephemeral CI. Never commit or paste the private key or passwords in chat.

Windows PowerShell, from repo root:

    powershell -NoProfile -File scripts/New-ReleaseKey.ps1

The script creates a password-protected RSA-4096 PKCS12 key in %LOCALAPPDATA%/RadioJindungo/signing, not in the repository. It refuses to overwrite an existing key. It prints only the public certificate SHA-256 fingerprint and location. Back up the .p12 and store the password separately in a password manager before proceeding.

Optional: with GitHub CLI installed and authenticated as the repository owner, use:

    powershell -NoProfile -File scripts/New-ReleaseKey.ps1 -UploadExisting

This reuses the existing key (never rotates it), verifies the password, and sends the Base64 PKCS12 and password to GitHub Actions secrets via standard input. It also sets the public certificate fingerprint as an Actions variable. No secrets go in source files or command arguments. Before running -UploadExisting, create the GitHub environment named release, restrict deployment to main only, and enable required reviewer approval where available. The script writes signing secrets and certificate fingerprint only to this environment; it refuses a mismatched pinned certificate. Review all release workflows before authorizing a run.

Environment release secrets: RJ_KEYSTORE_B64, RJ_KEYSTORE_PASSWORD. Environment release variable: RJ_CERT_SHA256.
Alias: radio-jindungo. PKCS12 uses the same password for store and key.
Release application ID: pt.jindungo.radio. versionCode must increase.

Never install a debug APK as the production package. Do not use CI-generated random keys for releases. Losing the release key may make in-place updates impossible. The signing workflow is a test build, not a publication mechanism.

## Preparing a verified release draft for in-app updates

The separate `prepare-release-draft.yml` workflow automatically requests preparation after a successful signed-test run on main in this repository; a manual dispatch with the signed run ID is also available for recovery. The existing protected release environment and its approval remain mandatory. It checks out the exact signed revision and refuses to prepare a draft if main has advanced. It verifies workflow identity, revision and result, downloads that exact artifact, checks SHA-256, permanent certificate, APK v2 signature, package and version, and creates a GitHub Release draft with `RadioJindungo-X.Y.Z.apk`, SHA256SUMS and a verified signature report. It checks the uploaded asset digest. It does not publish or mark a draft latest, does not overwrite existing releases, and does not access the signing private key. The Android Update Center intentionally ignores drafts and prereleases. Before manual public publication, verify authorization for the Suno integration (or disable unsupported integration for the public edition), actual device behavior, release notes, and digest; use a stable tag `vX.Y.Z` only for an authorized public release. A failed preparation can leave a draft for manual inspection; never publish an unverified draft. The automatic trigger and workflow itself need a real execution to validate the release API and runner environment. Once an authorized, verified stable release is manually published, installed 0.3.10+ clients can check and install from Settings > Updates without ChatGPT. Never publish merely to test the updater if the Suno integration is not cleared for distribution.
