& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "recursive_fibonacci" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 10)' -Expected "55"
