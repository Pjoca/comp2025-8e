package pt.up.fe.comp2025.backend;

import jdk.dynalink.Operation;
import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.tree.TreeNode;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.specs.util.classmap.FunctionClassMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;
import pt.up.fe.specs.util.utilities.StringLines;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Generates Jasmin code from an OllirResult.
 * <p>
 * One JasminGenerator instance per OllirResult.
 */
public class JasminGenerator {

    private static final String NL = "\n";
    private static final String TAB = "   ";

    private final OllirResult ollirResult;

    List<Report> reports;

    String code;

    Method currentMethod;

    private final JasminUtils types;

    private final FunctionClassMap<TreeNode, String> generators;

    public JasminGenerator(OllirResult ollirResult) {
        this.ollirResult = ollirResult;

        reports = new ArrayList<>();
        code = null;
        currentMethod = null;

        types = new JasminUtils(ollirResult);

        this.generators = new FunctionClassMap<>();
        generators.put(ClassUnit.class, this::generateClassUnit);
        generators.put(Method.class, this::generateMethod);
        generators.put(AssignInstruction.class, this::generateAssign);
        generators.put(SingleOpInstruction.class, this::generateSingleOp);
        generators.put(LiteralElement.class, this::generateLiteral);
        generators.put(Operand.class, this::generateOperand);
        generators.put(BinaryOpInstruction.class, this::generateBinaryOp);
        generators.put(ReturnInstruction.class, this::generateReturn);
        //generators.put(CondBranchInstruction.class, this::generateCondBranch);
        //generators.put(SingleOpCondInstruction.class, this::generateSingleOpCond);
        generators.put(UnaryOpInstruction.class, this::generateUnaryOp);
        generators.put(GotoInstruction.class, this::generateGoto);
        generators.put(InvokeSpecialInstruction.class, this::generateSpecialInvoke);
        generators.put(InvokeStaticInstruction.class, this::generateStaticInvoke);
        generators.put(InvokeVirtualInstruction.class, this::generateVirtualInvoke);
        generators.put(GetFieldInstruction.class, this::generateGetField);
        generators.put(PutFieldInstruction.class, this::generatePutField);
        generators.put(NewInstruction.class, this::generateNew);
        //generators.put(ArrayOperand.class, this::generateNewArray);
        //generators.put(ArrayLengthInstruction.class, this::generateArrayLength);
        //generators.put(ArrayStoreInstruction.class, this::generateArrayStore);
        //generators.put(ArrayLoadInstruction.class, this::generateArrayLoad);
    }

    private String apply(TreeNode node) {
        var code = new StringBuilder();

        // Print the corresponding OLLIR code as a comment
        //code.append("; ").append(node).append(NL);

        code.append(generators.apply(node));

        return code.toString();
    }


    public List<Report> getReports() {
        return reports;
    }

    public String build() {

        // This way, build is idempotent
        if (code == null) {
            code = apply(ollirResult.getOllirClass());
        }

        return code;
    }


    private String generateClassUnit(ClassUnit classUnit) {

        var code = new StringBuilder();

        // generate class name
        var className = ollirResult.getOllirClass().getClassName();
        code.append(".class ").append(className).append(NL).append(NL);

        // handle super class
        var superClass = classUnit.getSuperClass();
        var fullSuperClass = superClass == null ? "java/lang/Object" : superClass;
        code.append(".super ").append(fullSuperClass).append(NL);

        // generate fields
        for (var field : classUnit.getFields()) {
            code.append(".field ").append(types.getModifier(field.getFieldAccessModifier()))
                    .append("'").append(field.getFieldName()).append("'").append(" ")
                    .append(types.getTypeDescriptor(field.getFieldType())).append(NL);
        }

        // generate a single constructor method
        var defaultConstructor = """
                ;default constructor
                .method public <init>()V
                    aload_0
                    invokespecial %s/<init>()V
                    return
                .end method
                """.formatted(fullSuperClass);
        code.append(defaultConstructor);

        // generate code for all other methods
        for (var method : ollirResult.getOllirClass().getMethods()) {

            // Ignore constructor, since there is always one constructor
            // that receives no arguments, and has been already added
            // previously
            if (method.isConstructMethod()) {
                continue;
            }

            code.append(apply(method));
        }

        return code.toString();
    }


