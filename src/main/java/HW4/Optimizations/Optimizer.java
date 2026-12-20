package HW4.Optimizations;

import HW4.Blocks.Block;
import TV.TranslationValidator;
import TV.ValidationResult;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class Optimizer {
    private final Predicate<Block> applyFoldConst = FoldConst::applyFoldConst;
    private final Predicate<Block> applySimAlg = SimplifyAlgem::applySimAlg;
    private final BiPredicate<Block, Set<String>> applyDCE = LDCE::applyDCE;
    private final TranslationValidator validator;
    private final List<ValidationResult> validationResults = new ArrayList<>();

    public Optimizer() {
        this(new TranslationValidator());
    }

    public Optimizer(TranslationValidator validator) {
        this.validator = Objects.requireNonNull(validator);
    }

    public List<ValidationResult> getValidationResults() {
        return List.copyOf(validationResults);
    }

    public void optimize(List<Block> blockList, boolean foldConst, boolean simpleAlg, boolean DCE, Set<String> liveOutVars) {
        if (blockList == null || blockList.isEmpty()) {
            return;
        }

        int blockCount = blockList.size();

        List<Set<String>> liveIn = new ArrayList<>();
        List<Set<String>> liveOut = new ArrayList<>();

        for (int i = 0; i < blockCount; i++) {
            liveIn.add(new HashSet<>());
            liveOut.add(new HashSet<>());
        }

        boolean changed = true;

        while (changed) {
            changed = false;

            for (Block block : blockList) {
                if (foldConst && applyValidated(block, "FoldConst", Set.of(), true, () -> applyFoldConst.test(block))) {
                    changed = true;
                }

                if (simpleAlg && applyValidated(block, "SimplifyAlgem", Set.of(), true, () -> applySimAlg.test(block))) {
                    changed = true;
                }
            }

            if (DCE) {
                boolean livenessChanged = true;

                while (livenessChanged) {
                    livenessChanged = false;

                    for (int i = blockCount - 1; i >= 0; i--) {
                        Block block = blockList.get(i);
                        Set<String> newLiveOut = new HashSet<>();

                        if (block.blocks_to.isEmpty() && liveOutVars != null) {
                            newLiveOut.addAll(liveOutVars);
                        }

                        for (Block successor : block.blocks_to) {
                            int successorIndex = blockList.indexOf(successor);

                            if (successorIndex != -1) {
                                newLiveOut.addAll(liveIn.get(successorIndex));
                            }
                        }

                        Set<String> newLiveIn = new HashSet<>(newLiveOut);

                        for (int j = block.label_body.size() - 1; j >= 0; j--) {
                            LDCE.updateLiveness(block.label_body.get(j), newLiveIn);
                        }

                        if (!newLiveOut.equals(liveOut.get(i))) {
                            liveOut.set(i, newLiveOut);
                            livenessChanged = true;
                        }

                        if (!newLiveIn.equals(liveIn.get(i))) {
                            liveIn.set(i, newLiveIn);
                            livenessChanged = true;
                        }
                    }
                }

                for (int i = blockCount - 1; i >= 0; i--) {
                    Block block = blockList.get(i);
                    Set<String> observable = Set.copyOf(liveOut.get(i));

                    if (applyValidated(block, "LDCE", observable, false, () -> applyDCE.test(block, observable))) {
                        changed = true;
                    }
                }
            }
        }
    }

    private boolean applyValidated(
            Block block,
            String passName,
            Set<String> observableVariables,
            boolean compareAllAssigned,
            Supplier<Boolean> optimization) {

        List<String> before = new ArrayList<>(block.label_body);
        if (!optimization.get()) {
            return false;
        }

        ValidationResult result = validator.validate(before, block.label_body, observableVariables, compareAllAssigned)
                .withContext(passName, block.label);
        validationResults.add(result);

        if (result.isEquivalent()) {
            return true;
        }

        block.label_body.clear();
        block.label_body.addAll(before);
        return false;
    }
}
