package TV;

import com.microsoft.z3.Context;
import com.microsoft.z3.Params;
import com.microsoft.z3.Solver;
import com.microsoft.z3.Status;

import java.util.List;
import java.util.Map;
import java.util.Set;

public final class TranslationValidator {
    private final int timeoutMillis;

    public TranslationValidator() {
        this(5000);
    }

    public TranslationValidator(int timeoutMillis) {
        if (timeoutMillis <= 0) {
            throw new IllegalArgumentException("Timeout must be positive");
        }
        this.timeoutMillis = timeoutMillis;
    }

    public ValidationResult validate(List<String> before, List<String> after) {
        return validate(before, after, Set.of(), true);
    }

    public ValidationResult validate(
            List<String> before,
            List<String> after,
            Set<String> observableVariables,
            boolean compareAllAssigned) {

        Context context = null;
        ValidationResult result = new ValidationResult(
                ValidationResult.Status.UNKNOWN,
                "",
                "",
                "Translation validation did not complete.",
                "",
                "");

        try {
            context = new Context(Map.of("model", "true"));
            SMTGenerator generator = new SMTGenerator(context);
            SMTGenerator.ValidationQuery query = generator.generate(before, after, observableVariables, compareAllAssigned);
            Solver solver = context.mkSolver();
            Params params = context.mkParams();
            params.add("timeout", timeoutMillis);
            solver.setParameters(params);
            solver.add(query.difference());

            Status status = solver.check();
            String formula = query.smtLib(status == Status.SATISFIABLE);

            if (status == Status.UNSATISFIABLE) {
                result = new ValidationResult(
                        ValidationResult.Status.EQUIVALENT,
                        "",
                        "",
                        "UNSAT: no counterexample exists. " + query.description(),
                        formula,
                        "");
            } else if (status == Status.SATISFIABLE) {
                        String model = query.model(solver.getModel());
                result = new ValidationResult(
                        ValidationResult.Status.COUNTEREXAMPLE,
                        "",
                        "",
                        "SAT: the solver found an input where the blocks differ.",
                        formula,
                        model);
            } else {
                result = new ValidationResult(
                        ValidationResult.Status.UNKNOWN,
                        "",
                        "",
                        "Z3 returned UNKNOWN: " + solver.getReasonUnknown(),
                        formula,
                        "");
            }
        } catch (SMTGenerator.UnsupportedIRException e) {
            result = new ValidationResult(
                    ValidationResult.Status.UNSUPPORTED,
                    "",
                    "",
                    e.getMessage(),
                    "",
                    "");
        } catch (Exception | LinkageError e) {
            result = new ValidationResult(
                    ValidationResult.Status.UNKNOWN,
                    "",
                    "",
                    "Translation validation failed: " + e.getClass().getSimpleName() + ": " + e.getMessage(),
                    "",
                    "");
        } finally {
            if (context != null) {
                try {
                    context.close();
                } catch (Exception | LinkageError e) {
                    result = new ValidationResult(
                            ValidationResult.Status.UNKNOWN,
                            "",
                            "",
                            "Translation validation context close failed: "
                                    + e.getClass().getSimpleName() + ": " + e.getMessage(),
                            result.smtFormula(),
                            "");
                }
            }
        }

        return result;
    }
}
