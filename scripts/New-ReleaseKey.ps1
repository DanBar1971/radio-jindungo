[CmdletBinding()]
param([switch]$UploadExisting)
$ErrorActionPreference = 'Stop'
$repo = 'DanBar1971/radio-jindungo'
$dir = Join-Path $env:LOCALAPPDATA 'RadioJindungo\signing'
$key = Join-Path $dir 'radio-jindungo-release.p12'
$cert = Join-Path $dir 'radio-jindungo-public.der'
$alias = 'radio-jindungo'
Get-Command keytool -ErrorAction Stop | Out-Null
if ($UploadExisting) {
    Get-Command gh -ErrorAction Stop | Out-Null
    if (!(Test-Path -LiteralPath $key)) { throw 'No existing key. Run without -UploadExisting first.' }
    & gh auth status --hostname github.com
    if ($LASTEXITCODE -ne 0) { throw 'Authenticate gh first.' }
} else {
    if (Test-Path -LiteralPath $key) { throw 'Key already exists. Never overwrite it. Use -UploadExisting to reuse it.' }
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
}
$secure = Read-Host 'Keystore password (minimum 12 characters; save securely)' -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $env:RJ_TEMP_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    if ($env:RJ_TEMP_PASSWORD.Length -lt 12) { throw 'Password too short.' }
    if (!$UploadExisting) {
        & keytool -genkeypair -storetype PKCS12 -keystore $key -alias $alias -keyalg RSA -keysize 4096 -validity 36500 -dname 'CN=Radio Jindungo, O=Jindungo, C=PT' -storepass:env RJ_TEMP_PASSWORD -keypass:env RJ_TEMP_PASSWORD
        if ($LASTEXITCODE -ne 0) { throw 'Key generation failed; inspect local files before retrying.' }
    }
    & keytool -exportcert -storetype PKCS12 -keystore $key -alias $alias -storepass:env RJ_TEMP_PASSWORD -file $cert
    if ($LASTEXITCODE -ne 0) { throw 'Certificate verification failed.' }
    $fingerprint = (Get-FileHash -Algorithm SHA256 -LiteralPath $cert).Hash.ToLowerInvariant()
    Write-Host "Key file: $key"
    Write-Host "Public certificate SHA-256: $fingerprint"
    if ($UploadExisting) {
        $confirm = Read-Host 'Confirm backup exists and upload the existing key to this repository? Type YES'
        if ($confirm -cne 'YES') { throw 'Upload cancelled.' }
        $old = & gh variable get RJ_CERT_SHA256 --repo $repo 2>$null
        if ($LASTEXITCODE -eq 0 -and $old.Trim().ToLowerInvariant() -ne $fingerprint) { throw 'Existing fingerprint differs. Refusing key rotation.' }
        [Convert]::ToBase64String([IO.File]::ReadAllBytes($key)) | & gh secret set RJ_KEYSTORE_B64 --repo $repo
        if ($LASTEXITCODE -ne 0) { throw 'Keystore secret upload failed.' }
        $env:RJ_TEMP_PASSWORD | & gh secret set RJ_KEYSTORE_PASSWORD --repo $repo
        if ($LASTEXITCODE -ne 0) { throw 'Password secret upload failed.' }
        & gh variable set RJ_CERT_SHA256 --repo $repo --body $fingerprint
        if ($LASTEXITCODE -ne 0) { throw 'Fingerprint variable upload failed.' }
        Write-Host 'Signing configuration uploaded. No APK published.'
    } else {
        Write-Host 'Back up the key and password separately before uploading.'
    }
} finally {
    Remove-Item Env:\RJ_TEMP_PASSWORD -ErrorAction SilentlyContinue
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    $secure.Dispose()
}
