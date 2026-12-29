#!/usr/bin/env bash
# Publish only a reviewed, previously verified release draft. No builds or signing.
set -euo pipefail

fail() { printf 'Publication stopped: %s\n' "$*" >&2; exit 1; }
[[ "${GITHUB_REF:-}" == refs/heads/main && "${GITHUB_EVENT_NAME:-}" == workflow_dispatch ]] || fail "main / manual dispatch required"
[[ "${APPROVE_PUBLICATION:-}" == true && "${DISTRIBUTION_CONFIRMED:-}" == true && "${DEVICE_VALIDATED:-}" == true ]] || fail "all three confirmations required"
[[ "${TAG:-}" =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]] || fail "invalid version tag"
[[ "${RJ_CERT_SHA256:-}" =~ ^[a-fA-F0-9]{64}$ ]] || fail "permanent certificate fingerprint unavailable"
version=${TAG#v}
apk="RadioJindungo-$version.apk"
repo="$GITHUB_REPOSITORY"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

# Resolve the exact draft via the authenticated releases listing.
gh api --paginate "repos/$repo/releases?per_page=100" | jq -s --arg t "$TAG" '
  [.[][] | select(.tag_name == $t)] | if length == 1 then .[0] else error("Expected exactly one release") end
' > "$tmp/draft.json"
jq -e '.draft == true and .prerelease == false and (.published_at == null)' "$tmp/draft.json" >/dev/null || fail "not an unpublished stable draft"
id=$(jq -er '.id' "$tmp/draft.json")
candidate=$(jq -er '.target_commitish' "$tmp/draft.json")
[[ "$id" =~ ^[0-9]+$ && "$candidate" =~ ^[a-f0-9]{40}$ ]] || fail "invalid release identity"
git merge-base --is-ancestor "$candidate" HEAD || fail "candidate is not an ancestor of main"
candidate_version=$(git show "$candidate:app/build.gradle.kts" | sed -nE 's/^[[:space:]]*versionName = "([0-9]+\.[0-9]+\.[0-9]+)"$/\1/p')
candidate_code=$(git show "$candidate:app/build.gradle.kts" | sed -nE 's/^[[:space:]]*versionCode = ([0-9]+)$/\1/p')
[[ "$candidate_version" == "$version" && "$candidate_code" =~ ^[1-9][0-9]*$ ]] || fail "candidate version mismatch"
for workflow in android-ci.yml signed-test.yml prepare-release-draft.yml; do
  gh api "repos/$repo/actions/workflows/$workflow/runs?head_sha=$candidate&branch=main&status=success&per_page=100" |
    jq -e --arg sha "$candidate" --arg repo "$repo" '
      any(.workflow_runs[]; .head_sha == $sha and .head_branch == "main" and .head_repository.full_name == $repo and .status == "completed" and .conclusion == "success")
    ' >/dev/null || fail "missing successful workflow for candidate: $workflow"
done

# Reject missing, duplicate, or changed assets; verify bytes independently.
digest=$(jq -er --arg n "$apk" '
  [.assets[] | select(.name == $n and .state == "uploaded" and (.digest | type == "string"))] |
  if length == 1 then .[0].digest else error("Expected exactly one uploaded APK") end
' "$tmp/draft.json")
[[ "$digest" =~ ^sha256:[a-f0-9]{64}$ ]] || fail "invalid APK digest"
for asset in "$apk" SHA256SUMS VERIFIED-SIGNATURE.txt; do
  jq -e --arg n "$asset" '[.assets[] | select(.name == $n and .state == "uploaded")] | length == 1' "$tmp/draft.json" >/dev/null || fail "missing or duplicate asset: $asset"
done
# Use the authenticated asset-ID endpoint: drafts need not be addressable by tag.
download_asset() {
  local json=$1 asset=$2 destination=$3 asset_id
  asset_id=$(jq -er --arg n "$asset" '[.assets[] | select(.name == $n and .state == "uploaded")] | if length == 1 then .[0].id else error("Expected one uploaded asset") end' "$json")
  [[ "$asset_id" =~ ^[0-9]+$ ]] || fail "invalid asset ID"
  gh api -H 'Accept: application/octet-stream' "repos/$repo/releases/assets/$asset_id" > "$destination"
}
for asset in "$apk" SHA256SUMS VERIFIED-SIGNATURE.txt; do
  download_asset "$tmp/draft.json" "$asset" "$tmp/$asset"
done
test "$(wc -l < "$tmp/SHA256SUMS")" -eq 1 || fail "invalid checksum manifest"
read -r checksum name extra < "$tmp/SHA256SUMS"
[[ "$checksum" == "${digest#sha256:}" && "$name" == "$apk" && -z "${extra:-}" ]] || fail "checksum manifest mismatch"
[[ "$(sha256sum "$tmp/$apk" | cut -d' ' -f1)" == "$checksum" ]] || fail "APK SHA-256 mismatch"

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
tools="$sdk/build-tools/35.0.0"
if [[ ! -x "$tools/apksigner" || ! -x "$tools/aapt" ]]; then
  manager="$(command -v sdkmanager || true)"
  if [[ -z "$manager" && -d "$sdk/cmdline-tools" ]]; then
    manager="$(find "$sdk/cmdline-tools" -type f -path '*/bin/sdkmanager' -print -quit)"
  fi
  [[ -n "$manager" ]] || fail "Android SDK manager unavailable"
  (set +o pipefail; yes | "$manager" --sdk_root="$sdk" --licenses > /dev/null)
  "$manager" --sdk_root="$sdk" "build-tools;35.0.0"
fi
verify_apk() {
  local file=$1 report=$2
  "$tools/apksigner" verify --verbose --print-certs "$file" > "$report"
  grep -F 'Verified using v2 scheme (APK Signature Scheme v2): true' "$report" >/dev/null || fail "APK v2 signature missing"
  local signer
  signer=$(awk -F': ' '/^Signer #[0-9]+ certificate SHA-256 digest:/ {print tolower($2)}' "$report")
  [[ "$signer" == "${RJ_CERT_SHA256,,}" ]] || fail "permanent signer mismatch"
}
verify_apk "$tmp/$apk" "$tmp/rechecked-signature.txt"
badging=$("$tools/aapt" dump badging "$tmp/$apk")
grep -F "package: name='pt.jindungo.radio' versionCode='$candidate_code' versionName='$version'" <<< "$badging" >/dev/null || fail "APK package/version mismatch"

# Preserve upgrade compatibility with the last public version. This repo
# already has a stable release; fail closed if it cannot be verified.
gh api "repos/$repo/releases/latest" > "$tmp/latest.json"
latest=$(jq -er '.tag_name' "$tmp/latest.json")
[[ "$latest" =~ ^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ && "$TAG" != "$latest" ]] || fail "invalid or unchanged current public version"
[[ "$(printf '%s\n' "$latest" "$TAG" | sort -V | tail -n 1)" == "$TAG" ]] || fail "candidate is not newer"
previous_apk="RadioJindungo-${latest#v}.apk"
previous_digest=$(jq -er --arg n "$previous_apk" '[.assets[] | select(.name == $n and .state == "uploaded")] | if length == 1 then .[0].digest else error("Previous APK missing") end' "$tmp/latest.json")
[[ "$previous_digest" =~ ^sha256:[a-f0-9]{64}$ ]] || fail "previous APK digest unavailable"
mkdir "$tmp/previous"
download_asset "$tmp/latest.json" "$previous_apk" "$tmp/previous/$previous_apk"
[[ "$(sha256sum "$tmp/previous/$previous_apk" | cut -d' ' -f1)" == "${previous_digest#sha256:}" ]] || fail "previous APK digest mismatch"
verify_apk "$tmp/previous/$previous_apk" "$tmp/previous-signature.txt"
previous_badging=$("$tools/aapt" dump badging "$tmp/previous/$previous_apk")
previous_code=$(sed -nE "s/^package: name='pt\.jindungo\.radio' versionCode='([0-9]+)'.*/\1/p" <<< "$previous_badging")
[[ "$previous_code" =~ ^[1-9][0-9]*$ ]] || fail "previous versionCode missing"
(( candidate_code > previous_code )) || fail "versionCode did not increase"

# Re-check draft, asset identities, current public release and main before
# mutation. Sharing the preparation workflow concurrency group serializes
# automated release operations.
gh api "repos/$repo/releases/$id" > "$tmp/current.json"
fingerprint='[.id,.tag_name,.draft,.prerelease,.target_commitish,([.assets[] | {id,name,state,digest,size}] | sort_by(.id))]'
[[ "$(jq -c "$fingerprint" "$tmp/current.json")" == "$(jq -c "$fingerprint" "$tmp/draft.json")" ]] || fail "draft or assets changed"
[[ "$(gh api "repos/$repo/releases/latest" --jq .tag_name)" == "$latest" ]] || fail "public release changed"
[[ "$(gh api "repos/$repo/branches/main" --jq .commit.sha)" == "$(git rev-parse HEAD)" ]] || fail "main changed; rerun"
notes="${RELEASE_NOTES:-}"
if [[ -z "$notes" ]]; then
  notes="Radio Jindungo $version — APK de atualização assinado. Instalação através de Definições → RJ UPDATE."
fi
# Explicitly requested by the authenticated workflow operator; no automatic
# publication on merge, push or successful compilation.
gh api --method PATCH "repos/$repo/releases/$id" -F draft=false -F prerelease=false -f make_latest=true -f body="$notes" > "$tmp/published.json"
jq -e --arg t "$TAG" '.tag_name == $t and .draft == false and .prerelease == false' "$tmp/published.json" >/dev/null
gh api "repos/$repo/releases/latest" | jq -e --arg t "$TAG" --arg n "$apk" --arg d "$digest" --arg url "https://github.com/$repo/releases/download/$TAG/$apk" '
  .tag_name == $t and .draft == false and .prerelease == false and
  ([.assets[] | select(.name == $n and .state == "uploaded" and .digest == $d and .browser_download_url == $url)] | length == 1)
' >/dev/null || fail "published but latest endpoint not yet verified; inspect release, do not republish"
printf '### Publicação verificada: %s\n\nAPK SHA-256: %s\n\nRJ UPDATE: endpoint estável e asset confirmados.\n' "$TAG" "$checksum" >> "$GITHUB_STEP_SUMMARY"
