#!/usr/bin/env bash
# Exercise the actual publisher with fake GitHub and SDK tools. No network.
set -euo pipefail
publisher="$(pwd)/scripts/publish-verified-release.sh"
bash -n "$publisher"
root=$(mktemp -d)
trap 'rm -rf "$root"' EXIT
export FIXTURE="$root"
export GITHUB_REF=refs/heads/main GITHUB_EVENT_NAME=workflow_dispatch GITHUB_REPOSITORY=fixture/radio
export APPROVE_PUBLICATION=true DISTRIBUTION_CONFIRMED=true DEVICE_VALIDATED=true TAG=v0.3.15
export RJ_CERT_SHA256="$(printf '%064d' 0)" GITHUB_STEP_SUMMARY="$root/summary" RELEASE_NOTES="Fixture"
export ANDROID_HOME="$root/sdk"
mkdir -p "$root/bin" "$ANDROID_HOME/build-tools/35.0.0" "$root/repo/app"
export PATH="$root/bin:$PATH"
cd "$root/repo"
git init -q
git config user.name Fixture
git config user.email fixture@example.invalid
printf '    versionCode = 19\n    versionName = "0.3.15"\n' > app/build.gradle.kts
git add . && git commit -qm candidate
export CANDIDATE="$(git rev-parse HEAD)"
printf 'candidate apk' > "$root/candidate.apk"
printf 'previous apk' > "$root/previous.apk"
export DIGEST="$(sha256sum "$root/candidate.apk" | cut -d' ' -f1)"
export PREVIOUS_DIGEST="$(sha256sum "$root/previous.apk" | cut -d' ' -f1)"
printf '%s  RadioJindungo-0.3.15.apk\n' "$DIGEST" > "$root/SHA256SUMS"
printf 'fixture signature' > "$root/VERIFIED-SIGNATURE.txt"
jq -n --arg sha "$CANDIDATE" --arg digest "sha256:$DIGEST" '{
  id: 15, tag_name: "v0.3.15", draft: true, prerelease: false, published_at: null,
  target_commitish: $sha, assets: [
    {id: 151, name:"RadioJindungo-0.3.15.apk",state:"uploaded",digest:$digest,size:13},
    {id: 152, name:"SHA256SUMS",state:"uploaded",digest:"fixture",size:90},
    {id: 153, name:"VERIFIED-SIGNATURE.txt",state:"uploaded",digest:"fixture",size:17}
  ]
}' > "$root/draft.json"
jq -n --arg digest "sha256:$PREVIOUS_DIGEST" '{
  id:14,tag_name:"v0.3.14",draft:false,prerelease:false,assets:[
    {id:141,name:"RadioJindungo-0.3.14.apk",state:"uploaded",digest:$digest,size:12}
  ]
}' > "$root/latest.json"
jq '.draft=false | .assets[0].browser_download_url="https://github.com/fixture/radio/releases/download/v0.3.15/RadioJindungo-0.3.15.apk"' "$root/draft.json" > "$root/published.json"
cat > "$root/bin/gh" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
[[ "$1" == api ]] || exit 99
shift
case "$*" in
  *'--method PATCH'*)
    touch "$FIXTURE/mutated"
    cat "$FIXTURE/published.json";;
  *'/releases/assets/151'*) cat "$FIXTURE/candidate.apk";;
  *'/releases/assets/152'*) cat "$FIXTURE/SHA256SUMS";;
  *'/releases/assets/153'*) cat "$FIXTURE/VERIFIED-SIGNATURE.txt";;
  *'/releases/assets/141'*) cat "$FIXTURE/previous.apk";;
  *'/releases?per_page=100'*) jq -s '.' "$FIXTURE/draft.json" "$FIXTURE/latest.json";;
  *'/actions/workflows/'*)
    jq -n --arg sha "$CANDIDATE" --arg repo "$GITHUB_REPOSITORY" '{workflow_runs:[{head_sha:$sha,head_branch:"main",head_repository:{full_name:$repo},status:"completed",conclusion:"success"}]}';;
  *'/releases/latest'*)
    file="$FIXTURE/latest.json"
    [[ ! -f "$FIXTURE/mutated" ]] || file="$FIXTURE/published.json"
    if [[ "$*" == *'--jq .tag_name'* ]]; then jq -r .tag_name "$file"; else cat "$file"; fi;;
  *'/releases/15'*) cat "$FIXTURE/draft.json";;
  *'/branches/main'*) printf '%s\n' "$CANDIDATE";;
  *) printf 'Unexpected mock call: %s\n' "$*" >&2; exit 99;;
esac
MOCK
cat > "$ANDROID_HOME/build-tools/35.0.0/apksigner" <<'MOCK'
#!/usr/bin/env bash
printf 'Verified using v2 scheme (APK Signature Scheme v2): true\nSigner #1 certificate SHA-256 digest: %s\n' "$RJ_CERT_SHA256"
MOCK
cat > "$ANDROID_HOME/build-tools/35.0.0/aapt" <<'MOCK'
#!/usr/bin/env bash
case "$3" in
  */previous/*) printf "package: name='pt.jindungo.radio' versionCode='18' versionName='0.3.14'\n";;
  *) printf "package: name='pt.jindungo.radio' versionCode='19' versionName='0.3.15'\n";;
esac
MOCK
chmod +x "$root/bin/gh" "$ANDROID_HOME/build-tools/35.0.0/"*
must_fail() {
  rm -f "$root/mutated"
  if "$@" > "$root/log" 2>&1; then cat "$root/log"; echo "Expected failure"; exit 1; fi
  test ! -f "$root/mutated"
}
must_fail env APPROVE_PUBLICATION=false bash "$publisher"
must_fail env DISTRIBUTION_CONFIRMED=false bash "$publisher"
must_fail env DEVICE_VALIDATED=false bash "$publisher"
must_fail env GITHUB_REF=refs/heads/other bash "$publisher"
must_fail env GITHUB_EVENT_NAME=push bash "$publisher"
must_fail env TAG=invalid bash "$publisher"
printf 'corrupt' > "$root/candidate.apk"
must_fail bash "$publisher"
printf 'candidate apk' > "$root/candidate.apk"
bash "$publisher"
test -f "$root/mutated"
grep -q 'RJ UPDATE' "$GITHUB_STEP_SUMMARY"
printf 'Publisher mock integration: refusal scenarios and approved publication passed.\n'
