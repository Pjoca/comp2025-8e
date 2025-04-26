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
                case "/" -> result = (r != 0) ? l / r : 0; // simple protection for division
                default -> {
                    return false;
                }
            }

            // Replace the BinaryExpr node by an IntegerLiteral node
            JmmNode parent = node.getParent();
            if (parent == null) return false;

            int index = parent.getChildren().indexOf(node);

            /*JmmNode literal = new JmmNode("IntegerLiteral");
            literal.put("value", String.valueOf(result));

            parent.getChildren().set(index, literal);*/
            return true;
        }

        return false;
    }
}
