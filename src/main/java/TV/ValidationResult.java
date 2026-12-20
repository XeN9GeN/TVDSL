package TV;

public record ValidationResult(
        Status status,
        String passName,
        String blockLabel,
        String details,
        String smtFormula,
        String counterexample) {

    public enum Status {
        EQUIVALENT,
        COUNTEREXAMPLE,
        UNKNOWN,
        UNSUPPORTED
    }

    public boolean isEquivalent() {
        return status == Status.EQUIVALENT;
    }

    public ValidationResult withContext(String pass, String block) {
        return new ValidationResult(status, pass, block, details, smtFormula, counterexample);
    }
}
