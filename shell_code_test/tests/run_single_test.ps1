param(
    [Parameter(Mandatory = $true)][string]$Name,
    [Parameter(Mandatory = $true)][string]$Invocation,
    [Parameter(Mandatory = $true)][string]$Expected
)
$ErrorActionPreference = "Stop"
$testsDirectory = $PSScriptRoot
$shellDirectory = Split-Path -Parent $testsDirectory
$repositoryRoot = Split-Path -Parent $shellDirectory
$sourceFile = Join-Path $testsDirectory ($Name + ".funny")
$resultDirectory = Join-Path $shellDirectory ($Name + "_test")
$generatedDirectory = Join-Path $repositoryRoot ("output\" + $Name)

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
    Copy-Item -LiteralPath $sourceFile -Destination (Join-Path $resultDirectory "source.funny")

    $classpathFile = Join-Path $repositoryRoot "target\dependency-classpath.txt"

    & mvn -q dependency:build-classpath "-Dmdep.outputFile=$classpathFile"

    if ($LASTEXITCODE -ne 0) {
        throw "Failed to build dependency classpath"
    }

    $dependencies = (Get-Content $classpathFile -Raw).Trim()
    $javaClasspath = "target/classes;$dependencies"

    $compilerLog = Join-Path $resultDirectory "compiler_output.txt"

    & java -cp $javaClasspath Main $sourceFile --show=all *> $compilerLog


    $compileExitCode = $LASTEXITCODE
    if ($compileExitCode -ne 0) {
        throw "Funny compilation failed with exit code $compileExitCode. See compiler_output.txt."
    }

    if (!(Test-Path (Join-Path $generatedDirectory "FunnyProgram.class"))) {
        throw "FunnyProgram.class was not generated."
    }
    Copy-Item -Path (Join-Path $generatedDirectory "*") -Destination $resultDirectory -Recurse -Force

    $jshellFile = Join-Path $resultDirectory "runtime_test.jsh"
    $jshellLog = Join-Path $resultDirectory "runtime_output.txt"
    $jshellSource = @"
Object actual = $Invocation;
System.out.println("RESULT=" + actual);
if (!String.valueOf(actual).equals("$Expected")) {
    throw new AssertionError("Expected $Expected but got " + actual);
}
/exit
"@
    [System.IO.File]::WriteAllText(
            $jshellFile,
            $jshellSource,
            [System.Text.UTF8Encoding]::new($false)
    )

    & jshell --class-path $resultDirectory --feedback silent $jshellFile *> $jshellLog
    $runtimeExitCode = $LASTEXITCODE
    $runtimeText = Get-Content -LiteralPath $jshellLog -Raw -ErrorAction SilentlyContinue
    if ($runtimeExitCode -ne 0 -or $runtimeText -match "AssertionError|Exception|Error:") {
        throw "JVM runtime check failed. See runtime_output.txt."
    }

    $resultLine = Get-Content -LiteralPath $jshellLog |
            Where-Object { $_ -match "^RESULT=" } |
            Select-Object -Last 1
    if (!$resultLine) {
        throw "JShell did not return RESULT=. See runtime_output.txt."
    }

    if (Get-Command javap -ErrorAction SilentlyContinue) {
        & javap -classpath $resultDirectory -c FunnyProgram *> (Join-Path $resultDirectory "bytecode.txt")
        if ($LASTEXITCODE -ne 0) {
            throw "javap failed."
        }
    }

    Write-Output ($Name + ": " + $resultLine)
}
catch {
    Write-Output ("FAILED: " + $Name + " - " + $_.Exception.Message)
    exit 1
}
finally {
    Pop-Location
}