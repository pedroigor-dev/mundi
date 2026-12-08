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
        # INEP omits its intermediate certificate. Allow only its published CA issuer URL.
        # The downloaded chain must still validate against the JDK's trusted roots.
        $mundiTls = '-Dcom.sun.security.enableAIAcaIssuers=true -Dcom.sun.security.allowedAIALocations=http://secure.globalsign.com/cacert/rnpicpedugr46ovtlsca2025.crt'
        & ./mvnw.cmd -B -ntp "-Dspring-boot.run.jvmArguments=$mundiTls" spring-boot:run
    }
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
