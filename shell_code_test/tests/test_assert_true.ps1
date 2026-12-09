& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "assert_true_test" -Invocation 'Class.forName("FunnyProgram").getMethod("main").invoke(null)' -Expected "42"