    private String generateMethod(Method method) {
        //System.out.println("STARTING METHOD " + method.getMethodName());
        // set method
        currentMethod = method;

        var code = new StringBuilder();

        // calculate modifier
        var modifier = types.getModifier(method.getMethodAccessModifier());

        var methodName = method.getMethodName();

        var params = method.getParams().stream()
                .map(param -> types.getTypeDescriptor(param.getType()))
                .collect(Collectors.joining());
        var returnType = types.getTypeDescriptor(method.getReturnType());

        code.append("\n.method ").append(modifier);
        if (method.isStaticMethod()) {
            code.append("static ");
        }
        code.append(methodName).append("(").append(params).append(")")
                .append(returnType).append(NL);

        // Add limits
        int maxStack = calculateMaxStack(method);
        int maxLocals = calculateMaxLocals(method);
        code.append(TAB).append(".limit stack ").append(maxStack).append(NL);
        code.append(TAB).append(".limit locals ").append(maxLocals).append(NL);

        for (var inst : method.getInstructions()) {
            var instCode = StringLines.getLines(apply(inst)).stream()
                    .collect(Collectors.joining(NL + TAB, TAB, NL));

            code.append(instCode);
        }

        code.append(".end method\n");

        // unset method
        currentMethod = null;
        //System.out.println("ENDING METHOD " + method.getMethodName());
        return code.toString();
    }

    private int calculateMaxStack(Method method) {
        return 99; // Default value, to be implemented
    }

    private int calculateMaxLocals(Method method) {
        int maxLocals = 0;
        var varTable = method.getVarTable();

        // Account for 'this' if it's an instance method
        if (!method.isStaticMethod()) {
            maxLocals = 1;
        }

        // Account for parameters
        maxLocals += method.getParams().size();

        // Account for local variables
        for (var entry : varTable.entrySet()) {
            int reg = entry.getValue().getVirtualReg() + 1;
            if (reg > maxLocals) {
                maxLocals = reg;
            }
        }

        return maxLocals;
    }

    private String generateAssign(AssignInstruction assign) {
        var code = new StringBuilder();

        // generate code for loading what's on the right
        code.append(apply(assign.getRhs()));

        // store value in the stack in destination
        var lhs = assign.getDest();

        if (!(lhs instanceof Operand operand)) {
            throw new NotImplementedException(lhs.getClass());
        }

        // get register
        var reg = currentMethod.getVarTable().get(operand.getName());
        var type = types.getTypeDescriptor(operand.getType());

        if (type.equals("I") || type.equals("Z")) {
            if (reg.getVirtualReg() <= 3) {
                code.append("istore_").append(reg.getVirtualReg()).append(NL);
            } else {
                code.append("istore ").append(reg.getVirtualReg()).append(NL);
            }
        } else {
            if (reg.getVirtualReg() <= 3) {
                code.append("astore_").append(reg.getVirtualReg()).append(NL);
            } else {
                code.append("astore ").append(reg.getVirtualReg()).append(NL);
            }
        }

        return code.toString();
    }

    private String generateSingleOp(SingleOpInstruction singleOp) {
        return apply(singleOp.getSingleOperand());
    }

    private String generateLiteral(LiteralElement literal) {
        String value = literal.getLiteral();
        String type = literal.getType().toString();

        if (type.equals("INT32")) {
            try {
                int intValue = Integer.parseInt(value);
                if (intValue >= 0 && intValue <= 5) return "iconst_" + intValue + NL;
                if (intValue >= 6 && intValue <= 127) return "bipush " + intValue + NL;
                if (intValue >= 128 && intValue <= 32767) return "sipush " + intValue + NL;
            } catch (NumberFormatException e) {
                // Fall through to ldc
            }
        } else if (type.equals("BOOLEAN")) {
            if (value.equals("1")) return "iconst_1" + NL;
            if (value.equals("0")) return "iconst_0" + NL;
        }

        return "ldc " + value + NL;
    }

    private String generateOperand(Operand operand) {
        // get register
        var reg = currentMethod.getVarTable().get(operand.getName());
        var type = types.getTypeDescriptor(operand.getType());

        if (type.equals("I") || type.equals("Z")) {
            if (reg.getVirtualReg() <= 3) {
                return "iload_" + reg.getVirtualReg() + NL;
            } else {
                return "iload " + reg.getVirtualReg() + NL;
            }
        } else {
            if (reg.getVirtualReg() <= 3) {
                return "aload_" + reg.getVirtualReg() + NL;
            } else {
                return "aload " + reg.getVirtualReg() + NL;
            }
        }
    }

