# SPDX-License-Identifier: GPL-3.0-only
# Run interactively. The new password is entered twice into keytool, never a shell argument.
param([Parameter(Mandatory=$true)][string]$Destination,
      [string]$KeyDir=(Join-Path $env:LOCALAPPDATA 'KadrSigning'))
$ErrorActionPreference='Stop'
$full=$ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Destination)
$repo=(Resolve-Path "$PSScriptRoot\..").Path
if($full.StartsWith($repo+'\',[StringComparison]::OrdinalIgnoreCase) -or (Test-Path -LiteralPath $full)){
    throw 'Use a new path outside the source tree'
}
$secret=(Get-Content -Raw -LiteralPath "$KeyDir\pass.dpapi").Trim() | ConvertTo-SecureString
$keytool=Join-Path $env:JAVA_HOME 'bin\keytool.exe'
try {
    $env:KADR_RELEASE_PASS=[System.Net.NetworkCredential]::new('',$secret).Password
    & $keytool -importkeystore -srckeystore "$KeyDir\stable.p12" -srcstorepass:env KADR_RELEASE_PASS -srcstoretype PKCS12 -srcalias kadr -destkeystore $full -deststoretype PKCS12
    if($LASTEXITCODE -or !(Test-Path -LiteralPath $full -PathType Leaf)){throw 'Backup export failed'}
} finally {
    Remove-Item Env:KADR_RELEASE_PASS -ErrorAction SilentlyContinue
    $secret.Dispose()
}
& $keytool -list -keystore $full -alias kadr
if($LASTEXITCODE){throw 'Check the backup password'}
