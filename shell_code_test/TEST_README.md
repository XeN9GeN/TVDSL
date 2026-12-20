# Тестирование JVM-кода Funny

## Архитектура

В `tests/` находятся программы `.funny` и одноимённые PowerShell-сценарии `test_<name>.ps1`. Общий `run_single_test.ps1` компилирует программу, запускает JVM-класс и сверяет результат или исключение. `test_cli_main_run.ps1` отдельно проверяет пользовательский путь `Main --run`. Результаты сохраняются в `shell_code_test/<name>_test/`.

Требуются JDK 24, Maven и PowerShell. Команды выполняются из корня репозитория.

## Сборка

```powershell
mvn package
```

## Весь набор

```powershell
./shell_code_test/run_tests.ps1
```

## Отдельные тесты

```powershell
./shell_code_test/tests/test_array_write_negative_index.ps1
./shell_code_test/tests/test_cli_main_run.ps1
```

Остальные сценарии запускаются по шаблону `./shell_code_test/tests/test_<name>.ps1`.

## Что проверяется

Набор включает арифметику, функции, ветвления, циклы, массивы, расширение массива с нулевым заполнением, кортежные возвраты, ошибки типов и исключения JVM. Отрицательный индекс при обновлении должен приводить к `ArrayIndexOutOfBoundsException`. CLI-тест компилирует `cli_main_run.funny`, запускает `Main --run` с аргументами `10` и `[1,2,3]` и проверяет результат `12`.

Для обычного сквозного теста сохраняются исходник, вывод компилятора, `FunnyProgram.class`, JShell-сценарий и его журнал; при наличии `javap` сохраняется дизассемблированный байткод. CLI-тест сохраняет свой вывод в `cli_main_run_test/main_run_output.txt`.
