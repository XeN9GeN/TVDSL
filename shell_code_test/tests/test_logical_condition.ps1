& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "logical_condition" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class, int.class).invoke(null, 2, 3)' -Expected "1"
