param([string]$Jdk = '', [string]$AndroidJar = '')
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$AndroidJar = Resolve-FiskentraAndroidJar $AndroidJar
$repo = Split-Path $PSScriptRoot -Parent
$output = Join-Path $repo 'build\fishing-day-store-tests'
$json = Join-Path $repo 'build\test-deps\json-20240303.jar'
if (-not (Test-Path -LiteralPath $json)) { throw 'Run Test-RoutingParser.ps1 to prepare the JSON test dependency.' }
New-Item -ItemType Directory -Force -Path $output | Out-Null
$source = Join-Path $repo 'app\src\main\java\com\fiskentra\app'
$files = @('data\FishingDayStore.java','model\FishingDay.java','model\TripBiteScores.java','model\BiteScores.java','model\WeatherSnapshot.java') |
    ForEach-Object { Join-Path $source $_ }
& (Join-Path $Jdk 'bin\javac.exe') -encoding UTF-8 -cp "$json;$AndroidJar" -d $output $files (Join-Path $repo 'tests\FishingDayStoreTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Fishing-day store compilation failed' }
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.data.FishingDayStoreTest
if ($LASTEXITCODE -ne 0) { throw 'Fishing-day store tests failed' }
