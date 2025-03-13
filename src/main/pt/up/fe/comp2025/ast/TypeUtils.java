package pt.up.fe.comp2025.ast;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

/**
 * Utility methods regarding types and method names.
 */
public class TypeUtils {

    private final JmmSymbolTable table;

    public TypeUtils(SymbolTable table) {
        this.table = (JmmSymbolTable) table;
    }

    public static Type newIntType() {
        return new Type("int", false);
    }

    public static Type newBooleanType() {
        return new Type("boolean", false);  // "false" para indicar que não é um array
    }

    public static Type newVoidType() {
        return new Type("void", false);
    }

    public static Type newClassType(String className) {
        return new Type(className, false);  // "false" para indicar que não é um array
    }

    public static Type convertType(JmmNode typeNode) {
        boolean isArray = typeNode.getKind().equals("ArrayType");
        String name = typeNode.get("name");

        return new Type(name, isArray);
    }

    /**
     * Gets the {@link Type} of an arbitrary expression.
     *
     * @param expr
     * @return
     */
    public Type getExprType(JmmNode expr) {
        // manter por agora, porque da erro no Ollir se remover
        return new Type("int", false);
    }

    public static Type getExprType(JmmNode expr, JmmSymbolTable table) {
        return switch (expr.getKind()) {
            case "IntegerLiteral" -> new Type("int", false);
            case "FloatLiteral" -> new Type("float", false);
            case "BooleanLiteral" -> new Type("boolean", false);
            case "ArrayAccessExpr" -> new Type("int", false); // Arrays store int
            case "UnaryExpr", "ParenExpr" -> getExprType(expr.getChildren().get(0), table);
            case "MethodCallExpr" -> {
                String methodName = expr.get("methodName");
                yield table.getReturnType(methodName);
            }
            case "NewArrayExpr" -> new Type("int", true);
            case "NewObjectExpr" -> new Type(expr.get("className"), false);
            case "VarRefExpr" -> {
                String varName = expr.get("name");
                Type varType = getVariableType(varName, table);
                yield varType != null ? varType : new Type("unknown", false);
            }
            case "ThisExpr" -> new Type(table.getClassName(), false);
            case "ArrayInitExpr" -> {
                if (expr.getNumChildren() == 0) {
                    yield new Type("int", true); // Assume empty array defaults to int[]
                }
                // Get the type of the first element
                Type firstType = getExprType(expr.getChild(0), table);
                // Check if all elements have the same type
                for (int i = 1; i < expr.getNumChildren(); i++) {
                    Type elemType = getExprType(expr.getChild(i), table);
                    if (!elemType.equals(firstType)) {
                        throw new RuntimeException("Array elements have different types: expected "
                                + firstType.getName() + " but found " + elemType.getName());
                    }
                }
                yield new Type(firstType.getName(), true);
            }
            default -> new Type("unknown", false);
        };
    }

    /**
     * Auxiliary function to get the Var Type from the Symbol Table
     * @param varName
     * @param table
     * @return
     */
    private static Type getVariableType(String varName, JmmSymbolTable table) {
        for (Symbol field : table.getFields()) {
            if (field.getName().equals(varName)) {
                return field.getType();
            }
        }
        for (String method : table.getMethods()) {
            for (Symbol param : table.getParameters(method)) {
                if (param.getName().equals(varName)) {
                    return param.getType();
                }
            }
            for (Symbol local : table.getLocalVariables(method)) {
                if (local.getName().equals(varName)) {
                    return local.getType();
                }
            }
        }
        return null;
    }

    /**
     * Sets the method name on a method declaration node.
     *
     * @param methodNode The method node
     * @param methodName The name of the method
     */
    public static void setMethodName(JmmNode methodNode, String methodName) {
        if (methodNode == null) {
            throw new IllegalArgumentException("Method node cannot be null");
        }

        // Set the name property for the method node
        methodNode.put("name", methodName);
    }

    /**
     * Gets the method name from a method declaration node.
     *
     * @param methodNode The method node
     * @return The method name
     */
    public static String getMethodName(JmmNode methodNode) {
        if (methodNode == null) {
            throw new IllegalArgumentException("Method node cannot be null");
        }

        // Get the name property from the method node
        return methodNode.get("name");
    }
}
