# Тестирование JVM-кода Funny

Команды выполняются из корня репозитория. Требуются JDK 24, Maven и PowerShell.

## Сборка

```powershell
mvn package
```

## Весь набор

```powershell
./shell_code_test/run_tests.ps1
```

## Один тест

Шаблон:

```powershell
./shell_code_test/tests/test_<name>.ps1
```

Например:

```powershell
./shell_code_test/tests/test_array_write.ps1
```

## Организация

Каждый сценарий имеет отдельный файл `<name>.funny` и отдельный `test_<name>.ps1`. Общая реализация одного запуска находится в `tests/run_single_test.ps1`. Набор запускается последовательно.

## Результаты

Для каждого сценария создаётся `shell_code_test/<name>_test/` с исходником `source.funny`, полным выводом компилятора `compiler_output.txt`, артефактами компиляции, `FunnyProgram.class`, JShell-сценарием и его журналом. При наличии `javap` сохраняется `bytecode.txt`.

В консоль выводится только строка результата теста или краткое сообщение об ошибке. Полный `--show=all` остаётся в каталоге результата.
