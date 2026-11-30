$ErrorActionPreference = "Stop"
$testsDirectory = Join-Path $PSScriptRoot "tests"
$testScripts = @(Get-ChildItem -LiteralPath $testsDirectory -Filter "test_*.ps1" -File | Sort-Object Name)
if ($testScripts.Count -eq 0) { throw "No test_*.ps1 files found in tests." }

$failed = [System.Collections.Generic.List[string]]::new()
$powerShell = Get-Command pwsh.exe -ErrorAction SilentlyContinue
if (!$powerShell) { $powerShell = Get-Command powershell.exe -ErrorAction Stop }

foreach ($testScript in $testScripts) {
    & $powerShell.Source -NoProfile -ExecutionPolicy Bypass -File $testScript.FullName
    $testExitCode = $LASTEXITCODE
    if ($testExitCode -ne 0) {
        $failed.Add($testScript.BaseName)
    }
}

if ($failed.Count -gt 0) {
    Write-Output ("FAILED TESTS: " + ($failed -join ", "))
    exit 1
}
