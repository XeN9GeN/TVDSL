Просто файл с сохранёнными командами для дебагинга

№1
.\shell_code_test\run_tests.ps1

Результат: без ошибок


№2
mvn test

Результат: [INFO] Tests run: 54, Failures: 0, Errors: 0, Skipped: 0


№3
mvn -q -Dtest=TranslationValidatorTest "-DargLine=--enable-native-access=ALL-UNNAMED" test

Результат: Get-Content .\target\surefire-reports\TranslationValidatorTest.txt
-------------------------------------------------------------------------------
Test set: TranslationValidatorTest
-------------------------------------------------------------------------------
Tests run: 14, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.605 s -- in TranslationValidatorTest


№4
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run_tv_examples.ps1

Результат: All Translation Validation examples passed. (там один тест намеренно SAT)


№5
mvn -q -DskipTests package
mvn -q dependency:build-classpath "-Dmdep.outputFile=target/tv-classpath.txt"
$classPath = "target/classes;" + (Get-Content target/tv-classpath.txt -Raw).Trim()
java -cp $classPath TV.TranslationValidationMain "tv_examples/add_zero_before.ir" "tv_examples/add_zero_after.ir"

Результат: Status: UNSAT
UNSAT: no counterexample exists. Compare final observable values, branch conditions, returns and exception behavior.
SMT query:
(set-option :produce-models true)
(set-logic QF_BV)
(assert (let ((a!1 (or (not (= (bvadd #x7fffffff #x00000001) #x80000000))
               (not (= (bvadd #x7fffffff #x00000001) #x80000000)))))
  (or (not (= false false)) (and (not false) (not false) a!1))))
(check-sat)


№6 Если запускать из под cmd рандомную прогу, то:

cd C:\Users\user\IdeaProjects\TVDSL

mvn -q -DskipTests package
mvn -q dependency:build-classpath "-Dmdep.outputFile=target\dependency-classpath.txt"
$deps = (Get-Content .\target\dependency-classpath.txt -Raw).Trim()
notepad program.funn

В открывшемся Notepad(или что-то другое )"""
function main(a: int) returns r: int {
    r = a + 1;
}
"""

java -cp "target/classes;$deps" Main .\program.funny --show=none --run --entry=main --args=10

Результат: 11, в зависимости от проги результат соответствеенно разный