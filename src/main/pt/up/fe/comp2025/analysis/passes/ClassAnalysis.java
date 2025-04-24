package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static pt.up.fe.comp2025.ast.Kind.RETURN_STMT;
import static pt.up.fe.comp2025.ast.Kind.STMT;


public class ClassAnalysis extends AnalysisVisitor {

    List<String> listOfImports = new ArrayList<>();
    Map<String, String> listOfVars = new HashMap<>();
    private String currentMethod;
    List<String> currentListOfParams = new ArrayList<>();
    private final Map<String, Boolean> staticMethods = new HashMap<>();


    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_CALL_EXPR, this::visitMethodCallExpr);
        addVisit(Kind.NEW_OBJECT_EXPR, this::visitNewObjectExpr);
        addVisit(RETURN_STMT, this::visitReturnStmt);
        addVisit(Kind.IMPORT_DECL, this::visitImportDecl);
        addVisit(Kind.METHOD_DECL, this::visitMethodDecl);
        addVisit(Kind.PARAM_LIST, this::visitParamList);
        addVisit(Kind.VAR_DECL, this::visitVarDecl);
        addVisit(Kind.THIS_EXPR, this::visitThisExpr);
    }

    private Void visitMethodCallExpr(JmmNode node, SymbolTable table) {
        String className = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table).getName();
        String methodName = node.get("methodName");

        if (table.getClassName().equals(className) && table.getMethods().contains(methodName)) {
            // Verifica se o metodo atual é estático e o chamado é não-estático
            /*
            boolean callerIsStatic = staticMethods.getOrDefault(currentMethod, false);
            boolean calleeIsStatic = staticMethods.getOrDefault(methodName, false);
            if (callerIsStatic && !calleeIsStatic) {
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        node.getLine(),
                        node.getColumn(),
                        "Cannot call non-static method '" + methodName + "' from static method '" + currentMethod + "'.",
                        null
                ));
                return null;
            }
            */

            List<JmmNode> methodArgs = node.getChildren().subList(1, node.getNumChildren());
            List<Symbol> methodParams = table.getParameters(methodName);

            if (!compatibleArgs(methodArgs, methodParams, table)) {
                addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                        "The method "+ methodName +" has incompatible arguments.", null));
            }
            return null;
        }

        if (table.getImports().contains(className) || table.getSuper() != null) {
            return null;
        }

        addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                "The method "+ methodName +" is used on class "+ className +" , but it is not declared.", null));

        return null;
    }

    private Void visitNewObjectExpr(JmmNode node, SymbolTable table) {
        String className = node.get("className");
        if (!table.getImports().contains(className) && !className.equals(table.getClassName())
                && classIsSuper(className, table)) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "The class "+ className +" is referenced but could not be found.", null));
        }
        return null;
    }

    private Void visitReturnStmt(JmmNode node, SymbolTable table) {
        JmmNode methodNode = node.getAncestor(Kind.METHOD_DECL).orElse(null);
        JmmNode returnExprNode = node.getChild(0);
        if (methodNode == null) return null;

        if (node.getChild(0).getKind().equals("MethodCallExpr")) {
            var methodCall = node.getChild(0);
            Type type = TypeUtils.getExprType(methodCall.getChild(0), (JmmSymbolTable) table);
            if (table.getImports().contains(type.getName())) {
                return null;
            }
        }

        String methodName = methodNode.get("name");
        Type expectedReturnType = table.getReturnType(methodName);
        Type actualReturnType = TypeUtils.getExprType(returnExprNode, (JmmSymbolTable) table);

        if (!isCompatible(actualReturnType, expectedReturnType)) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Incompatible return type: expected '" + expectedReturnType.getName() +
                            "' but found '" + actualReturnType.getName() + "'.", null));
        }

        return null;
    }

    private boolean classIsSuper(String className, SymbolTable table) {
        return table.getSuper() == null || !table.getSuper().equals(className);
    }

    private boolean compatibleArgs(List<JmmNode> methodArgs, List<Symbol> methodParams, SymbolTable table) {
        int paramSize = methodParams.size();
        int argSize = methodArgs.size();

        if (paramSize == 0 && argSize == 0) {
            return true;
        }

        boolean hasVarArgs = methodParams.get(paramSize - 1).getType().hasAttribute("VarArgsType");
        if (!hasVarArgs && paramSize != argSize) {
            return false;
        }

        for (int i = 0; i < methodArgs.size(); i++) {
            Type argType = TypeUtils.getExprType(methodArgs.get(i), (JmmSymbolTable) table);

            // Se for varargs
            if (hasVarArgs && i >= paramSize - 1) {
                Type varArgType = methodParams.get(paramSize - 1).getType();
                if (!isCompatible(argType, varArgType)) {
                    return false;
                }
            }
            // Se for normal
            else if (i < paramSize) {
                Type paramType = methodParams.get(i).getType();
                if (!isCompatible(argType, paramType)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isCompatible(Type argType, Type paramType) {
        if (paramType.getName().equals("Void") || argType.getName().equals("Void")) {
            return false;
        }
        if (argType.getName().equals(paramType.getName())) {
            return true;
        }
        if (paramType.getName().equals("float") && argType.getName().equals("int")) {
            return true;
        }
        return false;
    }

    private Void visitImportDecl (JmmNode node, SymbolTable table) {
        String importName = node.get("name");

        if (listOfImports.contains(importName)) {
            // Create error report if import already exists
            var message = String.format("Import '%s' already declared.", importName);
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    node.getLine(),
                    node.getColumn(),
                    message,
                    null)
            );

            return null;
        }

        listOfImports.add(importName);
        return null;
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        currentMethod = method.get("name");
        currentListOfParams = new ArrayList<>();

        // Guarda se o metodo é static
        boolean isStatic = Boolean.parseBoolean(method.get("isStatic"));
        staticMethods.put(currentMethod, isStatic);

        String methodName = method.get("name");
        Type returnType = ((JmmSymbolTable) table).getReturnType(methodName);

        // Obtem os statements
        List<JmmNode> stmts = method.getChildren(STMT);

        // Verifica se o último statement é um return
        if (!returnType.getName().equals("void")) {
            if (stmts.isEmpty() || !stmts.get(stmts.size() - 1).getKind().equals("ReturnStmt")) {
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        method.getLine(),
                        method.getColumn(),
                        "Non-void method '" + methodName + "' must end with a return statement.",
                        null
                ));
            }
        }

        // Verifica se há statements após um return
        boolean foundReturn = false;
        for (JmmNode stmt : stmts) {
            if (foundReturn) {
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        stmt.getLine(),
                        stmt.getColumn(),
                        "Unreachable code after return statement in method '" + methodName + "'.",
                        null
                ));
                return null;
            }

            if (stmt.getKind().equals("ReturnStmt")) {
                foundReturn = true;
            }
        }

        return null;
    }

    private Void visitParamList (JmmNode node, SymbolTable table) {
        currentListOfParams = new ArrayList<>();
        for (var child : node.getChildren()) {
            String paramName = child.get("name");

            if (currentListOfParams.contains(paramName)) {
                var message = String.format("Parameter '%s' already declared in method '%s'.", paramName, currentMethod);
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        node.getLine(),
                        node.getColumn(),
                        message,
                        null)
                );
                return null;
            }

            String childType = child.getChild(0).get("name");
            if (childType.equals("Void")) {
                var message = String.format("Cannot use type Void on Parameter '%s' declared in method '%s'.", paramName, currentMethod);
                addReport(Report.newError(
                        Stage.SEMANTIC,
                        node.getLine(),
                        node.getColumn(),
                        message,
                        null)
                );
                return null;
            }

            currentListOfParams.add(paramName);
        }
        return null;
    }

    private Void visitVarDecl (JmmNode node, SymbolTable table) {
        String varName = node.get("name");

        if (currentListOfParams.contains(varName)) {
            var message = String.format("Variable '%s' already declared in method '%s' parameters.", varName, currentMethod);
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    node.getLine(),
                    node.getColumn(),
                    message,
                    null)
            );
            return null;
        }

        if (listOfVars.containsKey(currentMethod) && listOfVars.get(currentMethod).equals(varName)) {
            var message = String.format("Variable '%s' already declared in method '%s'.", varName, currentMethod);
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    node.getLine(),
                    node.getColumn(),
                    message,
                    null)
            );
            return null;
        }

        listOfVars.put(currentMethod, varName);
        return null;
    }

    private Void visitThisExpr(JmmNode node, SymbolTable table) {
        String methodName = node.getAncestor(Kind.METHOD_DECL)
                .map(n -> n.get("name"))
                .orElse(null);

        if (methodName != null && staticMethods.getOrDefault(methodName, false)) {
            addReport(Report.newError(
                    Stage.SEMANTIC,
                    node.getLine(),
                    node.getColumn(),
                    "Cannot use 'this' in static method '" + methodName + "'.",
                    null
            ));
        }

        return null;
    }


}

