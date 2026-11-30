
$ErrorActionPreference = "Stop"

Set-Location $PSScriptRoot

$utf8NoBom = [System.Text.UTF8Encoding]::new($false)

# ============================================================
# 1. Создание первого теста: копирование и изменение массива
# ============================================================

Write-Host "`n=== 1. Создание тестовой программы ===" -ForegroundColor Cyan

$program = @'
function main(a: int[], i: int, v: int) returns result: int {
    tmp = a;
    tmp[i] = v;
    result = tmp[i];
}
'@

$testFile = Join-Path $PSScriptRoot "array_write.funny"

[System.IO.File]::WriteAllText(
        $testFile,
        $program,
        $utf8NoBom
)

Write-Host "Создан файл: $testFile"

# ============================================================
# 2. Сборка и тесты проекта
# ============================================================

Write-Host "`n=== 2. Очистка и сборка ===" -ForegroundColor Cyan

mvn clean test

if ($LASTEXITCODE -ne 0) {
    throw "Maven tests failed"
}

# ============================================================
# 3. Генерация JVM для первого теста
# ============================================================

Write-Host "`n=== 3. Компиляция первого теста ===" -ForegroundColor Cyan

mvn exec:java "-Dexec.mainClass=Main" "-Dexec.args=array_write.funny --show=all"

if ($LASTEXITCODE -ne 0) {
    $irFile = Join-Path $PSScriptRoot "output\array_write\ir.txt"

    if (Test-Path $irFile) {
        Get-Content $irFile
    }

    throw "First JVM generation failed"
}

$classDirectory = Join-Path $PSScriptRoot "output\array_write"
$classFile = Join-Path $classDirectory "FunnyProgram.class"

if (!(Test-Path $classFile)) {
    throw "FunnyProgram.class not found"
}

# ============================================================
# 4. Просмотр байткода первого теста
# ============================================================

Write-Host "`n=== 4. Просмотр первого байткода ===" -ForegroundColor Cyan

javap -classpath $classDirectory -c -verbose FunnyProgram

if ($LASTEXITCODE -ne 0) {
    throw "First javap failed"
}

# ============================================================
# 5. JShell: проверка копирования и изменения массива
# ============================================================

Write-Host "`n=== 5. Создание первого JShell-теста ===" -ForegroundColor Cyan

$jshellScript = @'
var clazz = Class.forName("FunnyProgram");
var method = clazz.getMethod("main", int[].class, int.class, int.class);

int[] input = new int[] {3, 4};

Object result = method.invoke(null, input, 1, 10);

System.out.println("RESULT = " + result);
System.out.println("EXPECTED RESULT = 10");

System.out.println("ORIGINAL ARRAY[1] = " + input[1]);
System.out.println("EXPECTED ORIGINAL ARRAY[1] = 4");

boolean passed = result.equals(10) && input[1] == 4;

System.out.println("ARRAY WRITE TEST = " + (passed ? "PASSED" : "FAILED"));

if (!passed) {
    throw new AssertionError("Array write test failed");
}

/exit
'@

$jshellFile = Join-Path $PSScriptRoot "array_write_test.jsh"

[System.IO.File]::WriteAllText(
        $jshellFile,
        $jshellScript,
        $utf8NoBom
)

Write-Host "`n=== 6. Запуск первого JShell-теста ===" -ForegroundColor Cyan

jshell --class-path $classDirectory $jshellFile

if ($LASTEXITCODE -ne 0) {
    throw "First JShell test failed"
}

# ============================================================
# 7. Создание второго теста: функция возвращает массив
# ============================================================

Write-Host "`n=== 7. Создание теста возврата массива ===" -ForegroundColor Cyan

$returnProgram = @'
function copyArray(a: int[]) returns result: int[] {
    result = a;
}
function main(a: int[], i: int, v: int) returns result: int {
    tmp = copyArray(a);
    tmp[i] = v;
    result = tmp[i];
}
'@

$returnFile = Join-Path $PSScriptRoot "array_return.funny"

[System.IO.File]::WriteAllText(
        $returnFile,
        $returnProgram,
        $utf8NoBom
)

# ============================================================
# 8. Генерация JVM для второго теста
# ============================================================

Write-Host "`n=== 8. Компиляция второго теста ===" -ForegroundColor Cyan

mvn exec:java "-Dexec.mainClass=Main" "-Dexec.args=array_return.funny --show=all"

if ($LASTEXITCODE -ne 0) {
    $irFile = Join-Path $PSScriptRoot "output\array_return\ir.txt"

    if (Test-Path $irFile) {
        Get-Content $irFile
    }

    throw "Array return JVM generation failed"
}

$returnDirectory = Join-Path $PSScriptRoot "output\array_return"
$returnClass = Join-Path $returnDirectory "FunnyProgram.class"

if (!(Test-Path $returnClass)) {
    throw "FunnyProgram.class for array_return not found"
}

# ============================================================
# 9. Просмотр байткода второго теста
# ============================================================

Write-Host "`n=== 9. Просмотр второго байткода ===" -ForegroundColor Cyan

javap -classpath $returnDirectory -c -verbose FunnyProgram

if ($LASTEXITCODE -ne 0) {
    throw "Second javap failed"
}

# ============================================================
# 10. JShell: проверка возврата массива
# ============================================================

Write-Host "`n=== 10. Создание второго JShell-теста ===" -ForegroundColor Cyan

$returnJshell = @'
var clazz = Class.forName("FunnyProgram");
var method = clazz.getMethod("main", int[].class, int.class, int.class);

int[] input = new int[] {3, 4};

Object result = method.invoke(null, input, 1, 10);

System.out.println("RESULT = " + result);
System.out.println("EXPECTED RESULT = 10");

System.out.println("ORIGINAL ARRAY[1] = " + input[1]);
System.out.println("EXPECTED ORIGINAL ARRAY[1] = 4");

boolean passed = result.equals(10) && input[1] == 4;

System.out.println("ARRAY RETURN TEST = " + (passed ? "PASSED" : "FAILED"));

if (!passed) {
    throw new AssertionError("Array return test failed");
}

/exit
'@

$returnJshellFile = Join-Path $PSScriptRoot "array_return_test.jsh"

[System.IO.File]::WriteAllText(
        $returnJshellFile,
        $returnJshell,
        $utf8NoBom
)

Write-Host "`n=== 11. Запуск второго JShell-теста ===" -ForegroundColor Cyan

jshell --class-path $returnDirectory $returnJshellFile

if ($LASTEXITCODE -ne 0) {
    throw "Array return JShell test failed"
}

# ============================================================
# 12. Завершение
# ============================================================

Write-Host "`n=== TEST COMPLETED ===" -ForegroundColor Green
