& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "arithmetic_precedence" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 4)' -Expected "10"
