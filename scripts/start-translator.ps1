param([switch]$Setup)
$ErrorActionPreference = 'Stop'
$mundiRoot = Split-Path $PSScriptRoot -Parent
$mundiPython = Join-Path $mundiRoot '.venv-translation/Scripts/python.exe'
Push-Location $mundiRoot
try {
    if ($Setup) {
        if (-not (Test-Path -LiteralPath $mundiPython)) {
            & python -m venv .venv-translation
            if ($LASTEXITCODE -ne 0) { throw 'Não foi possível criar o ambiente Python.' }
        }
        & $mundiPython -m pip install -r translation/requirements.txt
        if ($LASTEXITCODE -ne 0) { throw 'Falha ao instalar as dependências de tradução.' }
        & $mundiPython translation/setup.py
        if ($LASTEXITCODE -ne 0) { throw 'Falha ao verificar os modelos de tradução.' }
    } else {
        if (-not (Test-Path -LiteralPath $mundiPython)) {
            throw 'Execute npm run setup:translation primeiro (Python 3.12 necessário).'
        }
        & $mundiPython translation/server.py
        exit $LASTEXITCODE
    }
} finally {
    Pop-Location
}
