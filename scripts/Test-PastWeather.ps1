param([string]$Jdk = '', [string]$AndroidJar = '')
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$AndroidJar = Resolve-FiskentraAndroidJar $AndroidJar
$repo = Split-Path $PSScriptRoot -Parent
$output = Join-Path $repo 'build\past-weather-tests'
$json = Join-Path $repo 'build\test-deps\json-20240303.jar'
if (-not (Test-Path -LiteralPath $json)) { throw 'Run Test-RoutingParser.ps1 to prepare the JSON test dependency.' }
New-Item -ItemType Directory -Force -Path $output | Out-Null
$sources = @('FishingDay','SavedPoint','TripBiteScores','BiteScores','WeatherSnapshot','CatchDetails') |
    ForEach-Object { Join-Path $repo ('app\src\main\java\com\fiskentra\app\model\' + $_ + '.java') }
& (Join-Path $Jdk 'bin\javac.exe') -encoding UTF-8 -cp "$json;$AndroidJar" -d $output $sources (Join-Path $repo 'tests\PastWeatherTest.java'), (Join-Path $repo 'app\src\main\java\com\fiskentra\app\weather\PastWeather.java')
if ($LASTEXITCODE -ne 0) { throw 'PastWeather compilation failed' }
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.PastWeatherTest
if ($LASTEXITCODE -ne 0) { throw 'PastWeather tests failed' }
