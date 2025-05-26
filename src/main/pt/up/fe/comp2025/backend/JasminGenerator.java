package pt.up.fe.comp2025.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.type.*;
import org.specs.comp.ollir.tree.TreeNode;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.specs.util.classmap.FunctionClassMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;
import pt.up.fe.specs.util.utilities.StringLines;

import java.util.*;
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

    boolean insideBranch = false;
    int afterBranchCounter = 0;
    String currentLabel;

    private int labelCounter = 0;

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
        generators.put(SingleOpCondInstruction.class, this::generateSingleOpCond);
        generators.put(OpCondInstruction.class, this::generateOpCond);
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
        code.append(TAB).append(".limit stack ").append("99").append(NL);
        code.append(TAB).append(".limit locals ").append(maxLocals).append(NL);

        for (var inst : method.getInstructions()) {
            if (insideBranch && afterBranchCounter == 1) {
                code.append(TAB).append(currentLabel).append(":").append(NL);
                insideBranch = false;
                afterBranchCounter = 0;
            } else if (insideBranch && afterBranchCounter == 0) {
                afterBranchCounter = 1;
            }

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
        int maxStack = 0;
        int currentStack = 0;

        for (Instruction instr : method.getInstructions()) {
            int delta = getStackDelta(instr);
            currentStack += delta;

            if (currentStack > maxStack) {
                maxStack = currentStack;
            }

            // Ensures the stack never goes negative
            if (currentStack < 0) {
                currentStack = 0;
            }
        }

        // Ensures a minimum of 1 for non-empty methods
        if (!method.getInstructions().isEmpty() && maxStack == 0) {
            maxStack = 1;
        }

        return maxStack;
    }

    private int getStackDelta(Instruction instr) {
        return switch (instr.getInstType()) {
            case BINARYOPER, BRANCH -> -1;
            case LDC, NOPER -> 1;
            case CALL -> getCallDelta((CallInstruction) instr);
            case RETURN -> getReturnDelta((ReturnInstruction) instr);
            case PUTFIELD -> -2;
            default -> 0;
        };
    }

    private int getCallDelta(CallInstruction callInstr) {
        int args = callInstr.getArguments().size();

        if (callInstr instanceof InvokeVirtualInstruction || callInstr instanceof InvokeSpecialInstruction) {
            args += 1;
        }

        int effect = -args;

        if (!BuiltinType.is(callInstr.getReturnType(), BuiltinKind.VOID)) {
            effect += 1;
        }

        return effect;
    }

    private int getReturnDelta(ReturnInstruction instr) {
        // Return without value does not affect the stack
        if (!instr.hasReturnValue()) {
            return 0;
        }
        // Return with value consumes 1
        return -1;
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

        if (type.equals("INT32") || type.equals("BOOLEAN")) {
            try {
                int intValue = Integer.parseInt(value);
                if (intValue == -1) return "iconst_m1" + NL;
                if (intValue >= 0 && intValue <= 5) return "iconst_" + intValue + NL;
                if (intValue >= -128 && intValue <= 127) return "bipush " + intValue + NL;
                if (intValue >= -32768 && intValue <= 32767) return "sipush " + intValue + NL;
            } catch (NumberFormatException e) {
                // Fall through to ldc
            }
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

        // load operand type
        String type = types.getTypeDescriptor(binaryOp.getLeftOperand().getType());
        String typePrefix = types.getPrefix(type);

        // apply operation
        switch (binaryOp.getOperation().getOpType()) {
            case ADD -> code.append(typePrefix).append("add").append(NL);
            case SUB -> code.append(typePrefix).append("sub").append(NL);
            case MUL -> code.append(typePrefix).append("mul").append(NL);
            case DIV -> code.append(typePrefix).append("div").append(NL);
            case ANDB -> code.append(typePrefix).append("and").append(NL);
            case ORB -> code.append(typePrefix).append("or").append(NL);
            case LTH -> code.append(generateCompare("if_icmplt"));
            case LTE -> code.append(generateCompare("if_icmple"));
            case GTH -> code.append(generateCompare("if_icmpgt"));
            case GTE -> code.append(generateCompare("if_icmpge"));
            case EQ -> code.append(generateCompare("if_icmpeq"));
            default -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        return code.toString();
    }

    private String generateCompare(String cmpInstruction) {
        String labelTrue = "j_true_" + labelCounter;
        String labelEnd = "j_end_" + labelCounter++;

        return """
        %s
          iconst_0
          goto %s
        %s:
          iconst_1
        %s:
        """.formatted(cmpInstruction + " " + labelTrue, labelEnd, labelTrue, labelEnd);
    }


    private String generateReturn(ReturnInstruction returnInst) {
        var code = new StringBuilder();
        returnInst.getOperand()
                .map(this::apply)
                .ifPresent(code::append);

        if (returnInst.hasReturnValue()) {
            var type = types.getTypeDescriptor(returnInst.getReturnType());
            code.append(types.getPrefix(type)).append("return").append(NL);
        } else {
            code.append("return").append(NL);
        }
        return code.toString();
    }

    private String generateSingleOpCond(SingleOpCondInstruction singleOpCond) {
        var code = new StringBuilder();

        currentLabel = singleOpCond.getLabel();

        code.append(apply(singleOpCond.getCondition()));
        code.append("ifne ").append(singleOpCond.getLabel()).append(NL);

        return code.toString();
    }

    private String generateOpCond(OpCondInstruction opCond) {
        var code = new StringBuilder();

        currentLabel = opCond.getLabel();

        code.append(apply(opCond.getCondition()));
        code.append("ifne ").append(opCond.getLabel()).append(NL);

        return code.toString();
    }

    private String generateGoto(GotoInstruction gotoInst) {
        var code = new StringBuilder();

        code.append("goto ").append(gotoInst.getLabel()).append(NL);
        code.append(currentLabel).append(":").append(NL);

        insideBranch = true;
        currentLabel = gotoInst.getLabel();

        return code.toString();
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