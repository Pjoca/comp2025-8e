package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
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


    // Auxilliary Methods for Jasmin Generator


    public int getStackDelta(Instruction instr) {
        return switch (instr.getInstType()) {
            case ASSIGN -> getAssignDelta((AssignInstruction) instr);
            case BINARYOPER -> getBinaryOpDelta((BinaryOpInstruction) instr);
            case UNARYOPER -> getUnaryOpDelta((UnaryOpInstruction) instr);
            case CALL -> getCallDelta((CallInstruction) instr);
            case BRANCH -> 0; // Branch não afeta a stack
            case GOTO -> 0;    // Goto não afeta a stack
            case RETURN -> getReturnDelta((ReturnInstruction) instr);
            case PUTFIELD -> -2; // Consome objeto e valor
            case GETFIELD -> 1;   // Produz valor após consumir objeto
            case LDC -> 1;      // Push de constante
            case NOPER -> getNoperDelta((SingleOpInstruction) instr);
            default -> 0;
        };
    }

    private int getAssignDelta(AssignInstruction assign) {
        // Atribuição consome o valor do RHS
        int delta = -1;

        // Se o destino é array, consome mais 2 (array e índice)
        if (assign.getDest() instanceof ArrayOperand) {
            delta -= 2;
        }

        // Adiciona delta do RHS
        delta += getStackDelta(assign.getRhs());

        return delta;
    }

    private int getBinaryOpDelta(BinaryOpInstruction binaryOp) {
        return -1;
    }

    private int getUnaryOpDelta(UnaryOpInstruction unaryOp) {
        return 0;
    }

    private int getCallDelta(CallInstruction call) {
        int delta = call.getArguments().size() * -1;

        // Para chamadas não estáticas, consome também o objeto receptor
        if (!(call instanceof InvokeStaticInstruction)) {
            delta--;
        }

        // Se tem retorno, adiciona 1
        if (!BuiltinType.is(call.getReturnType(), BuiltinKind.VOID)) {
            delta++;
        }

        return delta;
    }

    private int getReturnDelta(ReturnInstruction ret) {
        return ret.hasReturnValue() ? -1 : 0;
    }

    private int getNewDelta(NewInstruction newInst) {
        // new consome parâmetros (para arrays) e produz novo objeto
        int delta = 1;

        // Para arrays, consome o tamanho
        if (isArrayCreation(newInst)) {
            delta -= 1;
        }

        return delta;
    }

    private int getNoperDelta(SingleOpInstruction noper) {
        // Para acesso a array, consome array e índice
        if (noper.getSingleOperand() instanceof ArrayOperand) {
            return -1;
        }
        // Para literais, produz valor
        return 1;
    }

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
