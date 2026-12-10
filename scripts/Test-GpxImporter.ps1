param([string]$Jdk='')
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$repo=Split-Path $PSScriptRoot -Parent
$output=Join-Path $repo 'build\gpx-importer-tests'
New-Item -ItemType Directory -Force -Path $output | Out-Null
$source=Join-Path $repo 'app\src\main\java\com\fiskentra\app\export'
& (Join-Path $Jdk 'bin\javac.exe') -encoding UTF-8 -d $output (Join-Path $source 'GpxImporter.java') (Join-Path $source 'GpxExporter.java') (Join-Path $repo 'tests\GpxImporterTest.java')
if($LASTEXITCODE -ne 0){throw 'GpxImporter compilation failed'}
& (Join-Path $Jdk 'bin\java.exe') -cp $output GpxImporterTest
if($LASTEXITCODE -ne 0){throw 'GpxImporter tests failed'}
