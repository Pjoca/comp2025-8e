package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.type.*;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.specs.util.SpecsCheck;
import pt.up.fe.specs.util.exceptions.NotImplementedException;

import java.util.HashMap;
import java.util.Map;

public class JasminUtils {

    private final OllirResult ollirResult;

    public JasminUtils(OllirResult ollirResult) {
        // Can be useful to have if you expand this class with more methods
        this.ollirResult = ollirResult;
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
                StringBuilder descriptor = new StringBuilder();

                descriptor.append("[");

                // Add the element type
                descriptor.append(getTypeDescriptor(arrayType.getElementType()));
                return descriptor.toString();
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

}
