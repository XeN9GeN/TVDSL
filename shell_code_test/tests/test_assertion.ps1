& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "assertion" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 6)' -Expected "12"
