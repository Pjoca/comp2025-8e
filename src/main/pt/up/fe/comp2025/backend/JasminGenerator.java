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
    Deque<String> stackLabel = new ArrayDeque<>();

    private int labelCounter = 0;

    int currentArrayIndex;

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
        generators.put(UnaryOpInstruction.class, this::generateUnaryOp);
        generators.put(NewInstruction.class, this::generateNew);
        generators.put(ArrayLengthInstruction.class, this::generateArrayLength);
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

        List<Instruction> instructions = method.getInstructions();
        for (int i = 0; i < instructions.size(); i++) {
            Instruction inst = instructions.get(i);

            // Check for peephole iinc pattern: tmp = x + 1; x = tmp
            if (i + 1 < instructions.size()
                    && inst instanceof AssignInstruction assign1
                    && instructions.get(i + 1) instanceof AssignInstruction assign2
                    && isIncrementThroughTemp(assign1, assign2)) {

                Operand destOperand = (Operand) assign2.getDest();
                int reg = currentMethod.getVarTable().get(destOperand.getName()).getVirtualReg();
                code.append(TAB).append("iinc ").append(reg).append(" 1").append(NL);
                i++; // skip the next instruction
                continue;
            }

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

    private boolean isIncrementThroughTemp(AssignInstruction first, AssignInstruction second) {
        if (!(first.getDest() instanceof Operand tempOperand)) return false;
        if (!(second.getDest() instanceof Operand finalOperand)) return false;
        if (!(second.getRhs() instanceof SingleOpInstruction singleOp)) return false;
        if (!(singleOp.getSingleOperand() instanceof Operand tmpUse)) return false;
        if (!tmpUse.getName().equals(tempOperand.getName())) return false;

        // Check if first is x+1 stored into temp
        if (!(first.getRhs() instanceof BinaryOpInstruction binaryOp)) return false;
        if (binaryOp.getOperation().getOpType() != OperationType.ADD) return false;

        Element left = binaryOp.getLeftOperand();
        Element right = binaryOp.getRightOperand();

        // Check one operand is final var and one is 1
        return (isSameVariable(left, finalOperand) && isLiteralOne(right)) ||
                (isSameVariable(right, finalOperand) && isLiteralOne(left));
    }


    private int calculateMaxStack(Method method) {
        try {
            int maxStack = 0;
            int currentStack;

            for (var inst : method.getInstructions()) {
                // Reset current stack for each instruction
                currentStack = 0;

                switch (inst.getClass().getSimpleName()) {
                    case "BinaryOpInstruction", "OpCondInstruction": currentStack = 2; break;
                    case "SingleOpInstruction": currentStack = 1; break;
                    case "AssignInstruction":
                        Instruction rhs = ((AssignInstruction) inst).getRhs();
                        if (rhs instanceof CallInstruction callRhs) {
                            currentStack = callRhs.getArguments().size();
                            if (!(callRhs instanceof InvokeStaticInstruction)) {
                                currentStack++;
                            }
                        } else {
                            currentStack = 1;
                        }
                        break;
                    case "CallInstruction":
                        CallInstruction call = (CallInstruction) inst;
                        currentStack = call.getArguments().size();
                        currentStack++;
                        break;
                    case "ReturnInstruction":
                        if (((ReturnInstruction) inst).hasReturnValue()) {
                            currentStack = 1;
                        }
                        break;
                }
                maxStack = Math.max(maxStack, currentStack);
            }
            // Ensure a minimum of 3 in the stack
            return Math.max(maxStack, 3);
        } catch (Exception e) {
            return 99;
        }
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

        // Check if the assignment can be optimized to iinc
        if (isIncrementByOne(assign)) {
            Operand destOperand = (Operand) assign.getDest();
            var varTable = currentMethod.getVarTable();
            int varIndex = varTable.get(destOperand.getName()).getVirtualReg();
            code.append("iinc ").append(varIndex).append(" 1").append(NL);
            return code.toString();
        }

        // Case of assignment to arrays: a[i] = value
        if (assign.getDest() instanceof ArrayOperand arrayOperand) {
            code.append(loadElement(arrayOperand)); // load array reference
            code.append(loadElement(arrayOperand.getIndexOperands().getFirst())); // load index
            code.append(apply(assign.getRhs())); // load the value to be stored

            var type = types.getTypeDescriptor(arrayOperand.getType());
            if (type.equals("I") || type.equals("Z")) {
                code.append("iastore").append(NL);
            } else {
                code.append("aastore").append(NL);
            }
            return code.toString();
        }

        // Case of reading array: x = a[i]
        if (assign.getRhs() instanceof SingleOpInstruction singleOp &&
                singleOp.getSingleOperand() instanceof ArrayOperand arrayOperand) {
            code.append(loadElement(arrayOperand));
            code.append(loadElement(arrayOperand.getIndexOperands().getFirst()));

            var type = types.getTypeDescriptor(arrayOperand.getType());
            if (type.equals("I") || type.equals("Z")) {
                code.append("iaload").append(NL);
            } else {
                code.append("aaload").append(NL);
            }

            // Store into destination
            if (assign.getDest() instanceof Operand operand) {
                code.append(storeElement(operand));
            } else {
                throw new NotImplementedException(assign.getDest().getClass());
            }
            return code.toString();
        }

        // Default case: local variable
        code.append(apply(assign.getRhs()));

        if (assign.getDest() instanceof Operand operand) {
            code.append(storeElement(operand));
        } else {
            throw new NotImplementedException(assign.getDest().getClass());
        }

        return code.toString();
    }

    private String storeElement(Operand operand) {
        var reg = currentMethod.getVarTable().get(operand.getName());
        var type = types.getTypeDescriptor(reg.getVarType());
        currentArrayIndex = reg.getVirtualReg();

        String storeOp;
        if (type.equals("I") || type.equals("Z")) {
            storeOp = (reg.getVirtualReg() <= 3) ?
                    "istore_" + reg.getVirtualReg() : "istore " + reg.getVirtualReg();
        } else {
            storeOp = (reg.getVirtualReg() <= 3) ?
                    "astore_" + reg.getVirtualReg() : "astore " + reg.getVirtualReg();
        }
        return storeOp + NL;
    }

    private String loadElement(Element elem) {
        if (elem instanceof LiteralElement lit) {
            String value = lit.getLiteral();
            String type = lit.getType().toString();

            if (type.equals("INT32") || type.equals("BOOLEAN")) {
                int intValue = Integer.parseInt(value);
                if (intValue >= -1 && intValue <= 5) {
                    return "iconst_" + intValue + NL;
                }
                if (intValue >= -128 && intValue <= 127) {
                    return "bipush " + intValue + NL;
                }
                return "sipush " + intValue + NL;
            }
        } else if (elem instanceof Operand operand) {
            // FIX: Use variable table type instead of operand type
            var varTableEntry = currentMethod.getVarTable().get(operand.getName());
            int reg = varTableEntry.getVirtualReg();
            var type = types.getTypeDescriptor(varTableEntry.getVarType());

            if (type.equals("I") || type.equals("Z")) {
                return (reg <= 3 ? "iload_" : "iload ") + reg + NL;
            } else {
                return (reg <= 3 ? "aload_" : "aload ") + reg + NL;
            }
        }
        throw new NotImplementedException(elem.getClass());
    }

    private boolean isIncrementByOne(AssignInstruction assign) {
        if (!(assign.getRhs() instanceof BinaryOpInstruction binaryOp)) {
            return false;
        }

        if (binaryOp.getOperation().getOpType() != OperationType.ADD) {
            return false;
        }

        if (!(assign.getDest() instanceof Operand destOperand)) {
            return false;
        }

        Element left = binaryOp.getLeftOperand();
        Element right = binaryOp.getRightOperand();

        return (isSameVariable(left, destOperand) && isLiteralOne(right)) ||
                (isSameVariable(right, destOperand) && isLiteralOne(left));
    }

    private boolean isSameVariable(Element element, Operand destOperand) {
        if (element instanceof Operand operand) {
            return operand.getName().equals(destOperand.getName());
        }
        return false;
    }

    private boolean isLiteralOne(Element element) {
        if (element instanceof LiteralElement literal) {
            String value = literal.getLiteral();
            String type = literal.getType().toString();
            return value.equals("1") && (type.equals("INT32") || type.equals("BOOLEAN"));
        }
        return false;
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

        // Check if comparing against zero
        boolean isRightZero = types.isZeroLiteral(binaryOp.getRightOperand());
        boolean isLeftZero = types.isZeroLiteral(binaryOp.getLeftOperand());

        String type = types.getTypeDescriptor(binaryOp.getLeftOperand().getType());
        String typePrefix = types.getPrefix(type);

        // Handle each operation type, checking for zero comparisons
        switch (binaryOp.getOperation().getOpType()) {
            case ADD -> {
                code.append(apply(binaryOp.getLeftOperand()));
                code.append(apply(binaryOp.getRightOperand()));
                code.append(typePrefix).append("add").append(NL);
            }
            case SUB -> {
                code.append(apply(binaryOp.getLeftOperand()));
                code.append(apply(binaryOp.getRightOperand()));
                code.append(typePrefix).append("sub").append(NL);
            }
            case MUL -> {
                code.append(apply(binaryOp.getLeftOperand()));
                code.append(apply(binaryOp.getRightOperand()));
                code.append(typePrefix).append("mul").append(NL);
            }
            case DIV -> {
                code.append(apply(binaryOp.getLeftOperand()));
                code.append(apply(binaryOp.getRightOperand()));
                code.append(typePrefix).append("div").append(NL);
            }
            case ANDB -> {
                code.append(apply(binaryOp.getLeftOperand()));
                code.append(apply(binaryOp.getRightOperand()));
                code.append(typePrefix).append("and").append(NL);
            }
            case ORB -> {
                code.append(apply(binaryOp.getLeftOperand()));
                code.append(apply(binaryOp.getRightOperand()));
                code.append(typePrefix).append("or").append(NL);
            }
            case LTH -> {
                if (isRightZero) {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(generateSingleCompare("iflt"));
                } else if (isLeftZero) {
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateSingleCompare("ifgt")); // 0 < x is equivalent to x > 0
                } else {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateCompare("if_icmplt"));
                }
            }
            case LTE -> {
                if (isRightZero) {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(generateSingleCompare("ifle"));
                } else if (isLeftZero) {
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateSingleCompare("ifge"));
                } else {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateCompare("if_icmple"));
                }
            }
            case GTH -> {
                if (isRightZero) {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(generateSingleCompare("ifgt"));
                } else if (isLeftZero) {
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateSingleCompare("iflt")); // 0 > x is equivalent to x < 0
                } else {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateCompare("if_icmpgt"));
                }
            }
            case GTE -> {
                if (isRightZero) {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(generateSingleCompare("ifge"));
                } else if (isLeftZero) {
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateSingleCompare("ifle"));
                } else {
                    code.append(apply(binaryOp.getLeftOperand()));
                    code.append(apply(binaryOp.getRightOperand()));
                    code.append(generateCompare("if_icmpge"));
                }
            }
            case EQ -> {
                code.append(apply(binaryOp.getLeftOperand()));
                code.append(apply(binaryOp.getRightOperand()));
                code.append(generateCompare("if_icmpeq"));
            }
            default -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        }

        return code.toString();
    }

    private String generateSingleCompare(String cmpInstruction) {
        String labelTrue = "j_true_" + labelCounter;
        String labelEnd = "j_end_" + labelCounter++;

        return String.format("%s %s\n" +
                        "    iconst_0\n" +
                        "    goto %s\n" +
                        "%s:\n" +
                        "    iconst_1\n" +
                        "%s:\n",
                cmpInstruction, labelTrue, labelEnd, labelTrue, labelEnd);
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

        stackLabel.push(singleOpCond.getLabel());

        code.append(apply(singleOpCond.getCondition()));
        code.append("ifne ").append(singleOpCond.getLabel()).append(NL);

        return code.toString();
    }

    private String generateOpCond(OpCondInstruction opCond) {
        var code = new StringBuilder();

        stackLabel.push(opCond.getLabel());

        code.append(apply(opCond.getCondition()));
        code.append("ifne ").append(opCond.getLabel()).append(NL);

        return code.toString();
    }

    private String generateGoto(GotoInstruction gotoInst) {
        var code = new StringBuilder();

        code.append("goto ").append(gotoInst.getLabel()).append(NL);
        code.append(stackLabel.pop()).append(":").append(NL);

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

        if (!(invoke instanceof InvokeStaticInstruction)) {
            int objectReg = getObjectRegister(invoke.getCaller());

            // Generates the appropriate aload
            if (objectReg <= 3) {
                code.append("aload_").append(objectReg).append(NL);
            } else {
                code.append("aload ").append(objectReg).append(NL);
            }
        }

        // Load arguments
        for (var arg : invoke.getArguments()) {
            code.append(apply(arg));
        }

        // Extract method name
        String method = invoke.getMethodName().toString().split(": ")[1];
        String methodName = method.split("\\.")[0];

        // Extract class name
        String clss = invoke.getCaller().toString().split(": ")[1];
        String className;
        if (clss.split("\\.")[1].startsWith("OBJECT")) {
            className = clss.split("\\.")[1].replaceAll("OBJECTREF\\(([^)]+)\\)", "$1");
        } else {
            className = clss.split("\\.")[0];
        }

        // Return and params type
        var returnType = types.getTypeDescriptor(invoke.getReturnType());
        var paramTypes = invoke.getArguments().stream()
                .map(op -> types.getTypeDescriptor(op.getType()))
                .collect(Collectors.joining());

        var methodDescriptor = "(" + paramTypes + ")" + returnType;

        code.append(invokeType).append(" ").append(className).append("/")
                .append(methodName).append(methodDescriptor).append(NL);

        return code.toString();
    }

    private int getObjectRegister(Element caller) {
        if (caller instanceof Operand) {
            Operand operand = (Operand) caller;
            var reg = currentMethod.getVarTable().get(operand.getName());
            if (reg != null) {
                return reg.getVirtualReg();
            }
        }
        // Default for constructors (uses aload_0 for this)
        return 0;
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

    private String generateUnaryOp(UnaryOpInstruction unary) {
        var code = new StringBuilder();

        code.append(apply(unary.getOperand()));

        String type = types.getTypeDescriptor(unary.getOperand().getType());

        if (Objects.requireNonNull(unary.getOperation().getOpType()) == OperationType.NOTB) {
            if (type.equals("I") || type.equals("Z")) {
                code.append("iconst_1").append(NL);
                code.append("ixor").append(NL);
            } else {
                throw new NotImplementedException("Bitwise NOT for type: " + type);
            }
        } else {
            throw new NotImplementedException(unary.getOperation().getOpType());
        }

        return code.toString();
    }

    private String generateNew(NewInstruction newInst) {
        var code = new StringBuilder();

        if (types.isArrayCreation(newInst)) {
            String arrayLoader = currentArrayIndex <= 3 ? "iload_" + currentArrayIndex : "iload " + currentArrayIndex;
            code.append(arrayLoader).append(NL);
            var type = types.getTypeDescriptor(newInst.getCaller().getType());
            if (type.equals("I") || type.equals("[I")) {
                code.append("newarray int").append(NL);
            } else if (type.equals("Z") || type.equals("[Z")) {
                code.append("newarray boolean").append(NL);
            } else {
                code.append("anewarray ").append(type.replace("[", "")).append(NL);
            }
        } else {
            String type = newInst.getCaller().getType().toString();
            String className;
            if (type.startsWith("CLASS")){
                className = type.replaceAll("CLASS\\(([^)]+)\\)", "$1");
            } else {
                className = type;
            }

            code.append("new ").append(className).append(NL);
        }
        return code.toString();
    }

    private String generateArrayLength(ArrayLengthInstruction arrayLength) {
        var code = new StringBuilder();
        code.append(apply(arrayLength.getCaller()));
        code.append("arraylength").append(NL);
        return code.toString();
    }

}