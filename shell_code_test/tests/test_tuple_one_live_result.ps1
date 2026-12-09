& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "tuple_one_live_result" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 5)' -Expected "16"
