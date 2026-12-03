param([Parameter(Mandatory=$true)][string]$Serial)
$ErrorActionPreference='Stop'
$driver=Join-Path $PSScriptRoot 'Invoke-FiskentraDevice.ps1'
function Assert-Screen([bool]$Map,[string]$Description) {
    $snapshot=(& $driver -Serial $Serial -Action Snapshot | ConvertFrom-Json)
    $isMap=@($snapshot | Where-Object { $_.description -eq 'Map layers and tools' }).Count -eq 1
    $isForecast=@($snapshot | Where-Object { $_.text -ceq 'Forecast' }).Count -gt 0
    if(($Map -and -not $isMap) -or (-not $Map -and -not $isForecast)){throw "FAIL: $Description"}
    Write-Output "PASS: $Description"
}
$snapshot=(& $driver -Serial $Serial -Action Snapshot | ConvertFrom-Json)
$map=$snapshot | Where-Object { $_.description -eq 'Google Map' } | Select-Object -First 1
$tools=$snapshot | Where-Object { $_.description -eq 'Map layers and tools' } | Select-Object -First 1
if(-not $map -or -not $tools){throw 'Open the field map before running the weather swipe checks.'}
$mapRect=[regex]::Matches($map.bounds,'\d+') | ForEach-Object {[int]$_.Value}
$toolRect=[regex]::Matches($tools.bounds,'\d+') | ForEach-Object {[int]$_.Value}
# The tools button is 48 dp wide, matching the page-switch region on the map.
$edgeOffset=[int](0.75*($toolRect[2]-$toolRect[0]))
$left=$mapRect[0]+$edgeOffset
$right=$mapRect[2]-$edgeOffset
$center=[int](0.5*($mapRect[0]+$mapRect[2]))
$y=[int](0.5*($mapRect[1]+$mapRect[3]))
Assert-Screen $true 'Map is open'
& $driver -Serial $Serial -Action Swipe -X $right -Y $y -EndX $left -EndY $y
Assert-Screen $false 'Map left edge swipe opens forecast'
& $driver -Serial $Serial -Action Swipe -X $left -Y $y -EndX $right -EndY $y
Assert-Screen $true 'Forecast right swipe opens map'
& $driver -Serial $Serial -Action Swipe -X $left -Y $y -EndX $right -EndY $y
Assert-Screen $false 'Map right edge swipe opens forecast'
& $driver -Serial $Serial -Action Swipe -X $right -Y $y -EndX $left -EndY $y
Assert-Screen $true 'Forecast left swipe opens map'
& $driver -Serial $Serial -Action Swipe -X $center -Y $y -EndX $right -EndY $y
Assert-Screen $true 'Dragging the map body keeps the map open'
foreach($label in @('Map layers and tools','TOOLS','Map workspace','Weather & forecast')){
    & $driver -Serial $Serial -Action Tap -Label $label
}
Assert-Screen $false 'Map workspace menu opens weather'
