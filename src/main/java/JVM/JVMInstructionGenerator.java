package JVM;

import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JVMInstructionGenerator implements Opcodes {
    private static final Pattern IF_PATTERN = Pattern.compile("^if\\s+(.+?)\\s+(==|!=|<=|>=|<|>)\\s+(.+?)\\s+goto\\s+(\\S+)$");
    private static final Pattern ARRAY_READ = Pattern.compile("^([\\w$]+)\\s*=\\s*([\\w$]+)\\[(.+)]$");
    private static final Pattern ARRAY_WRITE = Pattern.compile("^([\\w$]+)\\[(.+)]\\s*=\\s*(.+)$");
    private static final Pattern BINARY_PATTERN = Pattern.compile("^(.+?)\\s+([+\\-*/%])\\s+(.+)$");


    private final MethodVisitor visitor;
    private final JVMVariableTable variables;
    private final String owner;
    private final String returnDescriptor;
    private final Map<String, String> functionDescriptors;
    private final Map<String, Label> labels = new HashMap<>();


    public JVMInstructionGenerator(MethodVisitor visitor, JVMVariableTable variables, String owner, String returnDescriptor,
            Map<String, String> functionDescriptors) {

        if (visitor == null || variables == null || owner == null || returnDescriptor == null || functionDescriptors == null) {
            throw new IllegalArgumentException("Arguments cannot be null");
        }

        this.visitor = visitor;
        this.variables = variables;
        this.owner = owner;
        this.returnDescriptor = returnDescriptor;
        this.functionDescriptors = functionDescriptors;
    }


    public void generate(List<String> instructions) {
        if (instructions == null) {
            throw new IllegalArgumentException("Instructions cannot be null");
        }

        for (String instruction : instructions) {
            if (instruction.startsWith("L ")) {
                String label = instruction.substring(2).trim();
                labels.putIfAbsent(label, new Label());
            }
        }

        for (String instruction : instructions) {
            generateInstruction(instruction.trim());
        }
    }

    private void generateInstruction(String instruction) {
        if (instruction.isEmpty()) {
            return;
        }

        if (instruction.startsWith("L ")) {
            String name = instruction.substring(2).trim();
            visitor.visitLabel(getLabel(name));
            return;
        }

        if (instruction.startsWith("goto ")) {
            String name = instruction.substring(5).trim();
            visitor.visitJumpInsn(GOTO, getLabel(name));
            return;
        }

        if (instruction.startsWith("if ")) {
            generateConditionalJump(instruction);
            return;
        }

        if (instruction.startsWith("Return")) {
            generateReturn(instruction);
            return;
        }

        if (instruction.startsWith("assert ")) {
            generateAssert(instruction.substring(7).trim());
            return;
        }

        if (instruction.startsWith("assume ")) {
            return;
        }

        generateAssignment(instruction);
    }


    private void generateAssignment(String instruction) {
        int assignmentIndex = instruction.indexOf(" = ");

        if (assignmentIndex < 0) {
            throw new IllegalArgumentException("Unknown IR instruction: " + instruction);
        }

        String target = instruction.substring(0, assignmentIndex).trim();
        String expression = instruction.substring(assignmentIndex + 3).trim();

        if (target.contains(",") && expression.startsWith("call ")) {
            generateTupleFunctionCall(target, expression.substring(5).trim());
            return;
        }

        Matcher arrayWrite = ARRAY_WRITE.matcher(instruction);
        if (arrayWrite.matches()) {
            generateArrayWrite(arrayWrite.group(1), arrayWrite.group(2), arrayWrite.group(3));
            return;
        }

        Matcher arrayRead = ARRAY_READ.matcher(instruction);
        if (arrayRead.matches()) {
            generateArrayRead(arrayRead.group(1),arrayRead.group(2),arrayRead.group(3));
            return;
        }

        if (expression.startsWith("call ")) {
            generateFunctionCall(target, expression.substring(5).trim());
            return;
        }

        Matcher binary = BINARY_PATTERN.matcher(expression);
        if (binary.matches()) {
            generateBinaryOperation(target, binary.group(1).trim(), binary.group(2), binary.group(3).trim());
            return;
        }

        if (expression.startsWith("-")) {
            emitLoadOperand(expression.substring(1).trim());
            visitor.visitInsn(INEG);
            emitStore(target);
            return;
        }

        emitLoadOperand(expression);
        if (variables.getType(target).equals("int[]")) {
            emitArrayCopy();
        }
        emitStore(target);
    }

    private void generateBinaryOperation(String target, String left, String operator, String right) {
        emitLoadOperand(left);
        emitLoadOperand(right);

        switch (operator) {
            case "+" -> visitor.visitInsn(IADD);
            case "-" -> visitor.visitInsn(ISUB);
            case "*" -> visitor.visitInsn(IMUL);
            case "/" -> visitor.visitInsn(IDIV);
            case "%" -> visitor.visitInsn(IREM);
            default -> throw new IllegalArgumentException("Unsupported operator: " + operator);
        }

        emitStore(target);
    }

    private void generateArrayRead(String target, String array, String index) {
        emitLoadOperand(array);
        emitLoadOperand(index);
        visitor.visitInsn(IALOAD);
        emitStore(target);
    }

    private void generateArrayWrite(String array, String index, String value) {
        emitLoadOperand(array);
        emitArrayCopy();

        visitor.visitInsn(DUP);
        emitLoadOperand(index);
        emitLoadOperand(value);
        visitor.visitInsn(IASTORE);

        emitStore(array);
    }

    private void generateFunctionCall(String target, String expression) {
        String[] parts = expression.split(",", 2);
        String functionName = parts[0].trim();

        String descriptor = functionDescriptors.get(functionName);
        if (descriptor == null) {
            if (functionName.equals("length")) {
                generateArrayLength(target, parts);
                return;
            }

            throw new IllegalArgumentException(
                    "Unknown function: " + functionName);
        }

        Type[] argumentTypes = Type.getArgumentTypes(descriptor);
        String[] arguments;

        if (parts.length == 1 || parts[1].isBlank()) {
            arguments = new String[0];
        }
        else {
            arguments = parts[1].split("\\s*,\\s*");
        }

        if (arguments.length != argumentTypes.length) {
            throw new IllegalArgumentException("Wrong number of arguments for function: " + functionName);
        }
        for (int i = 0; i < arguments.length; i++) {
            emitLoadOperand(arguments[i].trim());
        }

        visitor.visitMethodInsn(INVOKESTATIC, owner, functionName, descriptor, false);

        Type returnType = Type.getReturnType(descriptor);
        if (returnType.getSort() == Type.VOID) {
            throw new IllegalArgumentException("Function has no return value: " + functionName);
        }
        if (returnType.getDescriptor().equals("[I")) {
            emitArrayCopy();
        }
        emitStore(target);
    }

    private void generateArrayLength(String target, String[] parts) {
        if (parts.length != 2 || parts[1].isBlank()) {
            throw new IllegalArgumentException("length() expects one array argument");
        }

        emitLoadOperand(parts[1].trim());
        visitor.visitInsn(ARRAYLENGTH);
        emitStore(target);
    }

    private void generateConditionalJump(String instruction) {
        Matcher matcher = IF_PATTERN.matcher(instruction);

        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid conditional jump: " + instruction);
        }

        String left = matcher.group(1).trim();
        String operator = matcher.group(2);
        String right = matcher.group(3).trim();
        String label = matcher.group(4);

        emitLoadOperand(left);
        emitLoadOperand(right);

        int opcode = switch (operator) {
            case "==" -> IF_ICMPEQ;
            case "!=" -> IF_ICMPNE;
            case "<" -> IF_ICMPLT;
            case "<=" -> IF_ICMPLE;
            case ">" -> IF_ICMPGT;
            case ">=" -> IF_ICMPGE;
            default -> throw new IllegalArgumentException("Unsupported comparison: " + operator);
        };

        visitor.visitJumpInsn(opcode, getLabel(label));
    }

    private void generateAssert(String predicate) {
        if (predicate.equals("true")) {
            return;
        }

        if (predicate.equals("false")) {
            visitor.visitTypeInsn(NEW, "java/lang/AssertionError");
            visitor.visitInsn(DUP);
            visitor.visitMethodInsn(INVOKESPECIAL, "java/lang/AssertionError", "<init>", "()V", false);
            visitor.visitInsn(ATHROW);
            return;
        }

        Matcher matcher = Pattern.compile("^(.+?)\\s+(==|!=|<=|>=|<|>)\\s+(.+)$").matcher(predicate);

        if (!matcher.matches()) {
            throw new IllegalArgumentException(
                    "Invalid assert predicate: " + predicate);
        }

        emitLoadOperand(matcher.group(1).trim());
        emitLoadOperand(matcher.group(3).trim());

        String operator = matcher.group(2);

        int opcode = switch (operator) {
            case "==" -> IF_ICMPEQ;
            case "!=" -> IF_ICMPNE;
            case "<" -> IF_ICMPLT;
            case "<=" -> IF_ICMPLE;
            case ">" -> IF_ICMPGT;
            case ">=" -> IF_ICMPGE;
            default -> throw new IllegalArgumentException("Unsupported assertion operator: " + operator);
        };

        Label success = new Label();
        visitor.visitJumpInsn(opcode, success);

        visitor.visitTypeInsn(NEW, "java/lang/AssertionError");
        visitor.visitInsn(DUP);
        visitor.visitMethodInsn(INVOKESPECIAL, "java/lang/AssertionError", "<init>", "()V", false);
        visitor.visitInsn(ATHROW);

        visitor.visitLabel(success);
    }

    private void generateReturn(String instruction) {
        String value = instruction.substring("Return".length()).trim();

        if (returnDescriptor.equals("V")) {
            if (!value.isEmpty()) {
                throw new IllegalArgumentException("Void method cannot return a value");
            }
            visitor.visitInsn(RETURN);
            return;
        }

        if (value.isEmpty()) {
            throw new IllegalArgumentException("Expected return value");
        }

        if (returnDescriptor.equals("[Ljava/lang/Object;")) {//tuple
            String[] values = value.split("\\s*,\\s*");

            visitor.visitIntInsn(BIPUSH, values.length);
            visitor.visitTypeInsn(ANEWARRAY, "java/lang/Object");

            for (int i = 0; i < values.length; i++) {
                visitor.visitInsn(DUP);
                emitConstant(i);

                emitLoadOperand(values[i]);

                String type = variables.getType(values[i]);

                if (type.equals("int")) {
                    visitor.visitMethodInsn(INVOKESTATIC, "java/lang/Integer", "valueOf",
                            "(I)Ljava/lang/Integer;", false);
                }
                else if (!type.equals("int[]")) {
                    throw new IllegalArgumentException("Unsupported tuple return type: " + type);
                }

                visitor.visitInsn(AASTORE);
            }

            visitor.visitInsn(ARETURN);
            return;
        }

        if (value.contains(",")) {
            throw new IllegalArgumentException("Expected exactly one return variable");
        }

        emitLoadOperand(value);

        if (returnDescriptor.equals("I")) {
            visitor.visitInsn(IRETURN);
        } else {
            visitor.visitInsn(ARETURN);
        }
    }

    private void generateTupleFunctionCall(String targetsText, String expression) {

        String[] parts = expression.split(",", 2);
        String functionName = parts[0].trim();

        String descriptor = functionDescriptors.get(functionName);
        if (descriptor == null) {
            throw new IllegalArgumentException(
                    "Unknown function: " + functionName
            );
        }
        if (!Type.getReturnType(descriptor).getDescriptor().equals("[Ljava/lang/Object;")) {
            throw new IllegalArgumentException(
                    "Function does not return multiple values: " + functionName);
        }

        Type[] argumentTypes = Type.getArgumentTypes(descriptor);
        String[] arguments = parts.length > 1 ? parts[1].split("\\s*,\\s*") : new String[0];

        if (arguments.length != argumentTypes.length) {
            throw new IllegalArgumentException("Wrong number of arguments for function: " + functionName);
        }

        for (String argument : arguments) {
            emitLoadOperand(argument.trim());
        }
        visitor.visitMethodInsn(INVOKESTATIC, owner, functionName, descriptor, false);

        String[] targets = targetsText.split("\\s*,\\s*");

        for (int i = 0; i < targets.length; i++) {
            String target = targets[i].trim();
            String targetType = variables.getType(target);

            visitor.visitInsn(DUP);
            emitConstant(i);
            visitor.visitInsn(AALOAD);

            if (targetType.equals("int")) {
                visitor.visitTypeInsn(CHECKCAST, "java/lang/Integer");
                visitor.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Integer", "intValue",
                        "()I", false);
            }
            else if (targetType.equals("int[]")) {
                visitor.visitTypeInsn(CHECKCAST, "[I");
                emitArrayCopy();
            }
            else {
                throw new IllegalArgumentException("Unsupported tuple target type: " + targetType);
            }

            emitStore(target);
        }
        visitor.visitInsn(POP);
    }

    private void emitLoadOperand(String operand) {
        try {
            int value = Integer.parseInt(operand);
            emitConstant(value);
            return;
        }
        catch (NumberFormatException ignored) {}

        int slot = variables.getSlot(operand);
        String type = variables.getType(operand);

        if (type.equals("int")) {
            visitor.visitVarInsn(ILOAD, slot);
        } else if (type.equals("int[]")) {
            visitor.visitVarInsn(ALOAD, slot);
        } else {
            throw new IllegalArgumentException("Unsupported variable type: " + type);
        }
    }

    private void emitStore(String variable) {
        int slot = variables.getSlot(variable);
        String type = variables.getType(variable);

        if (type.equals("int")) {
            visitor.visitVarInsn(ISTORE, slot);
        } else if (type.equals("int[]")) {
            visitor.visitVarInsn(ASTORE, slot);
        } else {
            throw new IllegalArgumentException("Unsupported variable type: " + type);
        }
    }

    private void emitConstant(int value) {
        if (value >= -1 && value <= 5) {
            visitor.visitInsn(ICONST_0 + value);
        } else if (value >= Byte.MIN_VALUE && value <= Byte.MAX_VALUE) {
            visitor.visitIntInsn(BIPUSH, value);
        } else if (value >= Short.MIN_VALUE && value <= Short.MAX_VALUE) {
            visitor.visitIntInsn(SIPUSH, value);
        } else {
            visitor.visitLdcInsn(value);
        }
    }

    private void emitArrayCopy() {
        visitor.visitInsn(DUP);
        visitor.visitInsn(ARRAYLENGTH);

        visitor.visitMethodInsn(INVOKESTATIC, "java/util/Arrays", "copyOf", "([II)[I", false
        );
    }

    private Label getLabel(String name) {
        Label label = labels.get(name);

        if (label == null) {
            throw new IllegalArgumentException("Unknown label: " + name);
        }

        return label;
    }
}