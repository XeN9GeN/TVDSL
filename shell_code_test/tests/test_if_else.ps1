& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "if_else" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, -8)' -Expected "8"
