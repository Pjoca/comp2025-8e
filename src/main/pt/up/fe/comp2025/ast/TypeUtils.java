package pt.up.fe.comp2025.ast;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

/**
 * Utility methods regarding types.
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

    public static Type newClassType(String className) {
        return new Type(className, false);  // "false" para indicar que não é um array
    }

    public static Type convertType(JmmNode typeNode) {
        String name = typeNode.get("name");
        boolean isArray = false;

        // Verifica se o tipo é um array, identificando o '[]' no nome
        if (name.endsWith("[]")) {
            name = name.substring(0, name.length() - 2);  // Remove '[]' do nome
            isArray = true;
        }

        // Verifica o tipo básico, como 'int', 'boolean', ou tipos de objetos como 'Parameters'
        switch (name) {
            case "int":
                return new Type("int", isArray); // Tipo int (possivelmente um array)
            case "boolean":
                return new Type("boolean", isArray); // Tipo boolean (possivelmente um array)
            case "Parameters":
                return new Type("Parameters", isArray); // Tipo Parameters (possivelmente um array)
            default:
                return new Type(name, isArray); // Tipo genérico (para tipos de objetos personalizados)
        }
    }


    /**
     * Gets the {@link Type} of an arbitrary expression.
     *
     * @param expr
     * @return
     */
    public Type getExprType(JmmNode expr) {

        // TODO: Update when there are new types
        return new Type("int", false);
    }


}