    private String generateBinaryOp(BinaryOpInstruction binaryOp) {
        var code = new StringBuilder();

        // load values on the left and on the right
        code.append(apply(binaryOp.getLeftOperand()));
        code.append(apply(binaryOp.getRightOperand()));

        // TODO: Hardcoded for int type, needs to be expanded
        var typePrefix = "i";

        // apply operation
        var op = switch (binaryOp.getOperation().getOpType()) {
            case ADD -> "add";
            case SUB -> "sub";
            case MUL -> "mul";
            case DIV -> "div";
            case ANDB -> "and";
            case ORB -> "or";
            case LTH -> "cmp";
            case GTH -> "cmp";
            case EQ -> "cmp";
            default -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        code.append(typePrefix + op).append(NL);

        return code.toString();
    }

    private String generateReturn(ReturnInstruction returnInst) {
        var code = new StringBuilder();
        returnInst.getOperand()
                .map(this::apply)
                .ifPresent(code::append);

        if (returnInst.hasReturnValue()) {
            var type = types.getTypeDescriptor(returnInst.getReturnType());
            switch (type) {
                case "I", "Z" -> code.append("ireturn").append(NL);
                case "V" -> code.append("return").append(NL);
                default -> code.append("areturn").append(NL);
            };
        } else {
            code.append("return").append(NL);
        }
        return code.toString();
    }

    /*
    private String generateSingleOpCond(SingleOpCondInstruction singleOpCond) {
        var code = new StringBuilder();

        System.out.println("Single Operands " + singleOpCond.getOperands());

        var conditionInst = singleOpCond.getCondition();
        var operand = conditionInst.getSingleOperand();
        code.append(apply(operand));

        // Extrai o tipo de operação condicional
        var opType = conditionInst.getSingleOperand().getType();

        String comparisonOp = switch (opType) {
            case EQ  -> "ifeq"; // igual a zero
            case NEQ -> "ifne"; // diferente de zero
            case LTH -> "iflt"; // menor que zero
            case GTH -> "ifgt"; // maior que zero
            case LTE -> "ifle"; // menor ou igual a zero
            case GTE -> "ifge"; // maior ou igual a zero
            case NOT, NOTB -> "ifeq"; // !x ou ~x é zero?
            default -> throw new NotImplementedException("Unsupported single-op condition: " + opType);
        };

        // Add the comparison instruction and target label
        code.append(comparisonOp).append(" ").append(singleOpCond.getLabel()).append(NL);

        return code.toString();
    }
    */

/*
    private String generateCondBranch(CondBranchInstruction condBranch) {
        var code = new StringBuilder();

        System.out.println("Cond Operands: " + condBranch.getOperands());

        code.append(apply(condBranch.getOperands().get(0)));
        code.append(apply(condBranch.getOperands().get(1)));

        var op = switch (condBranch.getCondition().getInstType()) {
            case LTH -> "if_icmplt";
            case GTH -> "if_icmpgt";
            case EQ -> "if_icmpeq";
            case NEQ -> "if_icmpne";
            case LTE -> "if_icmple";
            case GTE -> "if_icmpge";
            default -> throw new NotImplementedException(condBranch.getOperation().getOpType());
        };

        code.append(op).append(" ").append(condBranch.getLabel()).append(NL);

        return code.toString();
    }
*/

    private String generateUnaryOp(UnaryOpInstruction unaryOp) {
        var code = new StringBuilder();
        code.append(apply(unaryOp.getOperand()));

        var op = switch (unaryOp.getOperation().getOpType()) {
            case NOTB -> "ineg";
            case NOT -> "ineg";
            default -> throw new NotImplementedException(unaryOp.getOperation().getOpType());
        };

        code.append(op).append(NL);
        return code.toString();
    }

    private String generateGoto(GotoInstruction gotoInst) {
        return "goto " + gotoInst.getLabel() + NL;
    }

    private String generateSpecialInvoke(InvokeSpecialInstruction invoke) {
        return generateInvoke("invokespecial", invoke);
    }

    private String generateStaticInvoke(InvokeStaticInstruction invoke) {
        return generateInvoke("invokestatic", invoke);
    }

    private String generateVirtualInvoke(InvokeVirtualInstruction invoke) {
        return generateInvoke("invokevirtual", invoke);
    }

    private String generateInvoke(String invokeType, CallInstruction invoke) {
        var code = new StringBuilder();

        // Load arguments
        for (var arg : invoke.getArguments()) {
            code.append(apply(arg));
        }

        // Generate invoke instruction
        String method = invoke.getMethodName().toString().split(": ")[1];
        String clss = invoke.getCaller().toString().split(": ")[1];
        String methodName = method.split("\\.")[0];
        String className = clss.split("\\.")[0];
        var returnType = types.getTypeDescriptor(invoke.getReturnType());
        var paramTypes = invoke.getArguments().stream()
                .map(op -> types.getTypeDescriptor(op.getType()))
                .collect(Collectors.joining());

        var methodDescriptor = "(" + paramTypes + ")" + returnType;

        code.append(invokeType).append(" ").append(className).append("/")
                .append(methodName).append(methodDescriptor).append(NL);

        return code.toString();
    }


    private String generateGetField(GetFieldInstruction getField) {
        var code = new StringBuilder();

        if (getField.getOperands().size() >= 2) {
            var secondOperand = getField.getOperands().get(1);

            var className = getField.getObject().getName();
            var fieldName = getField.getField().getName();
            var fieldType = types.getTypeDescriptor(secondOperand.getType());

            code.append("getfield ").append(className).append("/")
                    .append(fieldName).append(" ").append(fieldType).append(NL);
        }

        return code.toString();
    }

    private String generatePutField(PutFieldInstruction putField) {
        var code = new StringBuilder();

        if (putField.getOperands().size() >= 3) {
            var secondOperand = putField.getOperands().get(1);
            var thirdOperand = putField.getOperands().get(2);

            code.append(apply(thirdOperand));

            var className = putField.getObject().getName();
            var fieldName = putField.getField().getName();
            var fieldType = types.getTypeDescriptor(secondOperand.getType());

            code.append("putfield ").append(className).append("/")
                    .append(fieldName).append(" ").append(fieldType).append(NL);
        }
        return code.toString();
    }

    private String generateNew(NewInstruction newInst) {
        var code = new StringBuilder();

        boolean isArray = false;
        for (var op: newInst.getOperands()) {
            String name = op.toString().split(": ")[1].split("\\.")[0];
            if (name.equals("array")) {
                isArray = true;
                break;
            }
        }

        if (isArray) {
            var type = types.getTypeDescriptor(newInst.getCaller().getType());
            switch (type) {
                case "I", "[I":
                    code.append("newarray int").append(NL);
                    break;
                case "Z", "[Z":
                    code.append("newarray boolean").append(NL);
                    break;
                default:
                    code.append("anewarray ").append(type).append(NL);
            }
        } else {
            var className = newInst.getCaller().getType();
            code.append("new ").append(className).append(NL);
        }
        return code.toString();
    }

/*
    private String generateNewArray(ArrayOperand newArray) {
        var code = new StringBuilder();

        for (var index: newArray.getIndexOperands()) {
            code.append(apply(index));
        }

        var elementType = types.getTypeDescriptor(newArray.getType());

        switch (elementType) {
            case "I":
                code.append("newarray int").append(NL);
                break;
            case "Z":
                code.append("newarray boolean").append(NL);
                break;
            default:
                code.append("anewarray ").append(elementType).append(NL);
        }

        return code.toString();
    }

    private String generateArrayLength(ArrayLengthInstruction arrayLength) {
        var code = new StringBuilder();
        code.append(apply(arrayLength.getOperand()));
        code.append("arraylength").append(NL);
        return code.toString();
    }

    private String generateArrayStore(ArrayStoreInstruction arrayStore) {
        var code = new StringBuilder();
        code.append(apply(arrayStore.getFirstOperand()));
        code.append(apply(arrayStore.getSecondOperand()));
        code.append(apply(arrayStore.getThirdOperand()));

        var elementType = types.getTypeDescriptor(arrayStore.getElementType());

        if (elementType.equals("I") || elementType.equals("Z")) {
            code.append("iastore").append(NL);
        } else if (elementType.equals("F")) {
            code.append("fastore").append(NL);
        } else if (elementType.equals("D")) {
            code.append("dastore").append(NL);
        } else if (elementType.equals("J")) {
            code.append("lastore").append(NL);
        } else {
            code.append("aastore").append(NL);
        }

        return code.toString();
    }

    private String generateArrayLoad(ArrayLoadInstruction arrayLoad) {
        var code = new StringBuilder();
        code.append(apply(arrayLoad.getFirstOperand()));
        code.append(apply(arrayLoad.getSecondOperand()));

        var elementType = types.getTypeDescriptor(arrayLoad.getElementType());

        if (elementType.equals("I") || elementType.equals("Z")) {
            code.append("iaload").append(NL);
        } else if (elementType.equals("F")) {
            code.append("faload").append(NL);
        } else if (elementType.equals("D")) {
            code.append("daload").append(NL);
        } else if (elementType.equals("J")) {
            code.append("laload").append(NL);
        } else {
            code.append("aaload").append(NL);
        }

        return code.toString();
    }
 */

}