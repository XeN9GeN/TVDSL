& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "nested_if" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class, int.class).invoke(null, 3, 9)' -Expected "6"
