import Compiler.FunnyCompiler;
import HW4.Blocks.Block;
import HW4.Optimizations.Optimizer;
import TV.TranslationValidator;
import TV.ValidationResult;
import com.microsoft.z3.Context;
import com.microsoft.z3.Solver;
import com.microsoft.z3.Status;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class TranslationValidatorTest {
    private final TranslationValidator validator = new TranslationValidator();

    @Test
    public void testAddZeroIsEquivalent() {
        List<String> before = List.of(
                "Function main(a) returns r:",
                "r = a + 0",
                "Return r");
        List<String> after = List.of(
                "Function main(a) returns r:",
                "r = a",
                "Return r");

        ValidationResult result = validator.validate(before, after);

        assertEquals(ValidationResult.Status.EQUIVALENT, result.status());
    }

    @Test
    public void testConstantPropagationIsEquivalent() {
        List<String> before = List.of(
                "Function main() returns r:",
                "x = 5",
                "r = x",
                "Return r");
        List<String> after = List.of(
                "Function main() returns r:",
                "x = 5",
                "r = 5",
                "Return r");

        ValidationResult result = validator.validate(before, after);

        assertEquals(ValidationResult.Status.EQUIVALENT, result.status());
    }

    @Test
    public void testIncorrectRewriteHasCounterexample() {
        List<String> before = List.of(
                "Function main(a) returns r:",
                "r = a + 1",
                "Return r");
        List<String> after = List.of(
                "Function main(a) returns r:",
                "r = a",
                "Return r");

        ValidationResult result = validator.validate(before, after);

        assertEquals(ValidationResult.Status.COUNTEREXAMPLE, result.status());
        assertFalse(result.counterexample().isEmpty());
        assertTrue(result.counterexample().contains("a = "));
    }

    @Test
    public void testSymmetricAddZeroAndMultiplyOneAreEquivalent() {
        ValidationResult addZero = validator.validate(
                List.of("r = 0 + x"),
                List.of("r = x"));
        ValidationResult multiplyOne = validator.validate(
                List.of("r = 1 * x"),
                List.of("r = x"));

        assertEquals(ValidationResult.Status.EQUIVALENT, addZero.status());
        assertEquals(ValidationResult.Status.EQUIVALENT, multiplyOne.status());
    }

    @Test
    public void testSequentialAssignmentsUseLatestValue() {
        ValidationResult result = validator.validate(
                List.of("t = x", "t = t + 0"),
                List.of("t = x"));

        assertEquals(ValidationResult.Status.EQUIVALENT, result.status());
    }

    @Test
    public void testMultiplyOneIsEquivalent() {
        ValidationResult result = validator.validate(
                List.of("r = x * 1"),
                List.of("r = x"));

        assertEquals(ValidationResult.Status.EQUIVALENT, result.status());
    }

    @Test
    public void testUnsupportedInstructionIsUnsupported() {
        ValidationResult result = validator.validate(
                List.of("r = unsupported(x)"),
                List.of("r = x"));

        assertEquals(ValidationResult.Status.UNSUPPORTED, result.status());
    }

    @Test
    public void testTimeoutIsNeverAcceptedAsEquivalent() {
        List<String> before = new ArrayList<>();
        List<String> after = new ArrayList<>();

        for (int i = 0; i < 5000; i++) {
            before.add("r = r + 1");
            after.add("r = r + 2");
        }

        ValidationResult result = new TranslationValidator(1).validate(
                before,
                after);

        assertNotEquals(ValidationResult.Status.EQUIVALENT, result.status());
    }

    @Test
    public void testGeneratedSmtLibRunsInZ3() {
        ValidationResult result = validator.validate(
                List.of("r = x + 0"),
                List.of("r = x"));

        assertTrue(result.smtFormula().contains("(declare-fun input_x () (_ BitVec 32))"));
        assertTrue(result.smtFormula().contains("(check-sat)"));

        try (Context context = new Context(Map.of("model", "true"))) {
            Solver solver = context.mkSolver();
            solver.fromString(result.smtFormula());
            assertEquals(Status.UNSATISFIABLE, solver.check());
        }
    }

    @Test
    public void testGeneratedSatSmtLibRunsInZ3() {
        ValidationResult result = validator.validate(
                List.of("r = x + 0"),
                List.of("r = x + 1"));

        assertTrue(result.smtFormula().contains("(get-model)"));

        try (Context context = new Context(Map.of("model", "true"))) {
            Solver solver = context.mkSolver();
            solver.fromString(result.smtFormula());
            assertEquals(Status.SATISFIABLE, solver.check());
        }
    }

    @Test
    public void testJvmIntegerOverflowUsesBitVectors() {
        List<String> before = List.of(
                "Function main() returns r:",
                "r = 2147483647 + 1",
                "Return r");
        List<String> after = List.of(
                "Function main() returns r:",
                "r = -2147483648",
                "Return r");

        ValidationResult result = validator.validate(before, after);

        assertEquals(ValidationResult.Status.EQUIVALENT, result.status());
    }

    @Test
    public void testRemovingDivisionChangesExceptionBehavior() {
        List<String> before = List.of(
                "Function main(a) returns r:",
                "tmp = 1 / a",
                "r = 7",
                "Return r");
        List<String> after = List.of(
                "Function main(a) returns r:",
                "r = 7",
                "Return r");

        ValidationResult result = validator.validate(before, after, Set.of(), false);

        assertEquals(ValidationResult.Status.COUNTEREXAMPLE, result.status());
    }

    @Test
    public void testOptimizerValidatesRealSimplification() {
        Block block = new Block("B0");
        block.label_body.addAll(List.of(
                "Function main(a) returns r:",
                "$t1 = a + 0",
                "r = $t1",
                "Return r"));

        Optimizer optimizer = new Optimizer();
        optimizer.optimize(List.of(block), true, true, false, Set.of());

        assertTrue(block.label_body.contains("$t1 = a"));
        assertTrue(optimizer.getValidationResults().stream()
                .anyMatch(result -> result.passName().equals("SimplifyAlgem") && result.isEquivalent()));
    }

    @Test
    public void testCompilerExposesValidationResults() {
        FunnyCompiler.CompilationResult result = new FunnyCompiler().compile("""
                function main(a: int) returns r: int {
                    r = a + 0;
                }
                """);

        assertTrue(result.validationResults().stream().anyMatch(ValidationResult::isEquivalent));
    }
}
