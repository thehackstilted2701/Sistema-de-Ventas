# Genera el Gradle Wrapper si Android Studio pide que instales/crees uno.
# Requiere Internet para descargar Gradle 8.9 desde el sitio oficial.
$ErrorActionPreference = 'Stop'
$base = Split-Path -Parent $MyInvocation.MyCommand.Path
$tmp = Join-Path $env:TEMP 'Proyecto5Gradle89'
New-Item -ItemType Directory -Force $tmp | Out-Null
$zip = Join-Path $tmp 'gradle-8.9-bin.zip'
if (!(Test-Path $zip)) {
  Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-8.9-bin.zip' -OutFile $zip
}
if (!(Test-Path (Join-Path $tmp 'gradle-8.9\bin\gradle.bat'))) {
  Expand-Archive -LiteralPath $zip -DestinationPath $tmp -Force
}
Push-Location $base
try {
  & (Join-Path $tmp 'gradle-8.9\bin\gradle.bat') wrapper --gradle-version 8.9
  Write-Host 'Gradle Wrapper creado. Abre android-app en Android Studio.'
} finally {Pop-Location}
