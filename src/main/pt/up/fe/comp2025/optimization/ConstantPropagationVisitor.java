package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp2025.ast.Kind;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class ConstantPropagationVisitor extends PreorderJmmVisitor<Map<String, String>, Void> {

    private boolean changed = false;
    private final SymbolTable symbolTable;

    public ConstantPropagationVisitor(SymbolTable symbolTable) {
        this.symbolTable = symbolTable;
        buildVisitor();
    }

    @Override
    protected void buildVisitor() {
        addVisit(Kind.ASSIGN_STMT, this::dealWithAssignment);
        addVisit(Kind.VAR_REF_EXPR, this::dealWithVarRef);

        setDefaultVisit(this::defaultVisit);
    }

    public boolean hasChanged() {
        return changed;
    }

    private Void dealWithAssignment(JmmNode assignment, Map<String, String> consts) {
        // Get left and right children
        JmmNode lhs = assignment.getChildren().get(0);
        JmmNode rhs = assignment.getChildren().get(1);

        // Visit right-hand side first to propagate constants
        visit(rhs, consts);

        // If left is a variable and right is a constant, track it
        if (lhs.getKind().equals(Kind.VAR_REF_EXPR.toString())) {
            String varName = lhs.get("name");

            // Check if right-hand side is a constant
            if (isConstant(rhs)) {
                String constantValue = getConstantValue(rhs);
                consts.put(varName, constantValue);
                changed = true;
            } else {
                // If we're assigning a non-constant, remove from our constant map
                if (consts.remove(varName) != null) {
                    changed = true;
                }
            }
        }

        return null;
    }

    private Void dealWithVarRef(JmmNode varRef, Map<String, String> consts) {
        String varName = varRef.get("name");

        if (consts.containsKey(varName)) {
            String constantValue = consts.get(varName);

            JmmNode parent = varRef.getParent();
            if (parent != null && parent.getKind().equals(Kind.ASSIGN_STMT.toString())
                    && parent.getChild(0).get("name").equals(varName)) {
                return null; // Don't replace LHS of assignment
            }

            // Create a new constant node based on the type of the constant
            JmmNode constantNode;
            if (constantValue.equals("true") || constantValue.equals("false")) {
                constantNode = new JmmNodeImpl(Collections.singletonList(Kind.BOOLEAN_LITERAL.getNodeName()));
                constantNode.put("value", constantValue);
            } else if (constantValue.matches("\\d+")) {
                constantNode = new JmmNodeImpl(Collections.singletonList(Kind.INTEGER_LITERAL.getNodeName()));
                constantNode.put("value", constantValue);
            } else if (constantValue.matches("\\d+\\.\\d+")) {
                constantNode = new JmmNodeImpl(Collections.singletonList(Kind.FLOAT_LITERAL.getNodeName()));
                constantNode.put("value", constantValue);
            } else if (constantValue.startsWith("\"") && constantValue.endsWith("\"")) {
                constantNode = new JmmNodeImpl(Collections.singletonList(Kind.STRING_LITERAL.getNodeName()));
                constantNode.put("value", constantValue);
            } else {
                return null; // Unknown constant type
            }

            // Replace the variable reference with the constant
            varRef.replace(constantNode);
            changed = true;
        }

        return null;
    }

    private boolean isConstant(JmmNode node) {
        switch (node.getKind()) {
            case "IntegerLiteral":
            case "FloatLiteral":
            case "BooleanLiteral":
            case "StringLiteral":
                return true;
            case "VarRefExpr":
                return false;
            default:
                return false;
        }
    }

    private String getConstantValue(JmmNode node) {
        switch (node.getKind()) {
            case "IntegerLiteral":
            case "FloatLiteral":
            case "BooleanLiteral":
            case "StringLiteral":
                return node.get("value");
            default:
                return null;
        }
    }

    private Void defaultVisit(JmmNode node, Map<String, String> consts) {
        for (var child : node.getChildren()) {
            visit(child, consts);
        }
        return null;
    }
}