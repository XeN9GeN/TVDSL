# TVDSL — архитектура проекта

## Назначение

TVDSL — учебный проект компилятора языка Funny в JVM-байткод. Приложение выполняет лексический, синтаксический и семантический анализ, строит и оптимизирует IR, проверяет выполненные оптимизации с помощью Translation Validation и генерирует .class. HW5 с моделями очереди на Promela — отдельная часть репозитория.

## Структура репозитория

- src/main/java/ — компилятор, анализаторы, IR/CFG, оптимизации, Translation Validation и JVM-backend.
- src/test/java/ — JUnit-тесты этапов и интеграционные проверки.
- shell_code_test/ — сквозные тесты программ Funny: компиляция, запуск JVM и проверка результатов/исключений.
- project/runtime/funny-runtime.jar — предоставляемый рантайм ImmutableIntArray.
- docs/TRANSLATION_VALIDATION.md — устройство и запуск SMT-проверки.

## Основные этапы

~~~text
Funny source → Lexer → Parser → AST → Semantic checks
    → IR → CFG → Optimizer + Translation Validation → JVMGenerator → FunnyProgram.class
~~~

- Main.java — CLI: принимает .funny, сохраняет артефакты и FunnyProgram.class; с --run запускает выбранную функцию.
- Compiler/FunnyCompiler.java — координирует компиляцию и возвращает результаты Translation Validation.
- HW3/ — проверка имён, типов, областей видимости, вызовов и записи в параметры.
- HW4/IRCode/, HW4/Blocks/, HW4/Optimizations/ — генерация IR, CFG и оптимизации.
- TV/ — генерация SMT-проверки, запуск Z3 и результат Translation Validation.
- JVM/ — генерация класса и методов JVM с помощью ASM, маппинг типов и запуск сгенерированного класса.

## Translation Validation

FoldConst, SimplifyAlgem и LDCE выполняют преобразование только после проверки эквивалентности соответствующего IR-блока. UNSAT принимает преобразование, SAT возвращает контрпример и откатывает его. При UNKNOWN, ошибке Z3 или неподдерживаемых инструкциях действует fail-closed: преобразование откатывается. Поддерживаемый IR и ограничения описаны в docs/TRANSLATION_VALIDATION.md.

## JVM-backend и ABI

Один модуль Funny генерирует один класс public final; функции становятся методами public static с теми же именами.

- int отображается в JVM int.
- int[] отображается в ImmutableIntArray.
- Один возвращаемый результат сохраняет свой тип; отсутствие результата соответствует void.
- Несколько возвращаемых значений поддерживаются для int и передаются как JVM int[] в порядке объявления returns. При кортежном вызове backend распаковывает элементы массива в целевые переменные.
- Обновление a[i] = v компилируется в вызов ImmutableIntArray.with(i, v); возвращённый новый массив сохраняется обратно в переменную.

Следовательно, множественные возвраты реализованы; это не ограничивается одной возвращаемой переменной. Подробности копирования массивов, ABI кортежей и проверок описаны в docs/FINAL_REPORT.md.

## HW5

src/main/java/HW5/ содержит независимые модели ограниченной очереди на Promela для Spin. Эти материалы не входят в конвейер компиляции Funny и не являются моделью JVM-стека.

## Сборка, запуск и тестирование

Требуются JDK 24, Maven и PowerShell. Команды выполняются из корня репозитория.

~~~powershell
mvn package
./shell_code_test/run_tests.ps1
mvn test
./scripts/run_tv_examples.ps1
~~~

Формат запуска CLI:

~~~powershell
java -cp "target/classes;$deps" Main .\program.funny --run "--args=10;[1,2,3]"
~~~

По умолчанию результаты компиляции сохраняются в output/<имя-файла>/.
