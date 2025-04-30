package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.Kind;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class ConstantFoldingVisitor extends PreorderJmmVisitor<Map<String, String>, Void> {
    private boolean changed = false;

    public ConstantFoldingVisitor() {
        buildVisitor();
    }

    @Override
    protected void buildVisitor() {
        addVisit(Kind.BINARY_EXPR, this::dealWithBinaryExpr);
        addVisit(Kind.UNARY_EXPR, this::dealWithUnaryExpr);
        setDefaultVisit(this::defaultVisit);
    }

    public boolean hasChanged() {
        return changed;
    }

    private Void dealWithBinaryExpr(JmmNode binaryExpr, Map<String, String> consts) {
        JmmNode lhs = binaryExpr.getChildren().get(0);
        JmmNode rhs = binaryExpr.getChildren().get(1);
        String op = binaryExpr.get("op");

        // Primeiro visita os filhos
        visit(lhs, consts);
        visit(rhs, consts);

        // Se ambos os lados são constantes, tenta fazer o folding
        if (isConstant(lhs) && isConstant(rhs)) {
            try {
                String foldedValue = foldBinaryOperation(
                        getConstantValue(lhs),
                        op,
                        getConstantValue(rhs)
                );

                if (foldedValue != null) {
                    JmmNode constantNode = createConstantNode(foldedValue);
                    binaryExpr.replace(constantNode);
                    changed = true;
                }
            } catch (NumberFormatException e) {
                // Ignora se não conseguir fazer o folding
            }
        }

        return null;
    }

    private Void dealWithUnaryExpr(JmmNode unaryExpr, Map<String, String> consts) {
        JmmNode operand = unaryExpr.getChildren().get(0);
        String op = unaryExpr.get("op");

        // Visita o operando primeiro
        visit(operand, consts);

        // Se o operando é constante, tenta fazer o folding
        if (isConstant(operand)) {
            try {
                String foldedValue = foldUnaryOperation(op, getConstantValue(operand));

                if (foldedValue != null) {
                    JmmNode constantNode = createConstantNode(foldedValue);
                    unaryExpr.replace(constantNode);
                    changed = true;
                }
            } catch (NumberFormatException e) {
                // Ignora se não conseguir fazer o folding
            }
        }

        return null;
    }

    private String foldBinaryOperation(String left, String op, String right) {
        try {
            switch (op) {
                case "+":
                    return String.valueOf(Integer.parseInt(left) + Integer.parseInt(right));
                case "-":
                    return String.valueOf(Integer.parseInt(left) - Integer.parseInt(right));
                case "*":
                    return String.valueOf(Integer.parseInt(left) * Integer.parseInt(right));
                case "/":
                    return String.valueOf(Integer.parseInt(left) / Integer.parseInt(right));
                case "&&":
                    return String.valueOf(Boolean.parseBoolean(left) && Boolean.parseBoolean(right));
                case "||":
                    return String.valueOf(Boolean.parseBoolean(left) || Boolean.parseBoolean(right));
                case "<":
                    return String.valueOf(Integer.parseInt(left) < Integer.parseInt(right));
                case ">":
                    return String.valueOf(Integer.parseInt(left) > Integer.parseInt(right));
                case "<=":
                    return String.valueOf(Integer.parseInt(left) <= Integer.parseInt(right));
                case ">=":
                    return String.valueOf(Integer.parseInt(left) >= Integer.parseInt(right));
                case "==":
                    return String.valueOf(left.equals(right));
                case "!=":
                    return String.valueOf(!left.equals(right));
                default:
                    return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String foldUnaryOperation(String op, String value) {
        try {
            if (op.equals("!")) {
                return String.valueOf(!Boolean.parseBoolean(value));
            }
            if (op.equals("-")) {
                return String.valueOf(-Integer.parseInt(value));
            }
            return null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isConstant(JmmNode node) {
        return node.getKind().equals("IntegerLiteral") ||
                node.getKind().equals("BooleanLiteral") ||
                node.getKind().equals("FloatLiteral") ||
                node.getKind().equals("StringLiteral");
    }

    private String getConstantValue(JmmNode node) {
        return node.get("value");
    }

    private JmmNode createConstantNode(String constantValue) {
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
        return constantNode;
    }

    private Void defaultVisit(JmmNode node, Map<String, String> consts) {
        for (var child : node.getChildren()) {
            visit(child, consts);
        }
        return null;
    }
}