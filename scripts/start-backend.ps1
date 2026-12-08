param([ValidateSet('run', 'test')][string]$Action = 'run')

$ErrorActionPreference = 'Stop'
$mundiJava = (Get-Command java -ErrorAction Stop).Source
$mundiJavaHome = Split-Path (Split-Path $mundiJava -Parent) -Parent
if (-not (Test-Path (Join-Path $mundiJavaHome 'bin/javac.exe'))) {
    throw 'Instale um JDK 21 ou superior e coloque seu diretório bin no PATH.'
}
$env:JAVA_HOME = $mundiJavaHome
Push-Location (Join-Path $PSScriptRoot '../backend')
try {
    if ($Action -eq 'test') {
        & ./mvnw.cmd -B -ntp test
    } else {
        & ./mvnw.cmd -B -ntp spring-boot:run
    }
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
