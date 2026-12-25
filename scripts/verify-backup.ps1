# SPDX-License-Identifier: GPL-3.0-only
# Windows. Confirm possession of the signing key without persisting it or signing an APK.
[CmdletBinding(DefaultParameterSetName='Portable')]
param(
    [Parameter(Mandatory)][string]$CertificateSHA256,
    [Parameter(Mandatory,ParameterSetName='Portable')][string]$Backup,
    [Parameter(Mandatory,ParameterSetName='Profile')][string]$KeyDir
)
$ErrorActionPreference='Stop'
$expected=$CertificateSHA256.Replace(':','').ToLowerInvariant()
if($expected -notmatch '^[a-f0-9]{64}$'){throw 'Invalid certificate fingerprint'}
if($PSCmdlet.ParameterSetName -eq 'Profile'){
    $Backup=Join-Path $KeyDir 'stable.p12'
    $password=(Get-Content -Raw -LiteralPath (Join-Path $KeyDir 'pass.dpapi')).Trim() | ConvertTo-SecureString
}else{
    $password=Read-Host 'Password for the backup' -AsSecureString
}
try{
    $path=(Resolve-Path -LiteralPath $Backup).ProviderPath
    $cert=[System.Security.Cryptography.X509Certificates.X509Certificate2]::new(
        $path,$password,[System.Security.Cryptography.X509Certificates.X509KeyStorageFlags]::EphemeralKeySet)
    $hash=[System.Security.Cryptography.HashAlgorithmName]::SHA256
    if($cert.GetCertHashString($hash) -ne $expected){throw 'Unexpected certificate'}
    $private=[System.Security.Cryptography.X509Certificates.RSACertificateExtensions]::GetRSAPrivateKey($cert)
    $public=[System.Security.Cryptography.X509Certificates.RSACertificateExtensions]::GetRSAPublicKey($cert)
    if(!$private -or !$public){throw 'RSA signing key required'}
    $rng=[System.Security.Cryptography.RandomNumberGenerator]::Create()
    $challenge=[byte[]]::new(32)
    $rng.GetBytes($challenge)
    $padding=[System.Security.Cryptography.RSASignaturePadding]::Pkcs1
    $signature=$private.SignData($challenge,$hash,$padding)
    if(!$public.VerifyData($challenge,$signature,$hash,$padding)){throw 'Signature mismatch'}
    Write-Output 'Verified the certificate fingerprint and a fresh in-memory signature.'
}finally{
    foreach($item in @($rng,$private,$public,$cert,$password)){
        if($null -ne $item){$item.Dispose()}
    }
}
