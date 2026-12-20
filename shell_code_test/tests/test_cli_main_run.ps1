$ErrorActionPreference = "Stop"
$testsDirectory = $PSScriptRoot
$shellDirectory = Split-Path -Parent $testsDirectory
$repositoryRoot = Split-Path -Parent $shellDirectory
$sourceFile = Join-Path $testsDirectory "cli_main_run.funny"
$generatedDirectory = Join-Path $repositoryRoot "output\cli_main_run"
$resultDirectory = Join-Path $shellDirectory "cli_main_run_test"

Push-Location $repositoryRoot
try {
    if (!(Test-Path "target/classes/Main.class")) {
        throw "Main.class not found. Run mvn package from the repository root."
    }
    if (!(Test-Path -LiteralPath $sourceFile)) {
        throw "Test source file not found: $sourceFile"
    }

    if (Test-Path $generatedDirectory) {
        Remove-Item -LiteralPath $generatedDirectory -Recurse -Force
    }
    if (Test-Path $resultDirectory) {
        Remove-Item -LiteralPath $resultDirectory -Recurse -Force
    }
    New-Item -ItemType Directory -Path $resultDirectory -Force | Out-Null

    $classpathFile = Join-Path $repositoryRoot "target\dependency-classpath.txt"
    & mvn -q dependency:build-classpath "-Dmdep.outputFile=$classpathFile"
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to build dependency classpath."
    }

    $dependencies = (Get-Content -LiteralPath $classpathFile -Raw).Trim()
    $javaClasspath = "target/classes;$dependencies"

    $output = & java -cp $javaClasspath Main $sourceFile --show=none --run --entry=main "--args=10;[1,2,3]" 2>&1
    $exitCode = $LASTEXITCODE
    $outputText = ($output | ForEach-Object { "$_" }) -join [Environment]::NewLine

    [System.IO.File]::WriteAllText(
        (Join-Path $resultDirectory "main_run_output.txt"),
        $outputText,
        [System.Text.UTF8Encoding]::new($false)
    )

    if ($exitCode -ne 0) {
        throw "Main --run exited with code $exitCode. See cli_main_run_test/main_run_output.txt."
    }
    if ($outputText -notmatch '(?m)^.*:\s*12\s*$') {
        throw "Expected Main --run to print result 12. See cli_main_run_test/main_run_output.txt."
    }
    if (!(Test-Path (Join-Path $generatedDirectory "FunnyProgram.class"))) {
        throw "Main --run did not generate FunnyProgram.class."
    }

    Copy-Item -LiteralPath $sourceFile -Destination (Join-Path $resultDirectory "source.funny")
    Write-Output "cli_main_run: PASS (result=12)"
}
catch {
    Write-Output ("FAILED: cli_main_run - " + $_.Exception.Message)
    exit 1
}
finally {
    Pop-Location
}
