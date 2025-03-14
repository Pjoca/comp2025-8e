package pt.up.fe.comp2025.analysis.passes;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.analysis.AnalysisVisitor;
import pt.up.fe.comp2025.ast.Kind;

import java.util.HashSet;
import java.util.Set;

public class ClassAnalysis extends AnalysisVisitor {

    private String currentClass;
    private final Set<String> imports = new HashSet<>();

    @Override
    public void buildVisitor() {
        addVisit(Kind.CLASS_DECL, this::visitClassDecl);
        addVisit(Kind.IMPORT_STMT, this::visitImportStmt);
        addVisit(Kind.METHOD_CALL_EXPR, this::visitMethodCallExpr);
        addVisit(Kind.NEW_OBJECT_EXPR, this::visitNewObjectExpr);
    }

    private Void visitClassDecl(JmmNode node, SymbolTable table) {
        currentClass = node.get("name");
        return null;
    }

    private Void visitImportStmt(JmmNode node, SymbolTable table) {
        String className = node.get("name");
        imports.add(className);
        return null;
    }

    private Void visitMethodCallExpr(JmmNode node, SymbolTable table) {
        String className = node.getChild(0).get("name");
        ifClassExists(node, className);
        return null;
    }

    private Void visitNewObjectExpr(JmmNode node, SymbolTable table) {
        String className = node.get("className");
        ifClassExists(node, className);
        return null;
    }

    private void ifClassExists(JmmNode node, String className) {
        if (!imports.contains(className) && !className.equals(currentClass)) {
            String message = String.format("Class '%s' is used but not found.", className);
            addReport(Report.newError(Stage.SEMANTIC, node.getLine(), node.getColumn(), message, null)
            );
        }
    }
}

