# Ejecutar desde la carpeta del proyecto: powershell -ExecutionPolicy Bypass -File .\iniciar.ps1
# No guarda contraseñas en archivos.
$ErrorActionPreference = 'Stop'
$java21 = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot'
if (Test-Path "$java21\bin\java.exe") {
  $env:JAVA_HOME = $java21
  $env:Path = "$java21\bin;$env:Path"
}
$segura = Read-Host 'Contraseña de SQL Server (ventas_app)' -AsSecureString
$env:VENTAS_DB_PASSWORD = [System.Net.NetworkCredential]::new('', $segura).Password
Remove-Variable segura
Write-Host 'Java actual:'
java -version
Write-Host 'Iniciando Spring Boot en http://127.0.0.1:8080'

# Activar inteligencia artificial local
$env:VENTAS_IA_PROVIDER = "ollama"
$env:VENTAS_IA_MODEL = "llama3.2:1b"

Write-Host "Proveedor IA: $env:VENTAS_IA_PROVIDER"
Write-Host "Modelo IA: $env:VENTAS_IA_MODEL"
& .\mvnw.cmd spring-boot:run
