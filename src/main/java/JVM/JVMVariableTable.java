package JVM;
import AST.Nodes.FunctionNode;
import AST.Nodes.ParamNode;

import java.util.LinkedHashMap;
import java.util.Map;


public class JVMVariableTable {
    private final Map<String, Integer> slots = new LinkedHashMap<>();
    private final Map<String, String> types = new LinkedHashMap<>();

    public JVMVariableTable(FunctionNode function, Map<String, String> variableTypes) {

        if (function == null || variableTypes == null) {
            throw new IllegalArgumentException("Function and variable types cannot be null");
        }

        for (ParamNode param : function.params) {
            addVariable(param.name, param.type);
        }

        for (ParamNode returns : function.returns) {
            addVariable(returns.name, returns.type);
        }

        variableTypes.keySet().stream().sorted().forEach(name -> addVariable(name, variableTypes.get(name)));
    }

    private void addVariable(String name, String type) {
        if (name == null || type == null) {
            throw new IllegalArgumentException("Variable name and type cannot be null");
        }

        JVMTypeMapper.toDescriptor(type);

        if (types.containsKey(name)) {
            if (!types.get(name).equals(type)) {
                throw new IllegalArgumentException(
                        "Conflicting types for variable: " + name);
            }
            return;
        }

        slots.put(name, slots.size());
        types.put(name, type);
    }

    public int getSlot(String name) {
        Integer slot = slots.get(name);

        if (slot == null) {
            throw new IllegalArgumentException("Unknown variable: " + name);
        }

        return slot;
    }

    public String getType(String name) {
        String type = types.get(name);

        if (type == null) {
            throw new IllegalArgumentException("Unknown variable: " + name);
        }

        return type;
    }

    public int getMaxLocals() {
        return slots.size();
    }

    public Map<String, Integer> getSlots() {
        return Map.copyOf(slots);
    }

    public Map<String, String> getTypes() {
        return Map.copyOf(types);
    }
}
