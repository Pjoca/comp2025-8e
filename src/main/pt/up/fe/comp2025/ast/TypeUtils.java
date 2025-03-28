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

        Type type = new Type(name, isArray);
        if (typeNode.getKind().equals("VarargsType")) {
            type.put("VarArgsType", "true");
        }

        return type;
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
            case "IntegerLiteral", "IntType" -> new Type("int", false);
            case "FloatLiteral", "FloatType" -> new Type("float", false);
            case "BooleanLiteral", "BooleanType" -> new Type("boolean", false);
            case "StringLiteral", "StringType" -> new Type("String", false);
            case "NullLiteral" -> new Type("void", false);
            case "ArrayAccessExpr" -> new Type("int", false);
            case "NewArrayExpr", "ArrayType" -> new Type("int", true);
            case "NewObjectExpr" -> new Type(expr.get("className"), false);
            case "ClassType" -> new Type(expr.get("name"), false);
            case "ThisExpr" -> new Type(table.getClassName(), false);
            case "UnaryExpr", "ParenExpr" -> getExprType(expr.getChild(0), table);
            case "MethodCallExpr" -> table.getReturnType(expr.get("methodName"));
            case "VarRefExpr" -> {
                String currentMethod = findCurrentMethod(expr);
                Type varType = getVariableType(expr.get("name"), currentMethod, table);
                yield varType != null ? varType : new Type("unknown", false);
            }
            case "ArrayInitExpr", "IntArrayInitExpr" -> new Type("int", true);
            case "BoolArrayInitExpr" -> new Type("boolean", true);
            case "FloatArrayInitExpr" -> new Type("float", true);
            case "StringArrayInitExpr" -> new Type("String", true);
            case "BinaryExpr" -> handleBinaryExpr(expr, table);
            case "TypeCasting" -> new Type("int", false);
            case "LengthExpr" -> new Type("int", false);
            default -> new Type("unknown", false);
        };
    }

    /**
     * Handles type inference for BinaryExpr.
     */
    private static Type handleBinaryExpr(JmmNode expr, JmmSymbolTable table) {
        Type leftType = getExprType(expr.getChild(0), table);
        Type rightType = getExprType(expr.getChild(1), table);
        String operator = expr.get("op");

        if (operator.matches("[-+*/]")) {
            if (leftType.getName().equals("int") && rightType.getName().equals("int")) {
                return new Type("int", false);
            }
            else if ((leftType.getName().equals("float") && rightType.getName().equals("float")) ||
                    (leftType.getName().equals("int") && rightType.getName().equals("float")) ||
                    (leftType.getName().equals("float") && rightType.getName().equals("int"))) {
                return new Type("float", false);
            }
        } else if (operator.matches("&&|\\|\\|")) { // Logical operators
            if (leftType.getName().equals("boolean") && rightType.getName().equals("boolean")) {
                return new Type("boolean", false);
            }
        } else if (operator.matches("[<>=!]=?")) { // Relational operators
            if (leftType.getName().equals("int") && rightType.getName().equals("int")) {
                return new Type("boolean", false);
            } else if (leftType.getName().equals("boolean") && rightType.getName().equals("boolean")) {
                return new Type("boolean", false);
            }
        }

        return new Type("unknown", false);
    }

    /**
     * Handles type inference for ArrayInitExpr.
     */
    private static Type handleArrayInitExpr(JmmNode expr, JmmSymbolTable table) {
        if (expr.getNumChildren() == 0) {
            return new Type("int", true); // Assume empty array defaults to int[]
        }

        Type firstType = getExprType(expr.getChild(0), table);
        for (int i = 1; i < expr.getNumChildren(); i++) {
            Type elemType = getExprType(expr.getChild(i), table);
            if (!elemType.equals(firstType)) {
                throw new RuntimeException("Array elements have different types: expected "
                        + firstType.getName() + " but found " + elemType.getName());
            }
        }
        return new Type(firstType.getName(), true);
    }

    /**
     * Retrieves the type of a variable from the symbol table.
     */
    private static Type getVariableType(String varName, String currentMethod, JmmSymbolTable table) {
        for (Symbol local : table.getLocalVariables(currentMethod)) {
            if (local.getName().equals(varName)) {
                return local.getType();
            }
        }

        for (Symbol param : table.getParameters(currentMethod)) {
            if (param.getName().equals(varName)) {
                return param.getType();
            }
        }

        for (Symbol field : table.getFields()) {
            if (field.getName().equals(varName)) {
                return field.getType();
            }
        }

        return null;
    }

    private static String findCurrentMethod(JmmNode node) {
        while (node != null) {
            if (node.getKind().equals("MethodDecl")) {
                return node.get("name");
            }
            node = node.getParent();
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
