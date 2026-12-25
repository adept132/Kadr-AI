# SPDX-License-Identifier: GPL-3.0-only
# PowerShell 7 on Windows. This key signs catalog data only.
param([Parameter(Mandatory)][string]$OutputFile,
      [string]$InputFile=(Join-Path $PSScriptRoot '../catalog/models.json'),
      [string]$KeyDir=(Join-Path $env:LOCALAPPDATA 'KadrSigning'),
      [switch]$Initialize)
$ErrorActionPreference='Stop'
if(!$IsWindows){throw 'Requires Windows DPAPI and PowerShell 7'}
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$dir=[IO.Path]::GetFullPath($KeyDir)
if($dir -eq $root -or $dir.StartsWith($root+'\',[StringComparison]::OrdinalIgnoreCase)){throw 'Use a private folder outside the checkout'}
$key=Join-Path $dir 'catalog-v1.dpapi'
$public=Join-Path $root 'catalog/public.der.b64'
$rsa=[System.Security.Cryptography.RSA]::Create(3072)
$scope=[System.Security.Cryptography.DataProtectionScope]::CurrentUser
try{
    if($Initialize){
        if((Test-Path -LiteralPath $key) -or (Test-Path -LiteralPath $public)){throw 'Existing trust key. Initialization cancelled.'}
        [IO.Directory]::CreateDirectory($dir)|Out-Null
        $raw=$rsa.ExportPkcs8PrivateKey()
        $encrypted=[System.Security.Cryptography.ProtectedData]::Protect($raw,$null,$scope)
        $stream=[IO.File]::Open($key,[IO.FileMode]::CreateNew)
        try{$stream.Write($encrypted)}finally{$stream.Dispose()}
        [IO.File]::WriteAllText($public,[Convert]::ToBase64String($rsa.ExportSubjectPublicKeyInfo())+[char]10)
    }else{
        $raw=[System.Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($key),$null,$scope)
        $read=0
        $rsa.ImportPkcs8PrivateKey($raw,[ref]$read)
    }
    if([Convert]::ToBase64String($rsa.ExportSubjectPublicKeyInfo()) -cne [IO.File]::ReadAllText($public).Trim()){throw 'Wrong catalog signing key'}
    $payload=[IO.File]::ReadAllBytes([IO.Path]::GetFullPath($InputFile))
    $sig=$rsa.SignData($payload,[Security.Cryptography.HashAlgorithmName]::SHA256,[Security.Cryptography.RSASignaturePadding]::Pkcs1)
    $data=[Convert]::ToBase64String($sig)+[char]10+[Convert]::ToBase64String($payload)+[char]10
    $dest=[IO.File]::Open([IO.Path]::GetFullPath($OutputFile),[IO.FileMode]::CreateNew)
    try{$dest.Write([Text.Encoding]::ASCII.GetBytes($data))}finally{$dest.Dispose()}
}finally{
    if($raw){[Array]::Clear($raw,0,$raw.Length)}
    $rsa.Dispose()
}
