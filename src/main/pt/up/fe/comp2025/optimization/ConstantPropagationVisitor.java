package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;

import java.util.HashMap;
import java.util.Map;

public class ConstantPropagationVisitor extends PreorderJmmVisitor<Void, Boolean> {

    private final Map<String, String> constantMap = new HashMap<>();

    @Override
    protected void buildVisitor() {
        addVisit("Assignment", this::dealWithAssignment);
        addVisit("VarRefExpr", this::dealWithVarUse);
    }

    private Boolean dealWithAssignment(JmmNode node, Void unused) {
        String varName = node.get("var");
        JmmNode expr = node.getChild(0);

        if (expr.getKind().equals("IntegerLiteral")) {
            constantMap.put(varName, expr.get("value"));
        }

        return false;
    }

    private Boolean dealWithVarUse(JmmNode node, Void unused) {
        String name = node.get("name");

        if (constantMap.containsKey(name)) {
            JmmNode parent = node.getParent();
            if (parent == null) return false;

            int index = parent.getChildren().indexOf(node);

            // Criar novo nó IntegerLiteral
            JmmNode literal = node;
            //literal.setKind("IntegerLiteral");
            literal.put("value", constantMap.get(name));
            literal.getAttributes().remove("name");

            // Substituir no pai
            parent.getChildren().set(index, literal);
            return true;
        }

        return false;
    }
}
