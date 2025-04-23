package pt.up.fe.comp2025.analysis.passes;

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
import java.util.stream.Collectors;

/**
 * Checks for type errors in expressions.
 */
public class TypeAnalysis extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.BINARY_EXPR, this::visitOperatorExpr);
        addVisit(Kind.RELATIONAL_EXPR, this::visitOperatorExpr);
        addVisit(Kind.LOGICAL_EXPR, this::visitOperatorExpr);
        addVisit(Kind.ARRAY_ACCESS_EXPR, this::visitArrayAccessExpr);
        addVisit(Kind.ASSIGN_STMT, this::visitAssignment);
        addVisit(Kind.VAR_INIT_STMT, this::visitAssignment);
        addVisit(Kind.IF_STMT, this::visitConditionalExpr);
        addVisit(Kind.WHILE_STMT, this::visitLoopExpr);
        addVisit(Kind.METHOD_DECL, this::visitMethod);
    }

    private Void visitOperatorExpr(JmmNode node, SymbolTable table) {
        String operator = node.get("op");
        Type leftType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table);
        Type rightType = TypeUtils.getExprType(node.getChild(1), (JmmSymbolTable) table);

        if (leftType.isArray() || rightType.isArray()) {
            if (!operator.equals("==") && !operator.equals("!=")) {
                addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                        "Invalid use of operator '" + operator + "' on arrays.", null));
                return null;
            }
        }

        switch (operator) {
            case "+", "-", "*", "/" -> {
                boolean leftIsNumeric = leftType.getName().equals("int") || leftType.getName().equals("float");
                boolean rightIsNumeric = rightType.getName().equals("int") || rightType.getName().equals("float");

                if (!leftIsNumeric || !rightIsNumeric) {
                    addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                            "Invalid operands for operator '" + operator + "': " + leftType.getName() + " and " + rightType.getName(), null));
                } else if (!leftType.getName().equals(rightType.getName())) {
                    addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                            "Type mismatch: cannot operate between '" + leftType.getName() + "' and '" + rightType.getName() + "'.", null));
                }
            }

            case "&&", "||" -> {
                if (!leftType.getName().equals("boolean") || !rightType.getName().equals("boolean")) {
                    addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                            "Logical operators require boolean operands, but found: " + leftType.getName() + " and " + rightType.getName(), null));
                }
            }

            case "<", ">", "<=", ">=" -> {
                boolean leftIsNumeric = leftType.getName().equals("int") || leftType.getName().equals("float");
                boolean rightIsNumeric = rightType.getName().equals("int") || rightType.getName().equals("float");

                if (!leftIsNumeric || !rightIsNumeric) {
                    addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                            "Relational operator '" + operator + "' requires numeric operands, but found: " + leftType.getName() + " and " + rightType.getName(), null));
                } else if (!leftType.getName().equals(rightType.getName())) {
                    addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                            "Type mismatch in relational operator '" + operator + "': '" + leftType.getName() + "' and '" + rightType.getName() + "'", null));
                }
            }

            case "==", "!=" -> {
                boolean sameType = leftType.getName().equals(rightType.getName());
                boolean sameArray = leftType.isArray() == rightType.isArray();

                if (!sameType || !sameArray) {
                    addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                            "Cannot compare '" + leftType + "' with '" + rightType + "' using '" + operator + "'", null));
                }
            }
        }

        return null;
    }

    private Void visitArrayAccessExpr(JmmNode node, SymbolTable table) {
        Type arrayType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table);
        Type indexType = TypeUtils.getExprType(node.getChild(1), (JmmSymbolTable) table);

        if (!arrayType.isArray() && !arrayType.hasAttribute("VarArgsType")) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Cannot index type '" + arrayType.getName() + "', expected an array.", null));
        }
        if (!indexType.getName().equals("int")) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Array index must be of type 'int', but found '" + indexType.getName() + "'.", null));
        }
        return null;
    }

    private Void visitAssignment(JmmNode node, SymbolTable table) {
        Type varType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table);
        Type valueType = TypeUtils.getExprType(node.getChild(1), (JmmSymbolTable) table);

        // Cannot assign Void type
        if (varType.getName().equals("Void") || valueType.getName().equals("Void")) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Cannot assign Void value.", null));
        }

        // Allow assignment of int to int[]
        if (varType.getName().equals(valueType.getName()) && varType.isArray() && !valueType.isArray()) {
            return null;
        }

        // Allow implicit conversion from int to float
        if ((varType.getName().equals("float") && valueType.getName().equals("int"))) {
            return null;  // Implicitly allow int to float conversion
        }

        if ((varType.getName().equals("int") && valueType.getName().equals("float"))) {
            if (!node.getKind().equals("TypeCasting")) {
                addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Cannot directly assign a float value to an int variable.", null));
            }
        }

        if (varType.getName().equals("String") && !valueType.getName().equals("String")) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Cannot assign non-string value to a String variable.", null));
        }


        // General type mismatch check
        if (!varType.getName().equals(valueType.getName()) || varType.isArray() != valueType.isArray()) {
            if (!varType.getName().equals(table.getSuper()) && !table.getImports().contains(valueType.getName())) {
                addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                        "Type mismatch in assignment: cannot assign '" + valueType.getName() + "' to '" + varType.getName() + "'.", null));
            }
        }
        return null;
    }


    private Void visitConditionalExpr(JmmNode node, SymbolTable table) {
        Type conditionType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table);

        if (!conditionType.getName().equals("boolean") || conditionType.isArray()) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Condition must be of type boolean, but found: " + conditionType.getName(), null));
        }
        return null;
    }

    private Void visitLoopExpr(JmmNode node, SymbolTable table) {
        Type conditionType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table);

        if (!conditionType.getName().equals("boolean") || conditionType.isArray()) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "While condition must be of type boolean, but found: " + conditionType.getName(), null));
        }
        return null;
    }

    private Void visitMethod(JmmNode node, SymbolTable table) {
        // FIRST visit all VarDecl first (phase 1)
        for (var child : node.getChildren()) {
            if (child.getKind().equals("VarDecl")) {
                visit(child, table);
            }
        }
        // THEN visit the rest (phase 2)
        for (var child : node.getChildren()) {
            if (!child.getKind().equals("VarDecl")) {
                visit(child, table);
            }
        }
        return null;
    }
}
