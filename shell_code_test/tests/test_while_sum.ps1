& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "while_sum" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 5)' -Expected "10"
