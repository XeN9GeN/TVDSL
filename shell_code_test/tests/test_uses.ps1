& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "uses_test" -Invocation 'Class.forName("FunnyProgram").getMethod("main").invoke(null)' -Expected "42"

$flags = & javap -v -classpath (Join-Path (Split-Path -Parent $PSScriptRoot) "uses_test_test") FunnyProgram 2>&1
if ($LASTEXITCODE -ne 0 -or ($flags -join "`n") -notmatch "ACC_FINAL") {
    throw "Generated FunnyProgram class does not have ACC_FINAL."
}
Write-Output "CLASS_FLAGS=PASS (ACC_FINAL)"
