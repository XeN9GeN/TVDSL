& (Join-Path $PSScriptRoot "run_single_test.ps1") -Name "gcd_euclid" -Invocation 'Class.forName("FunnyProgram").getMethod("main", int.class, int.class).invoke(null, 1071, 462)' -Expected "21"
