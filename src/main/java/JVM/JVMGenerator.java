package JVM;

import AST.Nodes.FunctionNode;
import AST.Nodes.ParamNode;
import AST.Nodes.ProgramNode;
import AST.Nodes.StmtNodes.*;
import AST.NodesInterfaces.StmtNode;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JVMGenerator implements Opcodes {
    private static final Pattern FUNCTION_HEADER = Pattern.compile("^Function\\s+(\\w+)\\s*\\(");
    private final String owner;

    public JVMGenerator(String className) {
        if (className == null || className.isBlank()) {
            throw new IllegalArgumentException("Class name cannot be empty");
        }

        this.owner = className.replace('.', '/');
    }

    public byte[] generate(ProgramNode program, List<String> ir) {
        if (program == null || ir == null) {
            throw new IllegalArgumentException("Arguments cannot be null");
        }

        Map<String, List<String>> functionInstructions = splitInstructions(ir);
        Map<String, FunctionNode> functionsByName = new HashMap<>();

        for (FunctionNode function : program.functions) {
            functionsByName.put(function.name, function);
        }

        Map<String, String> functionDescriptors = new HashMap<>();

        for (FunctionNode function : program.functions) {
            functionDescriptors.put(function.name, JVMMethodGenerator.createDescriptor(function));
        }

        ClassWriter classWriter = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);

        classWriter.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, owner, null, "java/lang/Object", null);

        JVMMethodGenerator methodGenerator = new JVMMethodGenerator(classWriter, owner, functionDescriptors);

        for (FunctionNode function : program.functions) {
            List<String> instructions = functionInstructions.get(function.name);

            if (instructions == null) {
                throw new IllegalArgumentException("IR not found for function: " + function.name);
            }

            Map<String, String> variableTypes = collectVariableTypes(function, functionsByName);

            methodGenerator.generate(function, instructions, variableTypes);
        }

        classWriter.visitEnd();

        return classWriter.toByteArray();
    }

    private Map<String, String> collectVariableTypes(FunctionNode function, Map<String, FunctionNode> functionsByName) {
        Map<String, String> variableTypes = new LinkedHashMap<>();

        for (ParamNode param : function.params) {
            addType(variableTypes, param.name, param.type);
        }

        for (ParamNode returns : function.returns) {
            addType(variableTypes, returns.name, returns.type);
        }

        for (ParamNode use : function.uses) {
            addType(variableTypes, use.name, use.type);
        }

        collectStmt(function.body, variableTypes, functionsByName);

        return variableTypes;
    }

    private void collectStmt(StmtNode stmt, Map<String, String> variableTypes,   Map<String, FunctionNode> functionsByName) {

        if (stmt instanceof BlockNode blockNode) {
            for (StmtNode child : blockNode.statements) {
                collectStmt(child, variableTypes,functionsByName);
            }
        }

        else if (stmt instanceof AssignNode assignNode) {
            String type = assignNode.value.getAnnType();

            if (type == null || type.equals("UNKNOWN")) {
                throw new IllegalStateException("Type was not resolved for variable: " + assignNode.target);
            }

            addType(variableTypes, assignNode.target, type);
        }

        else if (stmt instanceof ArrayAssignNode arrayAssignNode) {
            if (!variableTypes.containsKey(arrayAssignNode.arrayName)) {
                throw new IllegalStateException("Array type was not found: " + arrayAssignNode.arrayName);
            }
        }

        else if (stmt instanceof IfNode ifNode) {
            collectStmt(ifNode.thenBranch, variableTypes, functionsByName);

            if (ifNode.elseBranch != null) {
                collectStmt(ifNode.elseBranch, variableTypes,functionsByName);
            }
        }

        else if (stmt instanceof WhileNode whileNode) {
            collectStmt(whileNode.body, variableTypes, functionsByName);
        }

        else if (stmt instanceof TupleAssignNode tupleAssignNode) {
            String functionName = tupleAssignNode.call.functionName;
            FunctionNode calledFunction = functionsByName.get(functionName);

            if (calledFunction == null) {
                throw new IllegalArgumentException("Unknown function in tuple assignment: " + functionName);
            }
            List<ParamNode> returnedValues = calledFunction.returns;

            if (tupleAssignNode.targets.size() != returnedValues.size()) {
                throw new IllegalArgumentException("Tuple assignment for function '" + functionName
                                + "' expects " + returnedValues.size()
                                + " targets, but " + tupleAssignNode.targets.size()
                                + " were provided");
            }

            for (int i = 0; i < tupleAssignNode.targets.size(); i++) {
                addType(variableTypes, tupleAssignNode.targets.get(i), returnedValues.get(i).type);
            }
        }
    }

    private void addType(Map<String, String> variableTypes, String name, String type) {

        if (name == null || type == null) {
            throw new IllegalArgumentException("Variable name and type cannot be null");
        }

        JVMTypeMapper.toDescriptor(type);

        String previousType = variableTypes.putIfAbsent(name, type);

        if (previousType != null && !previousType.equals(type)) {
            throw new IllegalArgumentException("Conflicting types for variable: " + name);
        }
    }

    private Map<String, List<String>> splitInstructions(List<String> ir) {
        Map<String, List<String>> result = new LinkedHashMap<>();

        String currentFunction = null;

        for (String instruction : ir) {
            Matcher matcher = FUNCTION_HEADER.matcher(instruction);

            if (matcher.find()) {
                currentFunction = matcher.group(1);

                if (result.containsKey(currentFunction)) {
                    throw new IllegalArgumentException("Repeated function in IR: " + currentFunction);
                }

                result.put(currentFunction, new ArrayList<>());
                continue;
            }

            if (currentFunction == null) {
                if (!instruction.isBlank()) {
                    throw new IllegalArgumentException("Instruction before function declaration: " + instruction);
                }
                continue;
            }

            result.get(currentFunction).add(instruction);
        }
        return result;
    }
}