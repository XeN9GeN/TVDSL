package TV;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class TranslationValidationMain {
    private TranslationValidationMain() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("Usage: TranslationValidationMain <before.ir> <after.ir>");
            System.exit(2);
            return;
        }

        List<String> before = Files.readAllLines(Path.of(args[0]));
        List<String> after = Files.readAllLines(Path.of(args[1]));
        ValidationResult result = new TranslationValidator().validate(before, after);

        String status = switch (result.status()) {
            case EQUIVALENT -> "UNSAT";
            case COUNTEREXAMPLE -> "SAT";
            case UNKNOWN -> "UNKNOWN";
            case UNSUPPORTED -> "UNSUPPORTED";
        };

        System.out.println("Status: " + status);
        System.out.println(result.details());

        if (!result.smtFormula().isEmpty()) {
            System.out.println("SMT query:");
            System.out.println(result.smtFormula());
        }

        if (!result.counterexample().isEmpty()) {
            System.out.println("Counterexample:");
            System.out.println(result.counterexample());
        }

        if (result.status() == ValidationResult.Status.EQUIVALENT) {
            System.exit(0);
        }

        if (result.status() == ValidationResult.Status.COUNTEREXAMPLE) {
            System.exit(1);
        }

        System.exit(2);
    }
}
