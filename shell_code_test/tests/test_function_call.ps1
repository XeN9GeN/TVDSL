& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "function_call" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 5)' -Expected "11"
