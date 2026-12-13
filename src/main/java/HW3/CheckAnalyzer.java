package HW3;

import AST.Nodes.ExprNodes.*;
import AST.Nodes.FunctionNode;

import AST.Nodes.*;
import AST.Nodes.PredNodes.ComparisonNode;
import AST.Nodes.PredNodes.LogicalOpNode;
import AST.Nodes.PredNodes.NotNode;
import AST.Nodes.StmtNodes.*;
import AST.NodesInterfaces.PredNode;
import AST.NodesInterfaces.StmtNode;

import java.util.*;

//объявление имён, проверка повторных; типы сравнений;
//обход оперов и предикатов на можно/нельзя так сделать
public class CheckAnalyzer {
    private final List<SemanticError> errors = new ArrayList<>();
    public final Map<java.lang.String, FunctionNode> global_funcs = new HashMap<>();
    private final Set<String> declaredLocals = new HashSet<>();

    private final Scope globalfunc_scope = new Scope(null);
    public Scope lastProcessedScope;

    private final TypeResolver typeResolver;



    public CheckAnalyzer(){
        this.typeResolver = new TypeResolver(errors, global_funcs);
    }

    public List<SemanticError> getErrors(){
        return errors;
    }



    public void analyze(ProgramNode programm){
        for(FunctionNode f: programm.functions){
            if(global_funcs.containsKey(f.name)){
                errors.add(new SemanticError("repeated announs: '" + f.name + "'", f.line, f.col));
            }
            else{
                global_funcs.put(f.name, f);
                globalfunc_scope.declare(f.name, "function");
            }
        }

        for(FunctionNode f: programm.functions){
            analyzeFunc(f);
        }
    }

    public void analyzeFunc(FunctionNode f){
        Scope local_scope = new Scope(globalfunc_scope);
        declaredLocals.clear();

        if (f.returns.size() > 1
                && f.returns.stream().anyMatch(value -> !Scope.INT.equals(value.type))) {
            errors.add(new SemanticError(
                    "Functions with multiple return values must return only int values (JVM ABI: int[])",
                    f.line,
                    f.col
            ));
        }

        for(ParamNode p: f.params){//read only
            if(local_scope.isDeclared(p.name)){
                errors.add(new SemanticError("Repeated declaration of name: '" + p.name + "'", p.line, p.col));
            }
            local_scope.declare(p.name, p.type, true);
        }

        for(ParamNode p: f.returns){
            if(local_scope.isDeclared(p.name)){
                errors.add(new SemanticError("Repeated declaration of name: '" + p.name + "'", p.line, p.col));
            }
            local_scope.declare(p.name, p.type, false);
        }

        for(ParamNode p: f.uses){
            if(local_scope.isDeclared(p.name)){
                errors.add(new SemanticError("Repeated declaration of name: '" + p.name + "'", p.line, p.col));
            }
            local_scope.declare(p.name, p.type, false);
        }

        if(f.requires!=null) visitPred(f.requires, local_scope);
        if(f.ensures!=null) visitPred(f.ensures, local_scope);

        visitStmt(f.body, local_scope);


        for(String name: declaredLocals){//bonus
            if(Scope.UNKNOWN.equals(local_scope.getType(name))){
                errors.add(new SemanticError("Coundnt withdraw type of local var: '" + name + "'", 0,0));
            }
        }
        this.lastProcessedScope = local_scope;
    }

