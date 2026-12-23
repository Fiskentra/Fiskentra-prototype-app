param([string]$Jdk = '')
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$repo = Split-Path $PSScriptRoot -Parent
$output = Join-Path $repo 'build\wind-field-tests'
$json = Join-Path $repo 'build\test-deps\json-20240303.jar'
if (-not (Test-Path -LiteralPath $json)) { throw 'Run Test-RoutingParser.ps1 to prepare the JSON test dependency.' }
New-Item -ItemType Directory -Force -Path $output | Out-Null
$source = Join-Path $repo 'app\src\main\java\com\fiskentra\app'
& (Join-Path $Jdk 'bin\javac.exe') -encoding UTF-8 -cp $json -d $output (Join-Path $source 'weather\WindField.java') (Join-Path $source 'model\WindLayerPolicy.java') (Join-Path $repo 'tests\WindFieldTest.java')
if ($LASTEXITCODE -ne 0) { throw 'WindField compilation failed' }
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json" com.fiskentra.app.weather.WindFieldTest
if ($LASTEXITCODE -ne 0) { throw 'WindField tests failed' }
