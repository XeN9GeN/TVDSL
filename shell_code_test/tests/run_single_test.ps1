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
    if (!(Test-Path "target/classes/Main.class")) { throw "Main.class не найден. Выполните mvn package." }
    if (!(Test-Path -LiteralPath $sourceFile)) { throw "Не найден $sourceFile" }
    if (Test-Path $generatedDirectory) { Remove-Item $generatedDirectory -Recurse -Force }
    if (Test-Path $resultDirectory) { Remove-Item $resultDirectory -Recurse -Force }
    New-Item -ItemType Directory -Path $resultDirectory -Force | Out-Null
    Copy-Item $sourceFile (Join-Path $resultDirectory "source.funny")
    $compilerLog = Join-Path $resultDirectory "compiler_output.txt"
    & java -cp target/classes Main $sourceFile --show=all *> $compilerLog
    if ($LASTEXITCODE -ne 0) { throw "Ошибка компиляции; см. compiler_output.txt" }
    if (!(Test-Path (Join-Path $generatedDirectory "FunnyProgram.class"))) { throw "FunnyProgram.class не создан" }
    Copy-Item (Join-Path $generatedDirectory "*") $resultDirectory -Recurse -Force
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
    [System.IO.File]::WriteAllText($jshellFile, $jshellSource, [System.Text.UTF8Encoding]::new($false))
    & jshell --class-path $resultDirectory --feedback silent $jshellFile *> $jshellLog
    $runtimeText = Get-Content $jshellLog -Raw
    if ($LASTEXITCODE -ne 0 -or $runtimeText -match "AssertionError|Exception|Error:") { throw "Ошибка JVM-проверки; см. runtime_output.txt" }
    $resultLine = Get-Content $jshellLog | Where-Object { $_ -match "^RESULT=" } | Select-Object -Last 1
    if (!$resultLine) { throw "JShell не вернул RESULT=; см. runtime_output.txt" }
    if (Get-Command javap -ErrorAction SilentlyContinue) {
        & javap -classpath $resultDirectory -c FunnyProgram *> (Join-Path $resultDirectory "bytecode.txt")
    }
    Write-Output ($Name + ": " + $resultLine)
}
catch {
    Write-Output ("FAILED: " + $Name + " — " + $_.Exception.Message)
    exit 1
}
finally { Pop-Location }
