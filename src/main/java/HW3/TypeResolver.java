package HW3;
import AST.Nodes.ExprNodes.*;
import AST.Nodes.FunctionNode;
import AST.NodesInterfaces.ExprNode;
import java.util.List;
import java.util.Map;

//возврат типа любого узла; проверка внутри выражений(корректны ли они по типам);
//неизвестные переменные и тд
public class TypeResolver {
    private final List<SemanticError> errors;
    private final Map<String, FunctionNode> global_functs;

    public TypeResolver(List<SemanticError> err, Map<String, FunctionNode> glb){
        this.errors = err;
        this.global_functs = glb;
    }

    public String resolveType(ExprNode expr, Scope scope){
        if(expr == null)
            return Scope.UNKNOWN;

        String resolveType = Scope.UNKNOWN;

        if(expr instanceof IntNode){
            resolveType = Scope.INT;
        }

        else if (expr instanceof VarNode){
            String name = (((VarNode) expr).name);
            String type = scope.getType(name);
            if(type!=null)
                resolveType = type;

            else if (!global_functs.containsKey(name)) {//before announcement
                errors.add(new SemanticError("Unknown variable: '" + name + "'", ((VarNode) expr).line,((VarNode) expr).col));
            }
        }

        else if (expr instanceof BinaryOpNode){
            String leftT = resolveType(((BinaryOpNode) expr).l, scope);
            String rightT = resolveType(((BinaryOpNode) expr).r, scope);

            if ((!leftT.equals(Scope.INT) && !leftT.equals(Scope.UNKNOWN)) ||
                    (!rightT.equals(Scope.INT) && !rightT.equals(Scope.UNKNOWN))) {
                errors.add(new SemanticError("Operator '" + ((BinaryOpNode) expr).op + "' requires int operands", ((BinaryOpNode) expr).line,((BinaryOpNode) expr).col));
            }
            resolveType = (leftT.equals(Scope.UNKNOWN) || rightT.equals(Scope.UNKNOWN))
                    ? Scope.UNKNOWN
                    : Scope.INT;
        }

        else if (expr instanceof UnaryOpNode){
            String operT = resolveType(((UnaryOpNode) expr).expr, scope);
            if (!operT.equals(Scope.INT) && !operT.equals(Scope.UNKNOWN)) {
                errors.add(new SemanticError("Unary minus requires int", ((UnaryOpNode)expr).line, ((UnaryOpNode)expr).col));
            }
            resolveType = Scope.INT;
        }

        else if (expr instanceof ArrayAccessNode){// x = a[1]
            ArrayAccessNode arr = (ArrayAccessNode) expr;
            String arrayT = scope.getType(arr.arrayName);

            if (arrayT == null) {
                errors.add(new SemanticError("Unknown array: '" + arr.arrayName + "'", arr.line, arr.col));
            }
            else if (!arrayT.equals(Scope.INT_ARRAY) && !arrayT.equals(Scope.UNKNOWN)) {
                errors.add(new SemanticError("Variable '" + arr.arrayName + "' is not an array (int[])", arr.line, arr.col));
            }

            String indexT = resolveType(arr.index, scope);
            if (!indexT.equals(Scope.INT) && !indexT.equals(Scope.UNKNOWN)) {
                errors.add(new SemanticError("Array index must be int", arr.line, arr.col));
            }
            resolveType = Scope.INT;
        }

        else if (expr instanceof FuncCallNode call) {
            if (call.functionName.equals("length")) {
                validateCallArguments(call, scope);
                resolveType = Scope.INT;
            }
            else {
                FunctionNode target = validateCallArguments(call, scope);

                if (target != null) {
                    if (target.returns.size() > 1) {
                        errors.add(new SemanticError("Function '" + call.functionName + "' returns multiple values; use tuple assignment",
                                call.line, call.col));
                    }
                    else if (target.returns.size() == 1) {
                        resolveType = target.returns.get(0).type;
                    }
                    else {
                        errors.add(new SemanticError("Function '" + call.functionName + "' does not return a value",
                                call.line, call.col));
                    }
                }
            }
        }

        expr.setAnnType(resolveType);
        return resolveType;
    }



    public FunctionNode validateCallArguments(FuncCallNode call, Scope scope) {
        if (call.functionName.equals("length")) {
            if (call.args.size() != 1) {
                errors.add(new SemanticError("length() takes exactly 1 argument", call.line, call.col));
            }
            else {
                String argType = resolveType(call.args.get(0), scope);

                if (!argType.equals(Scope.INT_ARRAY) && !argType.equals(Scope.UNKNOWN)) {
                    errors.add(new SemanticError("length() takes only int[]", call.line, call.col));
                }
            }
            return null;
        }

        FunctionNode target = global_functs.get(call.functionName);

        if (target == null) {
            errors.add(new SemanticError("Unknown function: '" + call.functionName + "'", call.line, call.col));
            return null;
        }

        if (call.args.size() != target.params.size()) {
            errors.add(new SemanticError("Function '" + call.functionName + "' expects " + target.params.size()
                    + " arguments, but " + call.args.size() + " were passed", call.line, call.col));
            return target;
        }

        for (int i = 0; i < call.args.size(); i++) {
            String actualType = resolveType(call.args.get(i), scope);
            String expectedType = target.params.get(i).type;

            if (!actualType.equals(expectedType) && !actualType.equals(Scope.UNKNOWN)) {
                errors.add(new SemanticError("Argument " + (i + 1) + " of function '" + call.functionName + "' expects "
                                + expectedType + ", but " + actualType + " was passed", call.line, call.col));
            }
        }
        return target;
    }
}