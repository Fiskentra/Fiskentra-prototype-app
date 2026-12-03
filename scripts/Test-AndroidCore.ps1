param([string]$Jdk = '')
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Android-Environment.ps1')
$Jdk = Resolve-FiskentraJdk $Jdk
$repo = Split-Path $PSScriptRoot -Parent
$output = Join-Path $repo 'build\recovery-checks'
New-Item -ItemType Directory -Force -Path $output | Out-Null
# Prepare the existing shared test dependency before the suites that use it.
$scripts = @((Join-Path $PSScriptRoot 'Test-RoutingParser.ps1'))
$scripts += Get-ChildItem -LiteralPath $PSScriptRoot -Filter 'Test-*.ps1' -File |
    Where-Object { $_.Name -notin @('Test-AndroidCore.ps1', 'Test-RoutingParser.ps1') } |
    Sort-Object Name | ForEach-Object FullName
# Run each suite in its own PowerShell process and judge it by exit code. In-process,
# Windows PowerShell 5.1 turns javac's harmless stderr notes ("Note: ... deprecated API")
# into terminating errors under 'Stop', which reported passing suites as FAIL.
$shell = (Get-Process -Id $PID).Path
$results = foreach ($script in $scripts) {
    $name = [IO.Path]::GetFileNameWithoutExtension($script)
    $log = Join-Path $output "$name.log"
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & $shell -NoProfile -ExecutionPolicy Bypass -File $script -Jdk $Jdk *> $log
        $code = $LASTEXITCODE
    } finally { $ErrorActionPreference = $previous }
    if ($code -eq 0) {
        [pscustomobject]@{ Test = $name; Result = 'PASS'; Error = $null }
    } else {
        $tail = @(Get-Content -LiteralPath $log -ErrorAction SilentlyContinue |
            Where-Object { $_.Trim() -and $_ -notmatch '(^|: )Note: |^At |char:\d+$|^\s*[+~]' } | Select-Object -Last 3) -join ' | '
        [pscustomobject]@{ Test = $name; Result = 'FAIL'; Error = "exit $code. $tail" }
    }
}
$results | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $output 'results.json') -Encoding utf8
$results | Format-Table -AutoSize
if (@($results | Where-Object Result -eq 'FAIL').Count -gt 0) { throw 'Android core checks failed. See build/recovery-checks/results.json and per-suite logs.' }
