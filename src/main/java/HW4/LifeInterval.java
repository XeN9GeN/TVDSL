
package HW4;

import HW4.Blocks.Block;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LifeInterval {

    private final String var_name;
    private int start_life_ind;
    private int end_life_ind;

    private static final Pattern VARIABLE_PATTERN = Pattern.compile("[a-zA-Z_$][a-zA-Z0-9_$]*");

    private static final Set<String> KEYWORDS = Set.of(
            "if", "else", "goto", "call", "Return",
            "return", "Function", "returns", "param",
            "assert", "assume", "true", "false", "null",
            "and", "or", "not"
    );

    public LifeInterval(String name, int st, int end) {
        this.var_name = name;
        this.start_life_ind = st;
        this.end_life_ind = end;
    }

    public String getVarName() {
        return var_name;
    }

    public int getStart() {
        return start_life_ind;
    }

    public int getEnd() {
        return end_life_ind;
    }

    public record LivenessResult(
            Map<Integer, Set<String>> liveIn,
            Map<Integer, Set<String>> liveOut,
            Map<Integer, Map<String, LifeInterval>> intervals,
            List<Set<String>> interferenceSets) {
    }

    public static LivenessResult analyzeCFG(List<Block> blocks) {

        if (blocks == null) {
            throw new IllegalArgumentException("Blocks cannot be null");
        }

        int count = blocks.size();

        List<Set<String>> blockUses = new ArrayList<>();
        List<Set<String>> blockDefs = new ArrayList<>();

        Map<Block, Integer> blockIndices = new IdentityHashMap<>();

        for (int i = 0; i < count; i++) {
            blockIndices.put(blocks.get(i), i);

            Set<String> uses = new HashSet<>();// переменные извне, типо a = b + 1 до определения b внутри этого блока
            Set<String> defs = new HashSet<>();// множество всех переменных, которым внутри базового блока присваивается новое значение

            for (String instruction : blocks.get(i).label_body) {

                for (String variable : instructionUses(instruction)) {
                    if (!defs.contains(variable)) {
                        uses.add(variable);
                    }
                }

                defs.addAll(instructionDefs(instruction));
            }
            blockUses.add(uses);
            blockDefs.add(defs);
        }

        List<Set<String>> liveIn = new ArrayList<>();
        List<Set<String>> liveOut = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            liveIn.add(new HashSet<>());
            liveOut.add(new HashSet<>());
        }

        boolean changed;
        do {
            changed = false;
            for (int i = count - 1; i >= 0; i--) {
                Block block = blocks.get(i);

                Set<String> newOut = new HashSet<>();

                for (Block successor : block.blocks_to) {

                    Integer successorIndex = blockIndices.get(successor);

                    if (successorIndex != null) {
                        newOut.addAll(liveIn.get(successorIndex));
                    }
                }

                Set<String> newIn = new HashSet<>(newOut);

                newIn.removeAll(blockDefs.get(i));
                newIn.addAll(blockUses.get(i));

                if (!newOut.equals(liveOut.get(i))) {
                    liveOut.set(i, newOut);
                    changed = true;
                }

                if (!newIn.equals(liveIn.get(i))) {
                    liveIn.set(i, newIn);
                    changed = true;
                }
            }

        } while (changed);

        List<Set<String>> interferenceSets = new ArrayList<>();

        Map<Integer, Map<String, LifeInterval>> intervals = new HashMap<>();

        for (int blockIndex = 0; blockIndex < count; blockIndex++) {

            Block block = blocks.get(blockIndex);

            int size = block.label_body.size();

            List<Set<String>> before = new ArrayList<>(Collections.nCopies(size, Set.of()));
            List<Set<String>> after = new ArrayList<>(Collections.nCopies(size, Set.of()));

            Set<String> current = new HashSet<>(liveOut.get(blockIndex));

            for (int i = size - 1; i >= 0; i--) {

                String instruction = block.label_body.get(i);

                Set<String> uses = instructionUses(instruction);
                Set<String> defs = instructionDefs(instruction);

                Set<String> liveAfter = new HashSet<>(current);

                after.set(i, liveAfter);

                Set<String> definedAndLive = new HashSet<>(defs);
                definedAndLive.addAll(liveAfter);

                addInterferenceSet(interferenceSets, definedAndLive);

                current.removeAll(defs);
                current.addAll(uses);

                Set<String> liveBefore = new HashSet<>(current);

                before.set(i, liveBefore);

                addInterferenceSet(interferenceSets, liveBefore);
            }

            Map<String, LifeInterval> blockIntervals = new HashMap<>();

            for (int i = 0; i < size; i++) {

                Set<String> point = new HashSet<>(before.get(i));

                point.addAll(after.get(i));
                point.addAll(instructionUses(block.label_body.get(i)));
                point.addAll(instructionDefs(block.label_body.get(i)));

                for (String variable : point) {
                    updateInterval(blockIntervals, variable, i);
                }
            }

            for (String variable : liveIn.get(blockIndex)) {
                updateInterval(blockIntervals, variable, 0);
            }

            for (String variable : liveOut.get(blockIndex)) {
                updateInterval(blockIntervals, variable, size);
            }

            intervals.put(blockIndex, Map.copyOf(blockIntervals));
        }

        Map<Integer, Set<String>> inResult = new HashMap<>();
        Map<Integer, Set<String>> outResult = new HashMap<>();

        for (int i = 0; i < count; i++) {
            inResult.put(i, Set.copyOf(liveIn.get(i)));
            outResult.put(i, Set.copyOf(liveOut.get(i)));
        }

        return new LivenessResult(Map.copyOf(inResult), Map.copyOf(outResult), Map.copyOf(intervals), List.copyOf(interferenceSets)
        );
    }


    private static Set<String> instructionUses(String raw) {
        String inst = raw.trim();
        Set<String> result = new HashSet<>();

        if (inst.isEmpty() || inst.startsWith("Function ") || inst.startsWith("L ") || inst.startsWith("goto ")) {
            return result;
        }

        if (inst.startsWith("if ")) {
            return extractExpressionVars(conditionPart(inst));
        }

        if (inst.startsWith("assert ")) {
            return extractExpressionVars(inst.substring(7));
        }

        if (inst.startsWith("assume ")) {
            return extractExpressionVars(inst.substring(7));
        }

        if (inst.startsWith("Return")) {
            return extractExpressionVars(inst.substring("Return".length()));
        }

        int equalsIndex = inst.indexOf('=');

        if (equalsIndex >= 0) {

            String left = inst.substring(0, equalsIndex).trim();
            String right = inst.substring(equalsIndex + 1).trim();

            if (left.contains("[")) {
                result.addAll(extractExpressionVars(left));
                result.addAll(extractExpressionVars(right));
            }
            else if (right.startsWith("call ")) {
                result.addAll(extractCallArguments(right));
            }
            else {
                result.addAll(extractExpressionVars(right));
            }

            return result;
        }

        return extractExpressionVars(inst);
    }

    private static Set<String> instructionDefs(String raw) {

        String inst = raw.trim();

        if (inst.startsWith("Function ")) {
            return extractFunctionParameters(inst);
        }

        if (inst.startsWith("L ") || inst.startsWith("goto ") || inst.startsWith("if ") || inst.startsWith("Return") || inst.startsWith("assert ")
                || inst.startsWith("assume ")) {
            return new HashSet<>();
        }

        int equalsIndex = inst.indexOf('=');

        if (equalsIndex < 0) {
            return new HashSet<>();
        }

        String left = inst.substring(0, equalsIndex).trim();

        if (left.contains("[") || left.isEmpty()) {
            return new HashSet<>();
        }

        Set<String> definitions = new HashSet<>();//tuple
        for (String target : left.split("\\s*,\\s*")) {
            if (!target.isBlank()) {
                definitions.add(target.trim());
            }
        }

        return definitions;
    }

    private static Set<String> extractFunctionParameters(String inst) {

        Set<String> result = new HashSet<>();

        int open = inst.indexOf('(');
        int close = inst.indexOf(')', open);

        if (open < 0 || close < 0) {
            return result;
        }
        String parameters = inst.substring(open + 1, close);

        for (String parameter : parameters.split(",")) {
            String name = parameter.trim();

            if (!name.isEmpty()) {
                result.add(name);
            }
        }

        return result;
    }

    private static String conditionPart(String inst) {

        String condition = inst.substring("if ".length()).trim();

        int gotoIndex = condition.lastIndexOf(" goto ");

        if (gotoIndex >= 0) {
            condition = condition.substring(0, gotoIndex);
        }

        return condition;
    }

    private static Set<String> extractCallArguments(String expression) {

        int commaIndex = expression.indexOf(',');

        if (commaIndex < 0) {
            return new HashSet<>();
        }

        return extractExpressionVars(expression.substring(commaIndex + 1));
    }

    private static Set<String> extractExpressionVars(String expression) {
        Set<String> result = new HashSet<>();
        Matcher matcher = VARIABLE_PATTERN.matcher(expression);

        while (matcher.find()) {
            String token = matcher.group();

            if (!KEYWORDS.contains(token)) {
                result.add(token);
            }
        }

        return result;
    }

    private static void addInterferenceSet(List<Set<String>> sets, Set<String> variables) {
        if (!variables.isEmpty()) {
            sets.add(Set.copyOf(variables));
        }
    }

    private static void updateInterval(Map<String, LifeInterval> map, String variable, int index) {
        LifeInterval interval = map.get(variable);

        if (interval == null) {
            map.put(variable, new LifeInterval(variable, index, index));
        }
        else {
            interval.start_life_ind = Math.min(interval.start_life_ind, index);
            interval.end_life_ind = Math.max(interval.end_life_ind, index);
        }
    }

    public Map<String, LifeInterval> countLifenessTime(Block block, Set<String> liveInVars) {

        Map<String, LifeInterval> result = new HashMap<>();

        int size = block.label_body.size();

        for (String variable : liveInVars) {
            result.put(variable, new LifeInterval(variable, 0, size));
        }

        for (int i = 0; i < size; i++) {
            String instruction = block.label_body.get(i);
            Set<String> variables = instructionUses(instruction);

            variables.addAll(instructionDefs(instruction));

            for (String variable : variables) {
                updateInterval(result, variable, i);
            }
        }
        return result;
    }
}
