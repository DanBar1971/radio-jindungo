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
