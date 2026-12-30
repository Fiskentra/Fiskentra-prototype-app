param([string]$Jdk='')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$repo=Split-Path $PSScriptRoot -Parent
$output=Join-Path $repo 'build\map-policy-tests'
$json=Join-Path $repo 'build\test-deps\json-20240303.jar'
New-Item -ItemType Directory -Force -Path $output | Out-Null
$sources=@('MapCameraPolicy','MapScalePolicy','LocationQualityPolicy','MapFilterPolicy','PointMetadata','TripEventPolicy','FishingDay','TripBiteScores','FieldNavigation','SavedPoint','BiteScores','WeatherSnapshot','CatchDetails') | ForEach-Object { Join-Path $repo ('app\src\main\java\com\fiskentra\app\model\'+$_+'.java') }
& (Join-Path $Jdk 'bin\javac.exe') -encoding UTF-8 -cp $json -d $output $sources (Join-Path $repo 'tests\MapPoliciesTest.java')
if($LASTEXITCODE -ne 0){throw 'Map policy compilation failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp ($output+';'+$json) MapPoliciesTest
if($LASTEXITCODE -ne 0){throw 'Map policy tests failed'}
