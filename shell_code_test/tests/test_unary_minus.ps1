& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "unary_minus" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class).invoke(null, 3)' -Expected "7"
