
package HW4.Optimizations;

import HW4.Blocks.Block;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class LDCE {
    public static boolean applyDCE(Block block, Set<String> liveOutVars) {
        boolean changed = false;
        Set<String> live = new HashSet<>(liveOutVars);

        for (int i = block.label_body.size() - 1; i >= 0; i--) {
            String inst = block.label_body.get(i);

            if (inst.startsWith("if ")) {
                extractConditionVars(inst, live);
                continue;
            }

            if (inst.startsWith("assert ") || inst.startsWith("assume ")) {
                extractVars(inst.substring(inst.indexOf(' ') + 1), live);
                continue;
            }

            if (inst.startsWith("Return")) {
                extractVars(inst.substring("Return".length()), live);
                continue;
            }

            if (inst.contains("=")) {
                String[] parts = inst.split("=", 2);
                String left = parts[0].trim();
                String right = parts[1].trim();

                if (left.contains("[")) {
                    extractVars(left, live);
                    extractVars(right, live);
                    continue;
                }

                boolean resultIsLive = removeTargets(left, live);//usable/call func/exception
                boolean must_keep = resultIsLive || right.startsWith("call ") || mayThrow(right);
                if(!must_keep){
                    block.label_body.remove(i);
                    changed = true;
                    continue;
                }

                if (right.startsWith("call ")) {
                    extractCallVars(right, live);
                } else {
                    extractVars(right, live);
                }
                continue;
            }

            if (inst.startsWith("goto ") || inst.startsWith("L ") ||
                    inst.startsWith("Function ")) {
                continue;
            }

            extractVars(inst, live);
        }

        return changed;
    }


    public static void updateLiveness(String inst, Set<String> live) {
        if (inst.startsWith("if ")) {
            extractConditionVars(inst, live);
            return;
        }

        if (inst.startsWith("assert ") || inst.startsWith("assume ")) {
            extractVars(inst.substring(inst.indexOf(' ') + 1), live);
            return;
        }

        if (inst.startsWith("Return")) {
            extractVars(inst.substring("Return".length()), live);
            return;
        }

        if (inst.contains("=")) {
            String[] parts = inst.split("=", 2);

            String left = parts[0].trim();
            String right = parts[1].trim();

            if (left.contains("[")) {
                extractVars(left, live);
                extractVars(right, live);
            } else {
                removeTargets(left, live);

                if (right.startsWith("call ")) {
                    extractCallVars(right, live);
                } else {
                    extractVars(right, live);
                }
            }
        }
    }

    private static void extractCallVars(String inst, Set<String> usedVars) {
        int callIndex = inst.indexOf("call");

        if (callIndex == -1) {
            return;
        }

        int commaIndex = inst.indexOf(",", callIndex);

        if (commaIndex == -1) {
            return;
        }

        extractVars(inst.substring(commaIndex + 1), usedVars);
    }


    static void extractVars(String inst, Set<String> usedVars) {
        Pattern pattern = Pattern.compile("[a-zA-Z_$][a-zA-Z0-9_$]*");
        Matcher matcher = pattern.matcher(inst);

        while (matcher.find()) {
            String token = matcher.group();

            if (token.equals("L") || token.equals("goto") ||
                    token.equals("if") || token.equals("call") ||
                    token.equals("Function") || token.equals("assert") ||
                    token.equals("assume") || token.equals("Return") ||
                    token.equals("true") || token.equals("false") ||
                    token.equals("and") || token.equals("or") ||
                    token.equals("not")) {
                continue;
            }

            usedVars.add(token);
        }
    }

    private static void extractConditionVars(String instruction, Set<String> usedVars) {
        String condition = instruction.substring("if ".length()).trim();
        int gotoIndex = condition.lastIndexOf(" goto ");

        if (gotoIndex >= 0) {
            condition = condition.substring(0, gotoIndex);
        }

        extractVars(condition, usedVars);
    }

    private static boolean removeTargets(String left, Set<String> live) {
        boolean resultIsLive = false;

        for (String target : left.split("\\s*,\\s*")) {
            resultIsLive |= live.remove(target.trim());
        }

        return resultIsLive;
    }

    private static final Pattern THROWING_OPERATOR = Pattern.compile("\\s[/%]\\s");
    private static boolean mayThrow(String expression) {
        if (THROWING_OPERATOR.matcher(expression).find()) {
            return true;
        }
        return expression.contains("[") && expression.contains("]");
    }
}
