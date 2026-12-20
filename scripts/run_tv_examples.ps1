$ErrorActionPreference = "Stop"

mvn -q -DskipTests package
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

mvn -q dependency:build-classpath "-Dmdep.outputFile=target/tv-classpath.txt"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$classPath = "target/classes;" + (Get-Content "target/tv-classpath.txt" -Raw).Trim()

& java -cp $classPath TV.TranslationValidationMain "tv_examples/add_zero_before.ir" "tv_examples/add_zero_after.ir"
if ($LASTEXITCODE -ne 0) { throw "The add-zero validation example failed." }

& java -cp $classPath TV.TranslationValidationMain "tv_examples/fold_constant_before.ir" "tv_examples/fold_constant_after.ir"
if ($LASTEXITCODE -ne 0) { throw "The constant-folding validation example failed." }

& java -cp $classPath TV.TranslationValidationMain "tv_examples/incorrect_before.ir" "tv_examples/incorrect_after.ir"
if ($LASTEXITCODE -ne 1) { throw "The incorrect rewrite was not rejected by Z3." }

Write-Output "All Translation Validation examples passed."
