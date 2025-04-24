package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;

public class ConstantFoldingVisitor extends PreorderJmmVisitor<Void, Boolean> {

    @Override
    protected void buildVisitor() {
        addVisit("BinaryExpr", this::foldIfPossible);
    }

    private Boolean foldIfPossible(JmmNode node, Void unused) {
        JmmNode left = node.getChild(0);
        JmmNode right = node.getChild(1);

        if (left.getKind().equals("IntegerLiteral") && right.getKind().equals("IntegerLiteral")) {
            int l = Integer.parseInt(left.get("value"));
            int r = Integer.parseInt(right.get("value"));
            int result;

            switch (node.get("op")) {
                case "+" -> result = l + r;
                case "-" -> result = l - r;
                case "*" -> result = l * r;
                case "/" -> result = l / r;
                default -> {
                    return false;
                }
            }

            // Substituir o BinaryExpr por IntegerLiteral no pai
            JmmNode parent = node.getParent();
            if (parent == null) return false;

            int index = parent.getChildren().indexOf(node);
            JmmNode literal = node;
            //literal.setKind("IntegerLiteral");
            literal.put("value", String.valueOf(result));
            literal.getChildren().clear();
            literal.getAttributes().remove("op");

            parent.getChildren().set(index, literal);
            return true;
        }

        return false;
    }
}
