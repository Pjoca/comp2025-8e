package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.type.*;

public class JasminUtils {

    public JasminUtils() {

    }

    public String getModifier(AccessModifier accessModifier) {
        return accessModifier != AccessModifier.DEFAULT ?
                accessModifier.name().toLowerCase() + " " :
                "";
    }

    public String getPrefix(String type) {
        return switch (type) {
            case "I", "Z" -> "i";
            case "V" -> "";
            default -> "a";
        };
    }

    public String getTypeDescriptor(Type type) {
        if (type == null) {
            return "V"; // void
        }

        // Handle primitive types
        switch (type.toString()) {
            case "INT32" -> { return "I"; }
            case "BOOLEAN" -> { return "Z"; }
            case "STRING" -> { return "Ljava/lang/String;"; }
            case "VOID" -> { return "V"; }
            case "OBJECTREF" -> {
                // Handle object references (classes)
                String className = ((ClassType) type).getName();
                return "L" + className.replace(".", "/") + ";";
            }
            case "INT32[]", "BOOLEAN[]", "STRING[]" -> {
                // Handle array types
                ArrayType arrayType = (ArrayType) type;

                // Add the element type
                return "[" +

                        // Add the element type
                        getTypeDescriptor(arrayType.getElementType());
            }
            case "THIS" -> {
                // Handle 'this' reference
                String className = ((ClassType) type).getName();
                return "L" + className.replace(".", "/") + ";";
            }
            default -> {
                return type.toString();
            }
        }
    }


    // Auxilliary Methods for Jasmin Generator

    public boolean isZeroLiteral(Element element) {
        if (element instanceof LiteralElement literal) {
            String value = literal.getLiteral();
            Type type = literal.getType();

            // Assuming type.toString() or getCode() gives something like "int" or "boolean"
            String typeStr = type.toString().toLowerCase(); // Adjust this as per your Type class

            return "0".equals(value) && (typeStr.contains("int") || typeStr.contains("bool"));
        }
        return false;
    }

    public boolean isArrayCreation(NewInstruction newInst) {
        return newInst.getOperands().stream()
                .anyMatch(op -> op.toString().contains("array"));
    }

}
