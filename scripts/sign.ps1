# SPDX-License-Identifier: GPL-3.0-only
# Run locally on a trusted checkout. No keystore or password is used by CI.
param(
  [Parameter(Mandatory=$true)][string]$Folder,
  [Parameter(Mandatory=$true)][string]$CertificateSHA256,
  [string]$KeyDir=(Join-Path $env:LOCALAPPDATA 'KadrSigning'),
  [string]$Alias='kadr'
)
$ErrorActionPreference = 'Stop'
$Folder=(Resolve-Path -LiteralPath $Folder).Path
$KeyDir=(Resolve-Path -LiteralPath $KeyDir).Path
$tools=Join-Path $env:ANDROID_HOME 'build-tools\35.0.0'
$java=Join-Path $env:JAVA_HOME 'bin\java.exe'
$signer=Join-Path $tools 'lib\apksigner.jar'
$expected=$CertificateSHA256.Replace(':','').ToLowerInvariant()
if($expected -notmatch '^[a-f0-9]{64}$'){throw 'Invalid fingerprint'}
$files=@(Get-ChildItem -LiteralPath $Folder -File -Filter 'Kadr-AI-*-UNSIGNED.apk')
if($files.Count -ne 1 -or $files[0].Name -notmatch '^Kadr-AI-(\d+\.\d+\.\d+)-UNSIGNED\.apk$'){throw 'Need one unsigned APK'}
$version=$Matches[1]
$inputAPK=$files[0].FullName
$outputAPK=Join-Path $Folder "Kadr-AI-$version.apk"
if(Test-Path -LiteralPath $outputAPK){throw 'Signed file already exists'}
$manifest=(& "$tools\aapt.exe" dump badging $inputAPK) -join [Environment]::NewLine
if($LASTEXITCODE -or !$manifest.StartsWith("package: name='app.kadrai.stable' ") -or
   !$manifest.Contains("versionName='$version'") -or $manifest.Contains('application-debuggable')){throw 'Unexpected APK'}
$hash=(Get-FileHash -LiteralPath $inputAPK).Hash.ToLowerInvariant()
if(!(Get-Content -LiteralPath "$Folder\SHA256SUMS").Contains("$hash  $($files[0].Name)")){throw 'Checksum mismatch'}
$pass=(Get-Content -Raw -LiteralPath "$KeyDir\pass.dpapi").Trim() | ConvertTo-SecureString
$tmp=Join-Path $Folder ([Guid]::NewGuid().ToString('N')+'.part')
try{
    $env:KADR_RELEASE_PASS=[System.Net.NetworkCredential]::new('',$pass).Password
    & $java -jar $signer sign --ks "$KeyDir\stable.p12" --ks-key-alias $Alias --ks-pass env:KADR_RELEASE_PASS --v4-signing-enabled false --out $tmp $inputAPK
    if($LASTEXITCODE){throw 'Signing failed'}
}finally{
    Remove-Item Env:KADR_RELEASE_PASS -ErrorAction SilentlyContinue
    $pass.Dispose()
}
$verified=& $java -jar $signer verify --verbose --print-certs $tmp
if($LASTEXITCODE -or !($verified -contains "Signer #1 certificate SHA-256 digest: $expected")){throw 'Wrong signer'}
Move-Item -LiteralPath $tmp -Destination $outputAPK
$digests=Get-ChildItem -LiteralPath $Folder -File | Where-Object { $_.Name -ne 'SHA256SUMS' -and $_.Name -notlike '*-UNSIGNED.apk' } | Sort-Object Name | ForEach-Object {
    (Get-FileHash -LiteralPath $_.FullName).Hash.ToLowerInvariant()+'  '+$_.Name
}
[IO.File]::WriteAllText("$Folder\SHA256SUMS",($digests -join [char]10)+[char]10,[Text.Encoding]::ASCII)
Write-Output "Verified signed APK $outputAPK. Keep the unsigned input out of release assets."
