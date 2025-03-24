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

import java.util.List;


public class ClassAnalysis extends AnalysisVisitor {


    @Override
    public void buildVisitor() {
        addVisit(Kind.METHOD_CALL_EXPR, this::visitMethodCallExpr);
        addVisit(Kind.NEW_OBJECT_EXPR, this::visitNewObjectExpr);
        addVisit(Kind.RETURN_STMT, this::visitReturnStmt);
    }

    private Void visitMethodCallExpr(JmmNode node, SymbolTable table) {
        String className = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table).getName();
        String methodName = node.get("methodName");

        if (table.getClassName().equals(className) && table.getMethods().contains(methodName)) {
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
/*
    private Void visitReturnStmt(JmmNode node, SymbolTable table) {
        // Obtém o método ao qual este return pertence
        JmmNode methodNode = node.getAncestor(Kind.METHOD_DECL).orElse(null);
        if (methodNode == null) {
            return null; // Caso improvável, mas evita erro se não encontrar
        }

        String methodName = methodNode.get("name");
        Type expectedReturnType = table.getReturnType(methodName);

        // Obtém o tipo da expressão retornada
        JmmNode returnExprNode = node.getNumChildren() > 0 ? node.getChild(0) : null;
        Type actualReturnType = returnExprNode != null
                ? TypeUtils.getExprType(returnExprNode, (JmmSymbolTable) table)
                : new Type("void", false);

        // Verifica se o tipo retornado é compatível com o esperado
        if (!isCompatible(actualReturnType, expectedReturnType)) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Incompatible return type: expected '" + expectedReturnType.getName() +
                            "' but found '" + actualReturnType.getName() + "'.", null));
        }

        return null;
    }
*/
    private Void visitReturnStmt(JmmNode node, SymbolTable table) {
        JmmNode methodNode = node.getAncestor(Kind.METHOD_DECL).orElse(null);
        JmmNode returnExprNode = node.getChild(0);
        if (methodNode == null) return null;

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

        // Caso de varargs: tenha o atributo VarArgsType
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
        if (argType.getName().equals(paramType.getName())) {
            return true;
        }
        if (paramType.getName().equals("int...") && argType.getName().equals("int")) {
            return true;
        }
        if (paramType.getName().equals("boolean") && argType.getName().equals("int")) {
            return false; // Evita passar `boolean` como `int`
        }
        if (paramType.getName().equals("float") && argType.getName().equals("int")) {
            return true;
        }
        return false;
    }



}

