param([string]$Jdk = '')
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$repo = Split-Path $PSScriptRoot -Parent
$output = Join-Path $repo 'build\cloud-sync-ledger-tests'
$json = Join-Path $repo 'build\test-deps\json-20240303.jar'
if (-not (Test-Path -LiteralPath $json)) { throw 'Run Test-RoutingParser.ps1 to prepare the shared JSON test dependency.' }
New-Item -ItemType Directory -Force -Path $output | Out-Null
$source = Join-Path $repo 'app\src\main\java\com\fiskentra\app'
$files = @('data\PointLedger.java', 'model\SavedPoint.java', 'model\BiteScores.java', 'model\WeatherSnapshot.java',
    'model\CatchDetails.java', 'model\CapturePolicy.java', 'model\LocationQualityPolicy.java',
    'backend\SyncResponsePolicy.java', 'backend\CloudPointCodec.java', 'backend\CloudSyncLedger.java') |
    ForEach-Object { Join-Path $source $_ }
& (Join-Path $Jdk 'bin\javac.exe') -encoding UTF-8 -cp $json -d $output $files (Join-Path $repo 'tests\CloudSyncLedgerTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Account sync ledger compilation failed' }
& (Join-Path $Jdk 'bin\java.exe') -cp "$output;$json" CloudSyncLedgerTest
if ($LASTEXITCODE -ne 0) { throw 'Account sync ledger tests failed' }
