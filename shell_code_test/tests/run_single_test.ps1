param(
    [Parameter(Mandatory = $true)][string]$Name,
    [Parameter(Mandatory = $false)][string]$Invocation,
    [Parameter(Mandatory = $false)][string]$Expected,
    [Parameter(Mandatory = $false)][string]$ExpectedCompileError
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

    $runtimeJar = Join-Path $repositoryRoot "project\runtime\funny-runtime.jar"
    if (!(Test-Path $runtimeJar)) {
        throw "ImmutableIntArray runtime not found: $runtimeJar"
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

    $stdoutFile = Join-Path $resultDirectory "compiler_stdout.txt"
    $stderrFile = Join-Path $resultDirectory "compiler_stderr.txt"

    $process = Start-Process `
    -FilePath "java" `
    -ArgumentList @("-cp", $javaClasspath, "Main", $sourceFile, "--show=all") `
    -NoNewWindow `
    -Wait `
    -PassThru `
    -RedirectStandardOutput $stdoutFile `
    -RedirectStandardError $stderrFile

    $compileExitCode = $process.ExitCode

    $compilerOutput = (
    (Get-Content -LiteralPath $stdoutFile -Raw -ErrorAction SilentlyContinue) +
            (Get-Content -LiteralPath $stderrFile -Raw -ErrorAction SilentlyContinue)
    )

    [System.IO.File]::WriteAllText(
            $compilerLog,
            $compilerOutput,
            [System.Text.UTF8Encoding]::new($false)
    )
    if ($compileExitCode -ne 0) {
        if ($ExpectedCompileError) {
            $compilerOutput = Get-Content -LiteralPath $compilerLog -Raw

            if ($compilerOutput -match [regex]::Escape($ExpectedCompileError)) {
                Write-Output ($Name + ": EXPECTED_COMPILE_FAILURE=PASS")
                return
            }
        }

        throw "Funny compilation failed with exit code $compileExitCode. See compiler_output.txt."
    }

    if ($ExpectedCompileError) {
        throw "Expected compilation to fail, but it succeeded."
    }

    if (!(Test-Path (Join-Path $generatedDirectory "FunnyProgram.class"))) {
        throw "FunnyProgram.class was not generated."
    }
    Copy-Item -Path (Join-Path $generatedDirectory "*") -Destination $resultDirectory -Recurse -Force

    $jshellFile = Join-Path $resultDirectory "runtime_test.jsh"
    $jshellLog = Join-Path $resultDirectory "runtime_output.txt"

    # Derive the pre-optimization invocation from the existing test invocation.
    $beforeInvocation = $Invocation.Replace("FunnyProgram", "FunnyProgramBefore")

    $expectedOutcome = "RETURN:$Expected"
    if ($Expected.StartsWith("RETURN:") -or $Expected.StartsWith("THROW:")) {
        $expectedOutcome = $Expected
    }

    $jshellSource = @"
Object arrayOf(int... values) throws Exception {
    return Class.forName("ImmutableIntArray")
        .getMethod("of", int[].class)
        .invoke(null, (Object) values);
}

int[] toIntArray(Object value) throws Exception {
    Class<?> type = value.getClass();
    int length = (int) type.getMethod("length").invoke(value);
    int[] result = new int[length];
    var get = type.getMethod("get", int.class);

    for (int i = 0; i < length; i++) {
        result[i] = (int) get.invoke(value, i);
    }

    return result;
}

String outcome;

try {
    Object value = $Invocation;
    outcome = "RETURN:" + String.valueOf(value);
} catch (Throwable error) {
    Throwable cause = error;
    while (cause instanceof java.lang.reflect.InvocationTargetException
            && cause.getCause() != null) {
        cause = cause.getCause();
    }
    outcome = "THROW:" + cause.getClass().getName();
}

if (!outcome.equals("$expectedOutcome")) {
    throw new AssertionError(
        "Expected $expectedOutcome but got " + outcome
    );
}

System.out.println("RESULT=" + outcome);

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

    if ($runtimeExitCode -ne 0 -or $runtimeText -notmatch "DIFF=PASS") {
        throw "Differential JVM check failed. See runtime_output.txt."
    }

    $resultLine = Get-Content -LiteralPath $jshellLog |
            Where-Object { $_ -match "^RESULT=" } |
            Select-Object -Last 1
    $beforeLine = Get-Content -LiteralPath $jshellLog |
            Where-Object { $_ -match "^BEFORE=" } |
            Select-Object -Last 1
    $afterLine = Get-Content -LiteralPath $jshellLog |
            Where-Object { $_ -match "^AFTER=" } |
            Select-Object -Last 1

    if (!$resultLine -or !$beforeLine -or !$afterLine) {
        throw "JShell differential result is incomplete."
    }

    if (Get-Command javap -ErrorAction SilentlyContinue) {
        & javap -classpath $resultDirectory -c FunnyProgram *> (Join-Path $resultDirectory "bytecode.txt")
        if ($LASTEXITCODE -ne 0) {
            throw "javap failed."
        }
    }

    Write-Output ($Name + ": " + $beforeLine + "; " + $afterLine + "; DIFF=PASS")
}
catch {
    Write-Output ("FAILED: " + $Name + " - " + $_.Exception.Message)
    exit 1
}
finally {
    Pop-Location
}