param([string]$Jdk='')
$ErrorActionPreference='Stop'
# Prepares the shared org.json test dependency used by the other Test-*.ps1 scripts.
# (Road routing was removed in 0.30.5; the file name is kept because those scripts refer to it.)
$repo=Split-Path $PSScriptRoot -Parent
$jar=Join-Path $repo 'build\test-deps\json-20240303.jar'
New-Item -ItemType Directory -Force -Path (Split-Path $jar) | Out-Null
if(-not (Test-Path $jar)) { Invoke-WebRequest 'https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar' -OutFile $jar }
Write-Output "PASS shared JSON test dependency ready"
