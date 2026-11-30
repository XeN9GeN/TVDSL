& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "division" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 6)' -Expected "4"
