package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;
import pt.up.fe.specs.util.SpecsCheck;

/**
 * Checks for type errors in expressions.
 */
public class TypeChecking extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(Kind.BINARY_EXPR, this::visitBinaryExpr);
        addVisit(Kind.ARRAY_ACCESS_EXPR, this::visitArrayAccessExpr);
        addVisit(Kind.ASSIGN_STMT, this::visitAssignment);
        addVisit(Kind.IF_STMT, this::visitConditionalExpr);
    }

    private Void visitBinaryExpr(JmmNode node, SymbolTable table) {
        String operator = node.get("op");
        String leftType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table).getName();
        String rightType = TypeUtils.getExprType(node.getChild(1), (JmmSymbolTable) table).getName();

        if (operator.equals("+") || operator.equals("-") || operator.equals("*") || operator.equals("/")) {
            if (!leftType.equals("int") || !rightType.equals("int")) {
                addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                        "Invalid operands for operator '" + operator + "': " + leftType + " and " + rightType, null));
            }
        } else if (operator.equals("&&") || operator.equals("||")) {
            if (!leftType.equals("boolean") || !rightType.equals("boolean")) {
                addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                        "Logical operators require boolean operands, but found: " + leftType + " and " + rightType, null));
            }
        }

        return null;
    }

    private Void visitArrayAccessExpr(JmmNode node, SymbolTable table) {
        String arrayType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table).getName();
        String indexType = TypeUtils.getExprType(node.getChild(1), (JmmSymbolTable) table).getName();

        if (!arrayType.equals("int[]")) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Cannot index type '" + arrayType + "', expected an array.", null));
        }
        if (!indexType.equals("int")) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Array index must be of type 'int', but found '" + indexType + "'.", null));
        }
        return null;
    }

    private Void visitAssignment(JmmNode node, SymbolTable table) {
        String varType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table).getName();
        String valueType = TypeUtils.getExprType(node.getChild(1), (JmmSymbolTable) table).getName();

        if (!varType.equals(valueType)) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Type mismatch in assignment: cannot assign '" + valueType + "' to '" + varType + "'.", null));
        }
        return null;
    }

    private Void visitConditionalExpr(JmmNode node, SymbolTable table) {
        String conditionType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table).getName();

        if (!conditionType.equals("boolean")) {
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(),
                    "Condition must be of type boolean, but found: " + conditionType, null));
        }
        return null;
    }

}
