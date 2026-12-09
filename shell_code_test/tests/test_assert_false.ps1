& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "assert_false_test" -Invocation 'Class.forName("FunnyProgram").getMethod("main").invoke(null)' -Expected "THROW:java.lang.AssertionError"
