
[CmdletBinding()]
param(
    [ValidateSet('USER', 'ADMIN')]
    [string]$Role = 'USER',

    [string]$Username = '',

    [ValidateRange(1, 1440)]
    [int]$ExpiresInMinutes = 60,

    [string]$Issuer = 'https://auth.scm-4134.example.com',

    [string]$Audience = 'scm-4134-api'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

# Load the shared JWT secret from the project root.
$projectRoot = Split-Path $PSScriptRoot -Parent
$secretPath = Join-Path $projectRoot '.jwt-secret'

if (-not (Test-Path $secretPath)) {
    throw "JWT secret file not found: $secretPath"
}

$env:JWT_SECRET = (Get-Content $secretPath -Raw).Trim()

if ([string]::IsNullOrWhiteSpace($env:JWT_SECRET)) {
    throw 'JWT_SECRET is empty.'
}

if ([string]::IsNullOrEmpty($Username)) {
    $Username = if ($Role -eq 'ADMIN') {
        'dummy-admin'
    } else {
        'dummy-user'
    }
}

function ConvertTo-Base64Url([byte[]]$Bytes) {
    [Convert]::ToBase64String($Bytes).
        TrimEnd('=').
        Replace('+', '-').
        Replace('/', '_')
}

$issuedAt = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()

$header = [ordered]@{
    alg = 'HS256'
    typ = 'JWT'
} | ConvertTo-Json -Compress

$claims = [ordered]@{
    iss   = $Issuer
    aud   = $Audience
    sub   = $Username
    roles = @($Role)
    iat   = $issuedAt
    exp   = $issuedAt + ($ExpiresInMinutes * 60)
} | ConvertTo-Json -Compress

$headerPart = ConvertTo-Base64Url (
    [Text.Encoding]::UTF8.GetBytes($header)
)

$claimsPart = ConvertTo-Base64Url (
    [Text.Encoding]::UTF8.GetBytes($claims)
)

$unsigned = "${headerPart}.${claimsPart}"

$hmac = [System.Security.Cryptography.HMACSHA256]::new()

try {
    $hmac.Key = [Text.Encoding]::UTF8.GetBytes($env:JWT_SECRET)

    $signature = ConvertTo-Base64Url (
        $hmac.ComputeHash(
            [Text.Encoding]::UTF8.GetBytes($unsigned)
        )
    )
}
finally {
    $hmac.Dispose()
}

Write-Output "${unsigned}.${signature}"
