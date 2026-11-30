$ErrorActionPreference = "Stop"
$testsDirectory = Join-Path $PSScriptRoot "tests"
$testScripts = @(Get-ChildItem -LiteralPath $testsDirectory -Filter "test_*.ps1" -File | Sort-Object Name)
if ($testScripts.Count -eq 0) { throw "В tests нет test_*.ps1" }
$failed = [System.Collections.Generic.List[string]]::new()
foreach ($testScript in $testScripts) {
    & $testScript.FullName
    if ($LASTEXITCODE -ne 0) { $failed.Add($testScript.BaseName) }
}
if ($failed.Count -gt 0) {
    Write-Output ("FAILED TESTS: " + ($failed -join ", "))
    exit 1
}