    private void visitStmt(StmtNode stmt, Scope loc_scope){
        if(stmt instanceof BlockNode){
            for(StmtNode s: ((BlockNode) stmt).statements){
                visitStmt(s, loc_scope);
            }
        }

        else if(stmt instanceof AssignNode) {//x = a[1]
            AssignNode asg = (AssignNode) stmt;

            String leftType = loc_scope.getType(asg.target);
            String rightType = typeResolver.resolveType(asg.value, loc_scope);

            if (leftType == null) {//первое присваивание без аннотации(объявление)
                declaredLocals.add((asg.target));

                if(!rightType.equals(Scope.UNKNOWN)){
                    //bonus
                    loc_scope.declare(asg.target, rightType);
                }
                else loc_scope.declare(asg.target, Scope.UNKNOWN);
            }
            else if (leftType.equals(Scope.UNKNOWN)){//have announcement without type
                if(!rightType.equals(Scope.UNKNOWN)){
                    loc_scope.declare(asg.target, rightType);//rewrite
                }
            }

            else if(loc_scope.isReadOnly(asg.target)){
                errors.add(new SemanticError("Cant assign for read-only parameter: '" + asg.target + "'",
                        asg.line, asg.col));
            }

            else {
                if (!leftType.equals(Scope.UNKNOWN) && !rightType.equals(Scope.UNKNOWN) && !leftType.equals(rightType)) {
                    errors.add(new SemanticError("Incompatible types in assignment: cannot assign " + rightType + " to " + leftType, asg.line, asg.col));
                }
            }
        }

        else if(stmt instanceof ArrayAssignNode){//a[1] = x
            ArrayAssignNode arrayAssignNode = (ArrayAssignNode) stmt;

            if(loc_scope.isReadOnly(arrayAssignNode.arrayName)){
                errors.add(new SemanticError("Cant assign array read-only parameter: '" + arrayAssignNode.arrayName + "'", arrayAssignNode.line, arrayAssignNode.col));
            }

            String type = loc_scope.getType(arrayAssignNode.arrayName);

            if(type == null){
                errors.add(new SemanticError("unknown array: '" + arrayAssignNode.arrayName + "'", arrayAssignNode.line, arrayAssignNode.col));

            }
            else if(!type.equals(Scope.INT_ARRAY)){
                errors.add(new SemanticError("Variable '" + arrayAssignNode.arrayName + "' is not an array", arrayAssignNode.line, arrayAssignNode.col));
            }

            String indexType = typeResolver.resolveType(arrayAssignNode.index, loc_scope);
            if (!indexType.equals(Scope.INT) && !indexType.equals(Scope.UNKNOWN)) {
                errors.add(new SemanticError("Array index must be of type int", arrayAssignNode.line, arrayAssignNode.col));
            }

            String valueType = typeResolver.resolveType(arrayAssignNode.value, loc_scope);
            if (!valueType.equals(Scope.INT) && !valueType.equals(Scope.UNKNOWN)) {
                errors.add(new SemanticError("Array value must be of type int", arrayAssignNode.line, arrayAssignNode.col));
            }
        }

        else if(stmt instanceof IfNode){
            IfNode ifNode = (IfNode) stmt;
            visitPred(ifNode.condition, loc_scope);
            visitStmt(ifNode.thenBranch, loc_scope);
            if(ifNode.elseBranch != null) visitStmt(ifNode.elseBranch, loc_scope);
        }

        else if(stmt instanceof WhileNode){
            WhileNode whileNode = (WhileNode) stmt;
            visitPred(whileNode.condition, loc_scope);
            if(whileNode.invariant != null) visitPred(whileNode.invariant, loc_scope);
            visitStmt(whileNode.body, loc_scope);
        }

        else if(stmt instanceof AssertNode){
            visitPred(((AssertNode) stmt).predicate,loc_scope);
        }
        else if(stmt instanceof  AssumeNode){
            visitPred(((AssumeNode) stmt).predicate,loc_scope);
        }

        else if(stmt instanceof TupleAssignNode tupleAssignNode){
            visitTupleAssign(tupleAssignNode, loc_scope);
        }
    }

    public void visitPred(PredNode pred, Scope scope){
        if (pred instanceof ComparisonNode) {
            ComparisonNode cmp = (ComparisonNode) pred;

            String leftT = typeResolver.resolveType(cmp.left, scope);
            String rightT = typeResolver.resolveType(cmp.right, scope);

            if ((!leftT.equals(Scope.INT) && !leftT.equals(Scope.UNKNOWN)) || (!rightT.equals(Scope.INT) && !rightT.equals(Scope.UNKNOWN))) {
                errors.add(new SemanticError("Comparison operator '" + cmp.op + "' requires int operands", cmp.line, cmp.col));
            }
        }

        else if (pred instanceof LogicalOpNode) {
            visitPred(((LogicalOpNode) pred).left, scope);
            visitPred(((LogicalOpNode) pred).right, scope);
        }
        else if (pred instanceof NotNode) {
            visitPred(((NotNode) pred).expr, scope);
        }
    }

    private void visitTupleAssign(TupleAssignNode tupleAssignNode, Scope loc_scope) {
        FuncCallNode call = tupleAssignNode.call;

        FunctionNode calledFunction = global_funcs.get(call.functionName);

        if (calledFunction == null) {
            typeResolver.validateCallArguments(call, loc_scope);

            if (call.functionName.equals("length")) {
                errors.add(new SemanticError("length() returns one value and cannot be used in tuple assignment",
                        call.line, call.col));
            }
            return;
        }
        typeResolver.validateCallArguments(call, loc_scope);

        List<ParamNode> returns = calledFunction.returns;

        if (tupleAssignNode.targets.size() != returns.size()) {
            errors.add(new SemanticError("Function '" + call.functionName + "' returns " + returns.size() + " values, but tuple assignment has "
                            + tupleAssignNode.targets.size() + " targets", call.line, call.col));
            return;
        }

        Set<String> seenTargets = new HashSet<>();

        for (int i = 0; i < tupleAssignNode.targets.size(); i++) {
            String target = tupleAssignNode.targets.get(i);
            String returnedType = returns.get(i).type;

            if (!seenTargets.add(target)) {
                errors.add(new SemanticError("Repeated target in tuple assignment: '" + target + "'",
                        call.line, call.col));
                continue;
            }

            String existingType = loc_scope.getType(target);

            if (loc_scope.isReadOnly(target)) {
                errors.add(new SemanticError(
                        "Cant assign for read-only parameter: '" + target + "'", call.line, call.col));
                continue;
            }

            if (existingType == null) {
                declaredLocals.add(target);
                loc_scope.declare(target, returnedType);
            }

            else if (existingType.equals(Scope.UNKNOWN)) {
                loc_scope.declare(target, returnedType);
            }

            else if (!existingType.equals(returnedType)) {
                errors.add(new SemanticError("Incompatible types in tuple assignment to '" + target + "': expected " + existingType
                                + ", but function returns " + returnedType, call.line, call.col));
            }
        }
    }
}