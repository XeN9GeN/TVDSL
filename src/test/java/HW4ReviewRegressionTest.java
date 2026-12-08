import AST.Nodes.ProgramNode;
import AST.ParserFunny;
import Compiler.FunnyCompiler;
import DFA.DFAAutomaton;
import DFA.FunnyAutomatonFactory;
import HW3.CheckAnalyzer;
import HW4.Blocks.Block;
import HW4.Blocks.CFGBlocks;
import HW4.IRCode.IRGeneration;
import HW4.Optimizations.Optimizer;
import JVM.JVMGenerator;
import lexer.FunnyLexer;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class HW4ReviewRegressionTest {
    private static final Pattern TEMPORARY = Pattern.compile("\\$t\\d+");

    @Test
    void dcePreservesDivisionByZeroBeforeAndAfterOptimization() throws Throwable {
        Variants variants = compileVariants("""
                function main(z: int) returns r: int {
                    r = 1 / z;
                    r = 7;
                }
                """);

        assertTrue(variants.before().stream().anyMatch(line -> line.contains(" / ")),
                "Исходный IR должен содержать деление");
        assertTrue(variants.after().stream().anyMatch(line -> line.contains(" / ")),
                "LDCE не должен удалять потенциально исключающее деление");

        assertThrows(ArithmeticException.class,
                () -> invoke(variants, false, new Class<?>[]{int.class}, 0));
        assertThrows(ArithmeticException.class,
                () -> invoke(variants, true, new Class<?>[]{int.class}, 0));

        assertEquals(7, invoke(variants, false, new Class<?>[]{int.class}, 2));
        assertEquals(7, invoke(variants, true, new Class<?>[]{int.class}, 2));
    }

    @Test
    void dcePreservesOutOfBoundsArrayReadBeforeAndAfterOptimization() throws Throwable {
        Variants variants = compileVariants("""
                function main(a: int[]) returns r: int {
                    r = a[1];
                    r = 7;
                }
                """);

        assertTrue(variants.before().stream().anyMatch(line -> line.matches(".*= a\\[1\\]")),
                "Исходный IR должен содержать чтение массива");
        assertTrue(variants.after().stream().anyMatch(line -> line.matches(".*= a\\[1\\]")),
                "LDCE не должен удалять потенциально исключающее чтение массива");

        assertThrows(ArrayIndexOutOfBoundsException.class,
                () -> invoke(variants, false, new Class<?>[]{int[].class}, (Object) new int[]{3}));
        assertThrows(ArrayIndexOutOfBoundsException.class,
                () -> invoke(variants, true, new Class<?>[]{int[].class}, (Object) new int[]{3}));

        assertEquals(7, invoke(variants, false, new Class<?>[]{int[].class}, (Object) new int[]{3, 4}));
        assertEquals(7, invoke(variants, true, new Class<?>[]{int[].class}, (Object) new int[]{3, 4}));
    }

    @Test
    void userVariableNamedL1SurvivesLivenessAndDce() throws Throwable {
        Variants variants = compileVariants("""
                function main(a: int) returns L1: int {
                    L1 = a + 1;
                }
                """);

        assertTrue(variants.before().contains("Return L1"));
        assertTrue(variants.after().contains("Return L1"));
        assertTrue(variants.after().stream().anyMatch(line -> line.startsWith("L1 = ")),
                "L1 — пользовательская переменная, а не метка перехода");

        assertEquals(4, invoke(variants, false, new Class<?>[]{int.class}, 3));
        assertEquals(4, invoke(variants, true, new Class<?>[]{int.class}, 3));
    }

    @Test
    void implicationGeneratesCorrectJumpsBeforeAndAfterOptimization() throws Throwable {
        Variants variants = compileVariants("""
                function main(a: int, b: int) returns r: int {
                    if (a > 0 -> b > 0) {
                        r = 1;
                    } else {
                        r = 0;
                    }
                }
                """);

        assertTrue(variants.before().stream().anyMatch(line -> line.matches("if a > 0 goto L\\d+")),
                "Левая часть импликации должна преобразоваться в условный переход");
        assertTrue(variants.before().stream().anyMatch(line -> line.matches("if b > 0 goto L\\d+")),
                "Правая часть импликации должна преобразоваться в условный переход");

        for (boolean optimized : new boolean[]{false, true}) {
            assertEquals(0, invoke(variants, optimized, new Class<?>[]{int.class, int.class}, 1, -1),
                    "Истинная посылка и ложное следствие дают ложную импликацию");
            assertEquals(1, invoke(variants, optimized, new Class<?>[]{int.class, int.class}, -1, -1),
                    "Ложная посылка делает импликацию истинной");
            assertEquals(1, invoke(variants, optimized, new Class<?>[]{int.class, int.class}, 1, 1),
                    "Истинные посылка и следствие дают истинную импликацию");
        }
    }

    @Test
    void cfgLivenessCreatesInterferenceAcrossBasicBlockBoundary() {
        String source = """
                function main(a: int, b: int) returns r: int {
                    r = a + 1;
                    if (b > 0) {
                        r = r + 2;
                    } else {
                        r = r + 3;
                    }
                }
                """;

        FunnyCompiler.CompilationResult result = new FunnyCompiler().compile(source);

        assertTrue(result.conflictGraph().containsKey("b"),
                "Параметр b должен присутствовать в графе конфликтов");
        assertTrue(result.conflictGraph().get("b").contains("r"),
                "b и r одновременно живы на границе инструкции перед условием");
        assertTrue(result.conflictGraph().get("r").contains("b"),
                "Граф конфликтов должен быть симметричным");
        assertNotEquals(result.colors().get("b"), result.colors().get("r"),
                "Одновременно живые b и r не могут иметь один цвет");
    }

    @Test
    void compilerReportsInstructionTemporaryAndColorMetrics() {
        String source = """
                function main(a: int) returns r: int {
                    unused = a * 7;
                    r = a + 1;
                }
                """;

        FunnyCompiler.CompilationResult result = new FunnyCompiler().compile(source);
        List<String> optimizedIR = result.optimizedCfg().stream()
                .flatMap(block -> block.label_body.stream())
                .toList();

        int instructionsBefore = countInstructions(result.ir());
        int instructionsAfter = countInstructions(optimizedIR);
        int temporariesBefore = countTemporaries(result.ir());
        int temporariesAfter = countTemporaries(optimizedIR);
        int colorCount = new HashSet<>(result.colors().values()).size();

        assertTrue(instructionsBefore > instructionsAfter,
                "Удаление мёртвого вычисления должно уменьшить число инструкций");
        assertTrue(temporariesBefore > temporariesAfter,
                "Удаление мёртвого вычисления должно уменьшить число временных");
        assertTrue(colorCount > 0, "Для живых переменных должна быть построена раскраска");

        System.out.printf(
                "HW4 metrics: instructions %d -> %d; temporaries %d -> %d; colors %d%n",
                instructionsBefore, instructionsAfter,
                temporariesBefore, temporariesAfter, colorCount);
    }

    private static Variants compileVariants(String source) {
        DFAAutomaton automaton = FunnyAutomatonFactory.getAutomaton();
        ParserFunny parser = new ParserFunny(new FunnyLexer(automaton).tokenize(source));
        ProgramNode ast = parser.parseProgram();

        if (!parser.errors.isEmpty()) {
            throw new AssertionError("Ошибки парсинга: " + String.join("; ", parser.errors));
        }

        CheckAnalyzer analyzer = new CheckAnalyzer();
        analyzer.analyze(ast);
        if (!analyzer.getErrors().isEmpty()) {
            throw new AssertionError("Ошибки семантики: " + analyzer.getErrors());
        }

        IRGeneration generation = new IRGeneration(ast);
        generation.generateProgram(ast);
        List<String> originalIR = List.copyOf(generation.getGeneratedCode());

        List<Block> optimizedBlocks = CFGBlocks.buildCFG(originalIR);
        new Optimizer().optimize(optimizedBlocks, true, true, true, Set.of());

        List<String> optimizedIR = optimizedBlocks.stream()
                .flatMap(block -> block.label_body.stream())
                .toList();

        return new Variants(ast, originalIR, optimizedIR);
    }

    private static Object invoke(
            Variants variants,
            boolean optimized,
            Class<?>[] parameterTypes,
            Object... arguments) throws Throwable {

        List<String> ir = optimized ? variants.after() : variants.before();
        byte[] bytecode = new JVMGenerator(FunnyCompiler.JVM_CLASS_NAME)
                .generate(variants.ast(), ir);

        Class<?> generatedClass = new GeneratedClassLoader().define(bytecode);
        try {
            return generatedClass.getMethod("main", parameterTypes).invoke(null, arguments);
        } catch (InvocationTargetException exception) {
            throw exception.getCause();
        }
    }

    private static int countInstructions(List<String> ir) {
        return (int) ir.stream()
                .filter(line -> !line.startsWith("Function "))
                .filter(line -> !line.startsWith("L "))
                .filter(line -> !line.isBlank())
                .count();
    }

    private static int countTemporaries(List<String> ir) {
        Set<String> names = new HashSet<>();
        for (String line : ir) {
            Matcher matcher = TEMPORARY.matcher(line);
            while (matcher.find()) {
                names.add(matcher.group());
            }
        }
        return names.size();
    }

    private record Variants(
            ProgramNode ast,
            List<String> before,
            List<String> after) {
    }

    private static final class GeneratedClassLoader extends ClassLoader {
        private GeneratedClassLoader() {
            super(HW4ReviewRegressionTest.class.getClassLoader());
        }

        private Class<?> define(byte[] bytecode) {
            return defineClass(FunnyCompiler.JVM_CLASS_NAME, bytecode, 0, bytecode.length);
        }
    }
}
