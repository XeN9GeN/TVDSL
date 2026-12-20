package TV;

import com.microsoft.z3.BitVecExpr;
import com.microsoft.z3.BoolExpr;
import com.microsoft.z3.Context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SMTGenerator {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");
    private static final Pattern COMPARISON = Pattern.compile("^(.+?)\\s*(==|!=|<=|>=|<|>|=)\\s*(.+)$");

    private final Context context;
    private final Map<String, BitVecExpr> inputValues = new HashMap<>();

    SMTGenerator(Context context) {
        this.context = context;
    }

    ValidationQuery generate(
            List<String> before,
            List<String> after,
            Set<String> observableVariables,
            boolean compareAllAssigned) {

        SymbolicState beforeState = execute(before);
        SymbolicState afterState = execute(after);
        List<BoolExpr> differences = new ArrayList<>();
        Set<String> outputs = new LinkedHashSet<>(observableVariables);

        if (compareAllAssigned) {
            outputs.addAll(beforeState.assignedVariables);
            outputs.addAll(afterState.assignedVariables);
        }

        for (String variable : outputs) {
            differences.add(context.mkNot(context.mkEq(value(beforeState, variable), value(afterState, variable))));
        }

        if (beforeState.conditions.size() != afterState.conditions.size()
                || beforeState.returnValues.size() != afterState.returnValues.size()) {
            return new ValidationQuery(context.mkTrue(), "Different number of branch conditions or return values.");
        }

        for (int i = 0; i < beforeState.conditions.size(); i++) {
            differences.add(context.mkNot(context.mkEq(beforeState.conditions.get(i), afterState.conditions.get(i))));
        }

        for (int i = 0; i < beforeState.returnValues.size(); i++) {
            differences.add(context.mkNot(context.mkEq(beforeState.returnValues.get(i), afterState.returnValues.get(i))));
        }

        if (!beforeState.controlFlow.equals(afterState.controlFlow)) {
            return new ValidationQuery(context.mkTrue(), "Control-flow structure changed.");
        }

        BoolExpr outputsDiffer = differences.isEmpty() ? context.mkFalse() : context.mkOr(differences.toArray(new BoolExpr[0]));
        BoolExpr exceptionsDiffer = context.mkNot(context.mkEq(beforeState.exceptional, afterState.exceptional));
        BoolExpr bothContinueNormally = context.mkAnd(context.mkNot(beforeState.exceptional), context.mkNot(afterState.exceptional));
        BoolExpr counterexample = context.mkOr(exceptionsDiffer, context.mkAnd(bothContinueNormally, outputsDiffer));

        return new ValidationQuery(counterexample, "Compare final observable values, branch conditions, returns and exception behavior.");
    }

    private SymbolicState execute(List<String> instructions) {
        SymbolicState state = new SymbolicState(context);

        for (String rawInstruction : instructions) {
            String instruction = rawInstruction.trim();

            if (instruction.isEmpty()) {
                continue;
            }

            if (instruction.startsWith("Function ") || instruction.startsWith("L ")) {
                state.controlFlow.add(instruction);
                continue;
            }

            if (instruction.startsWith("goto ")) {
                state.controlFlow.add(instruction);
                continue;
            }

            if (instruction.startsWith("if ")) {
                int gotoIndex = instruction.lastIndexOf(" goto ");
                if (gotoIndex < 0) {
                    throw new UnsupportedIRException("Malformed branch instruction: " + instruction);
                }

                String condition = instruction.substring(3, gotoIndex).trim();
                String target = instruction.substring(gotoIndex + 6).trim();
                state.controlFlow.add("if -> " + target);
                state.conditions.add(parseCondition(condition, state));
                continue;
            }

            if (instruction.startsWith("Return")) {
                String values = instruction.substring("Return".length()).trim();
                if (!values.isEmpty()) {
                    for (String returned : values.split("\\s*,\\s*")) {
                        state.returnValues.add(parseOperand(returned.trim(), state));
                    }
                }
                continue;
            }

            if (instruction.startsWith("assert ") || instruction.startsWith("assume ")) {
                throw new UnsupportedIRException("Assertions and assumptions are not supported by the scalar validator: " + instruction);
            }

            int equalsIndex = instruction.indexOf('=');
            if (equalsIndex <= 0) {
                throw new UnsupportedIRException("Unsupported IR instruction: " + instruction);
            }

            String destination = instruction.substring(0, equalsIndex).trim();
            String expression = instruction.substring(equalsIndex + 1).trim();

            if (!IDENTIFIER.matcher(destination).matches()) {
                throw new UnsupportedIRException("Only scalar assignments are supported: " + instruction);
            }

            String[] parts = expression.split("\\s+");
            BitVecExpr result;

            if (parts.length == 1) {
                result = parseOperand(parts[0], state);
            } else if (parts.length == 3) {
                BitVecExpr left = parseOperand(parts[0], state);
                BitVecExpr right = parseOperand(parts[2], state);

                result = switch (parts[1]) {
                    case "+" -> context.mkBVAdd(left, right);
                    case "-" -> context.mkBVSub(left, right);
                    case "*" -> context.mkBVMul(left, right);
                    case "/" -> {
                        state.exceptional = context.mkOr(state.exceptional, context.mkEq(right, constant(0)));
                        yield context.mkBVSDiv(left, right);
                    }
                    default -> throw new UnsupportedIRException("Unsupported arithmetic operator: " + parts[1]);
                };
            } else {
                throw new UnsupportedIRException("Unsupported scalar expression: " + expression);
            }

            state.values.put(destination, result);
            state.assignedVariables.add(destination);
        }

        return state;
    }

    private BoolExpr parseCondition(String condition, SymbolicState state) {
        Matcher matcher = COMPARISON.matcher(condition);
        if (!matcher.matches()) {
            throw new UnsupportedIRException("Unsupported branch condition: " + condition);
        }

        BitVecExpr left = parseOperand(matcher.group(1).trim(), state);
        BitVecExpr right = parseOperand(matcher.group(3).trim(), state);

        return switch (matcher.group(2)) {
            case "=", "==" -> context.mkEq(left, right);
            case "!=" -> context.mkNot(context.mkEq(left, right));
            case "<" -> context.mkBVSLT(left, right);
            case "<=" -> context.mkBVSLE(left, right);
            case ">" -> context.mkBVSLT(right, left);
            case ">=" -> context.mkBVSLE(right, left);
            default -> throw new UnsupportedIRException("Unsupported comparison operator: " + matcher.group(2));
        };
    }

    private BitVecExpr parseOperand(String operand, SymbolicState state) {
        try {
            return constant(Integer.parseInt(operand));
        } catch (NumberFormatException ignored) {
            if (operand.startsWith("-") && operand.length() > 1) {
                return context.mkBVNeg(parseOperand(operand.substring(1), state));
            }
            if (operand.startsWith("+") && operand.length() > 1) {
                return parseOperand(operand.substring(1), state);
            }
            if (!IDENTIFIER.matcher(operand).matches()) {
                throw new UnsupportedIRException("Unsupported operand: " + operand);
            }
            return value(state, operand);
        }
    }

    private BitVecExpr value(SymbolicState state, String variable) {
        return state.values.computeIfAbsent(variable, name ->
                inputValues.computeIfAbsent(name, key -> context.mkBVConst("input_" + key, 32)));
    }

    private BitVecExpr constant(int value) {
        return context.mkBV(Long.toString(Integer.toUnsignedLong(value)), 32);
    }

    record ValidationQuery(BoolExpr difference, String description) {
    }

    static final class UnsupportedIRException extends RuntimeException {
        UnsupportedIRException(String message) {
            super(message);
        }
    }

    private static final class SymbolicState {
        private final Map<String, BitVecExpr> values = new HashMap<>();
        private final Set<String> assignedVariables = new LinkedHashSet<>();
        private final List<BoolExpr> conditions = new ArrayList<>();
        private final List<BitVecExpr> returnValues = new ArrayList<>();
        private final List<String> controlFlow = new ArrayList<>();
        private BoolExpr exceptional;

        private SymbolicState(Context context) {
            exceptional = context.mkFalse();
        }
    }
}
