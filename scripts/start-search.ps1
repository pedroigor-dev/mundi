$ErrorActionPreference = 'Stop'
$mundiSearchDirectory = Join-Path $PSScriptRoot '../search'
$mundiSecretFile = Join-Path $mundiSearchDirectory '.env'
if (-not (Test-Path -LiteralPath $mundiSecretFile)) {
    $mundiRandomBytes = New-Object byte[] 32
    $mundiRandom = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $mundiRandom.GetBytes($mundiRandomBytes) } finally { $mundiRandom.Dispose() }
    $mundiSecret = [BitConverter]::ToString($mundiRandomBytes).Replace('-', '').ToLowerInvariant()
    Set-Content -LiteralPath $mundiSecretFile -Value "SEARXNG_SECRET=$mundiSecret" -Encoding ascii
}
& docker compose --project-directory $mundiSearchDirectory -f (Join-Path $mundiSearchDirectory 'compose.yaml') up -d
if ($LASTEXITCODE -ne 0) { throw 'Não foi possível iniciar o buscador. Abra o Docker Desktop e tente novamente.' }
Write-Output 'SearXNG local: http://127.0.0.1:8088. Não exponha essa porta publicamente.'
