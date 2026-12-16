
[CmdletBinding()]
param(
    [ValidateSet('USER', 'ADMIN')]
    [string]$Role = 'USER',
    [string]$Username = '',
    [int]$ExpiresInMinutes = 60,
    [string]$Issuer = 'https://auth.scm-4134.example.com',
    [string]$Audience = 'scm-4134-api'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrEmpty($env:JWT_SECRET)) {
    throw 'Set the JWT_SECRET environment variable first (the same value the service uses).'
}
if ([string]::IsNullOrEmpty($Username)) {
    $Username = if ($Role -eq 'ADMIN') { 'dummy-admin' } else { 'dummy-user' }
}

function ConvertTo-Base64Url([byte[]]$Bytes) {
    [Convert]::ToBase64String($Bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

$issuedAt = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$header = [ordered]@{ alg = 'HS256'; typ = 'JWT' } | ConvertTo-Json -Compress
$claims = [ordered]@{
    iss   = $Issuer
    aud   = $Audience
    sub   = $Username
    roles = @($Role)
    iat   = $issuedAt
    exp   = $issuedAt + ($ExpiresInMinutes * 60)
} | ConvertTo-Json -Compress

$headerPart = ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes($header))
$claimsPart = ConvertTo-Base64Url ([Text.Encoding]::UTF8.GetBytes($claims))
$unsigned = "${headerPart}.${claimsPart}"

$hmac = New-Object System.Security.Cryptography.HMACSHA256
$hmac.Key = [Text.Encoding]::UTF8.GetBytes($env:JWT_SECRET)
$signature = ConvertTo-Base64Url ($hmac.ComputeHash([Text.Encoding]::UTF8.GetBytes($unsigned)))

Write-Output "${unsigned}.${signature}"