& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "nested_calls" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 4)' -Expected "11"
