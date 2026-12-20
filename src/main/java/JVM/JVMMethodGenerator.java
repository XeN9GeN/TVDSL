package JVM;

import AST.Nodes.FunctionNode;
import AST.Nodes.ParamNode;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JVMMethodGenerator implements Opcodes {
    private static final Pattern TEMP_PATTERN = Pattern.compile("\\$t\\d+");
    private static final Pattern CALL_PATTERN = Pattern.compile("^\\s*([\\w$]+)\\s*=\\s*call\\s+(\\w+)");
    private final ClassWriter classWriter;
    private final String owner;
    private final Map<String, String> functionDescriptors;


    public JVMMethodGenerator(ClassWriter classWriter, String owner, Map<String, String> functionDescriptors) {

        if (classWriter == null || owner == null || functionDescriptors == null) {
            throw new IllegalArgumentException("Arguments cannot be null");
        }

        this.classWriter = classWriter;
        this.owner = owner;
        this.functionDescriptors = functionDescriptors;
    }


    public static String createDescriptor(FunctionNode function) {
        if (function == null) {
            throw new IllegalArgumentException("Function cannot be null");
        }

        StringBuilder descriptor = new StringBuilder("(");

        for (ParamNode param : function.params) {
            descriptor.append(JVMTypeMapper.toDescriptor(param.type));
        }

        descriptor.append(")");

        if (function.returns.isEmpty()) {
            descriptor.append("V");
        }
        else if (function.returns.size() == 1) {
            descriptor.append(JVMTypeMapper.toDescriptor(function.returns.get(0).type));
        }
        else {
            if (function.returns.stream().anyMatch(value -> !"int".equals(value.type))) {
                throw new IllegalArgumentException(
                        "Multiple return values must return only int values (JVM ABI: int[])");
            }

            descriptor.append("[I");
        }
        return descriptor.toString();
    }

    public void generate(FunctionNode function, List<String> instructions, Map<String, String> variableTypes) {

        if (function == null || instructions == null || variableTypes == null) {
            throw new IllegalArgumentException("Arguments cannot be null");
        }

        String descriptor = createDescriptor(function);

        Map<String, String> allTypes = new HashMap<>(variableTypes);
        addTemporaryTypes(instructions, allTypes);

        JVMVariableTable variables = new JVMVariableTable(function, allTypes);

        MethodVisitor visitor = classWriter.visitMethod(ACC_PUBLIC | ACC_STATIC, function.name, descriptor,
                null, null);

        visitor.visitCode();

        for (Map.Entry<String, String> entry : variables.getTypes().entrySet()) {
            boolean isParameter = function.params.stream()
                    .anyMatch(param -> param.name.equals(entry.getKey()));

            if ("int[]".equals(entry.getValue()) && !isParameter) {
                visitor.visitInsn(ICONST_0);
                visitor.visitIntInsn(NEWARRAY, T_INT);
                visitor.visitMethodInsn(INVOKESTATIC, "ImmutableIntArray", "of",
                        "([I)LImmutableIntArray;", false);
                visitor.visitVarInsn(ASTORE, variables.getSlot(entry.getKey()));
            }
        }

        JVMInstructionGenerator generator = new JVMInstructionGenerator(visitor, variables, owner,
                Type.getReturnType(descriptor).getDescriptor(), functionDescriptors, function.returns.size());

        generator.generate(instructions);

        visitor.visitMaxs(0, 0);
        visitor.visitEnd();
    }

    private void addTemporaryTypes(List<String> instructions, Map<String, String> variableTypes) {

        for (String instruction : instructions) {
            Matcher callMatcher = CALL_PATTERN.matcher(instruction);

            if (callMatcher.find()) {
                String target = callMatcher.group(1);
                String functionName = callMatcher.group(2);

                if (functionName.equals("length")) {
                    variableTypes.put(target, "int");
                    continue;
                }

                String descriptor = functionDescriptors.get(functionName);

                if (descriptor == null) {
                    throw new IllegalArgumentException("Unknown function: " + functionName);
                }

                String returnDescriptor = Type.getReturnType(descriptor).getDescriptor();

                String type = switch (returnDescriptor) {
                    case "I" -> "int";
                    case "LImmutableIntArray;", "[I" -> "int[]";
                    default -> throw new IllegalArgumentException("Unsupported function return type: " + returnDescriptor);
                };

                variableTypes.put(target, type);
            }
        }

        for (String instruction : instructions) {
            Matcher matcher = TEMP_PATTERN.matcher(instruction);

            while (matcher.find()) {
                variableTypes.putIfAbsent(matcher.group(), "int");
            }
        }
    }
}