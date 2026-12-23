param(
    [string]$Jdk='',
    [string]$AndroidJar=''
)
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$AndroidJar = Resolve-FiskentraAndroidJar $AndroidJar
$repo=Split-Path $PSScriptRoot -Parent
$output=Join-Path $repo 'build\weather-wind-cache-tests'
$json=Join-Path $repo 'build\test-deps\json-20240303.jar'
if(-not (Test-Path -LiteralPath $json)){throw 'Run Test-RoutingParser.ps1 to prepare the shared JSON test dependency'}
if(-not (Test-Path -LiteralPath $AndroidJar)){throw 'Pass -AndroidJar with the installed Android SDK android.jar path'}
New-Item -ItemType Directory -Force -Path $output | Out-Null
$source=Join-Path $repo 'app\src\main\java\com\fiskentra\app'
$sources = @(
    (Join-Path $repo 'tests\weather\android\content\Context.java')
    (Join-Path $repo 'tests\weather\android\location\Location.java')
    (Join-Path $source 'model\FieldNavigation.java')
    (Join-Path $source 'model\WeatherSnapshot.java')
    (Join-Path $source 'model\ForecastDay.java')
    (Join-Path $source 'model\ForecastHour.java')
    (Join-Path $source 'model\WeatherForecast.java')
    (Join-Path $source 'model\MarineForecast.java')
    (Join-Path $source 'model\GeomagneticForecast.java')
    (Join-Path $source 'model\RiverForecast.java')
    (Join-Path $source 'model\WindLayerPolicy.java')
    (Join-Path $source 'weather\OpenMeteoForecast.java')
    (Join-Path $source 'weather\OpenMeteoMarine.java')
    (Join-Path $source 'weather\NoaaKp.java')
    (Join-Path $source 'weather\OpenMeteoFlood.java')
    (Join-Path $source 'weather\FishingAdvisor.java')
    (Join-Path $source 'weather\BiteOutlook.java')
    (Join-Path $source 'weather\SeaSeason.java')
    (Join-Path $source 'weather\WaterMovement.java')
    (Join-Path $source 'weather\CatchOutlook.java')
    (Join-Path $source 'weather\TripOutlook.java')
    (Join-Path $source 'model\TripBiteScores.java')
    (Join-Path $source 'model\BiteScores.java')
    (Join-Path $source 'weather\PressureTrend.java')
    (Join-Path $source 'weather\MoonCalc.java')
    (Join-Path $source 'weather\SunCalc.java')
    (Join-Path $source 'weather\PressureUnit.java')
    (Join-Path $source 'weather\WindUnit.java')
    (Join-Path $source 'weather\WaterTemperature.java')
    (Join-Path $source 'weather\WeatherClient.java')
    (Join-Path $source 'weather\PastWeather.java')
    (Join-Path $source 'weather\WindField.java')
    (Join-Path $source 'model\FishingDay.java')
    (Join-Path $source 'model\SavedPoint.java')
    (Join-Path $source 'model\CatchDetails.java')
    (Join-Path $source 'weather\ChartViewport.java')
    (Join-Path $source 'weather\ChartData.java')
    (Join-Path $source 'weather\ChartLevels.java')
    (Join-Path $source 'weather\ChartHistory.java')
    (Join-Path $source 'weather\ChartRequests.java')
    (Join-Path $repo 'tests\WeatherWindCacheTest.java')
    (Join-Path $repo 'tests\OpenMeteoForecastTest.java')
    (Join-Path $repo 'tests\FishingAdvisorTest.java')
    (Join-Path $repo 'tests\BiteOutlookTest.java')
    (Join-Path $repo 'tests\WaterMovementTest.java')
    (Join-Path $repo 'tests\CatchOutlookTest.java')
    (Join-Path $repo 'tests\PressureTrendTest.java')
    (Join-Path $repo 'tests\MoonCalcTest.java')
    (Join-Path $repo 'tests\PressureUnitTest.java')
    (Join-Path $repo 'tests\WindUnitTest.java')
    (Join-Path $repo 'tests\WaterTemperatureTest.java')
    (Join-Path $repo 'tests\MarineForecastTest.java')
    (Join-Path $repo 'tests\SunCalcTest.java')
    (Join-Path $repo 'tests\GeomagneticTest.java')
    (Join-Path $repo 'tests\RiverForecastTest.java')
    (Join-Path $repo 'tests\ChartViewportTest.java')
    (Join-Path $repo 'tests\ChartHistoryTest.java')
)
& (Join-Path $Jdk 'bin\javac.exe') -encoding UTF-8 -cp "$json;$AndroidJar" -d $output @sources
if($LASTEXITCODE -ne 0){throw 'Weather wind cache compilation failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" WeatherWindCacheTest
if($LASTEXITCODE -ne 0){throw 'Weather wind cache tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.OpenMeteoForecastTest
if($LASTEXITCODE -ne 0){throw 'Forecast tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.FishingAdvisorTest
if($LASTEXITCODE -ne 0){throw 'Weather planning guidance tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.BiteOutlookTest
if($LASTEXITCODE -ne 0){throw 'Bite outlook tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.WaterMovementTest
if($LASTEXITCODE -ne 0){throw 'Water movement tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.CatchOutlookTest
if($LASTEXITCODE -ne 0){throw 'Catch outlook tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.PressureTrendTest
if($LASTEXITCODE -ne 0){throw 'Pressure trend tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.MoonCalcTest
if($LASTEXITCODE -ne 0){throw 'Moon tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.PressureUnitTest
if($LASTEXITCODE -ne 0){throw 'Pressure unit tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.WindUnitTest
if($LASTEXITCODE -ne 0){throw 'Wind unit tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.WaterTemperatureTest
if($LASTEXITCODE -ne 0){throw 'Water temperature tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.MarineForecastTest
if($LASTEXITCODE -ne 0){throw 'Marine forecast tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.SunCalcTest
if($LASTEXITCODE -ne 0){throw 'Sun tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.GeomagneticTest
if($LASTEXITCODE -ne 0){throw 'Geomagnetic tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.RiverForecastTest
if($LASTEXITCODE -ne 0){throw 'River tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.ChartViewportTest
if($LASTEXITCODE -ne 0){throw 'Chart zoom tests failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json;$AndroidJar" com.fiskentra.app.weather.ChartHistoryTest
if($LASTEXITCODE -ne 0){throw 'Chart history tests failed'}
