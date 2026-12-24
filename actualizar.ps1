# Sube la versión, compila la release y copia el APK a la raíz.
#   .\actualizar.ps1                 1.0.0 -> 1.0.1  (correcciones)
#   .\actualizar.ps1 -Tipo menor     1.0.1 -> 1.1.0  (funciones nuevas)
#   .\actualizar.ps1 -Tipo mayor     1.1.0 -> 2.0.0  (cambios grandes)
#   .\actualizar.ps1 -Tipo ninguno   compila sin cambiar la versión
param([ValidateSet("parche", "menor", "mayor", "ninguno")][string]$Tipo = "parche")

$archivo = Join-Path $PSScriptRoot "version.properties"
$anterior = [IO.File]::ReadAllText($archivo)
if ($anterior -notmatch "VERSION_NAME=(\d+)\.(\d+)\.(\d+)") { throw "version.properties no es valido" }
$x = [int]$Matches[1]; $y = [int]$Matches[2]; $z = [int]$Matches[3]
if ($anterior -notmatch "VERSION_CODE=(\d+)") { throw "version.properties no es valido" }
$codigo = [int]$Matches[1]
switch ($Tipo) {
    "parche" { $z++ }
    "menor"  { $y++; $z = 0 }
    "mayor"  { $x++; $y = 0; $z = 0 }
}
if ($Tipo -ne "ninguno") { $codigo++ }
[IO.File]::WriteAllText($archivo, "VERSION_NAME=$x.$y.$z`nVERSION_CODE=$codigo`n")

if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr" }
& (Join-Path $PSScriptRoot "gradlew.bat") -p $PSScriptRoot :app:assembleRelease --console=plain --no-daemon "-Pkotlin.compiler.execution.strategy=in-process"
if ($LASTEXITCODE -ne 0) {
    [IO.File]::WriteAllText($archivo, $anterior) # si no compila, la version no cambia
    Write-Output "ERROR: no compilo; la version sigue como estaba"
    exit 1
}
Copy-Item (Join-Path $PSScriptRoot "app\build\outputs\apk\release\app-release.apk") (Join-Path $PSScriptRoot "Car Media Pro.apk") -Force
Write-Output "OK: Car Media Pro $x.$y.$z (codigo $codigo)"
