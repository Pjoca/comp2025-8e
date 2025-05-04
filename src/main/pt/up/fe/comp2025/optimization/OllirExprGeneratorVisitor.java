package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.PreorderJmmVisitor;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

import java.util.ArrayList;
import java.util.List;

import static pt.up.fe.comp2025.ast.Kind.*;

/**
 * Generates OLLIR code from JmmNodes that are expressions.
 */
public class OllirExprGeneratorVisitor extends PreorderJmmVisitor<Void, OllirExprResult> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";

    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;


    public OllirExprGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
    }


    @Override
    protected void buildVisitor() {
        addVisit(VAR_REF_EXPR, this::visitVarRef);
        addVisit(BINARY_EXPR, this::visitBinExpr);
        addVisit(INTEGER_LITERAL, this::visitInteger);
        addVisit(BOOLEAN_LITERAL, this::visitBoolean);
        addVisit(STRING_LITERAL, this::visitString);
        addVisit(METHOD_CALL_EXPR, this::visitMethodCallExpr);
        addVisit(NEW_ARRAY_EXPR, this::visitNewArrayExpr);
        addVisit(ARRAY_ACCESS_EXPR, this::visitArrayAccessExpr);
        addVisit(RELATIONAL_EXPR, this::visitRelationalExpr);
        addVisit(LOGICAL_EXPR, this::visitLogicalExpr);
        addVisit(LENGTH_EXPR, this::visitLengthExpr);
        addVisit(NEW_OBJECT_EXPR, this::visitNewObjectExpr);
        addVisit(THIS_EXPR, this::visitThisExpr);
        addVisit(PAREN_EXPR, this::visitParenExpr);

        setDefaultVisit(this::defaultVisit);
    }


    private OllirExprResult visitInteger(JmmNode node, Void unused) {
        var intType = TypeUtils.newIntType();
        String ollirIntType = ollirTypes.toOllirType(intType);
        String code = node.get("value") + ollirIntType;
        return new OllirExprResult(code);
    }


    private OllirExprResult visitBoolean(JmmNode node, Void unused) {
        var booleanType = TypeUtils.newBooleanType();
        String ollirBooleanType = ollirTypes.toOllirType(booleanType);
        String code = node.get("value") + ollirBooleanType;
        return new OllirExprResult(code);
    }


    private OllirExprResult visitString(JmmNode node, Void unused) {
        var stringType = TypeUtils.newStringType();
        String ollirStringType = ollirTypes.toOllirType(stringType);
        String code = node.get("value") + ollirStringType;
        return new OllirExprResult(code);
    }


    private OllirExprResult visitBinExpr(JmmNode node, Void unused) {

        var lhs = visit(node.getChild(0));
        var rhs = visit(node.getChild(1));

        StringBuilder computation = new StringBuilder();

        // code to compute the children
        computation.append(lhs.getComputation());
        computation.append(rhs.getComputation());

        // code to compute self
        Type resType = TypeUtils.getExprType(node, (JmmSymbolTable) table);
        String resOllirType = ollirTypes.toOllirType(resType);
        String code = ollirTypes.nextTemp() + resOllirType;

        computation.append(code).append(SPACE)
                .append(ASSIGN).append(resOllirType).append(SPACE)
                .append(lhs.getCode()).append(SPACE);

        Type type =TypeUtils.getExprType(node, (JmmSymbolTable) table);
        computation.append(node.get("op")).append(ollirTypes.toOllirType(type)).append(SPACE)
                .append(rhs.getCode()).append(END_STMT);

        return new OllirExprResult(code, computation);
    }


    private OllirExprResult visitVarRef(JmmNode node, Void unused) {
        var id = node.get("name");
        Type type = TypeUtils.getExprType(node, (JmmSymbolTable) table);
        String ollirType = ollirTypes.toOllirType(type);

        String code = id + ollirType;

        return new OllirExprResult(code);
    }


    private OllirExprResult visitMethodCallExpr(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();

        JmmNode targetNode = node.getChild(0);
        String methodName = node.get("methodName");

        OllirExprResult target = visit(targetNode);
        computation.append(target.getComputation());

        String targetCode = target.getCode();
        String[] parts = targetCode.split("\\.");
        if (parts.length == 2 && parts[0].equals(parts[1])) {
            targetCode = parts[0];
        }

        String callPrefix = (targetCode.matches("[a-zA-Z_$][a-zA-Z\\d_$]*") || isStaticCall(targetNode))
                ? "invokestatic" : "invokevirtual";

        List<String> argsCode = new ArrayList<>();
        for (int i = 1; i < node.getChildren().size(); i++) {
            JmmNode argNode = node.getChild(i);

            // Detecta se é acesso a array com índice complexo
            if (argNode.getKind().equals("ArrayAccessExpr") &&
                    argNode.getChild(1).getKind().equals("MethodCallExpr")) {

                // 1. Avalia o índice (method call)
                OllirExprResult index = visit(argNode.getChild(1));
                computation.append(index.getComputation());

                String tempIndex = ollirTypes.nextTemp() + ".i32";
                computation.append(tempIndex).append(" :=.i32 ")
                        .append(index.getCode()).append(END_STMT);

                // 2. Avalia o array
                String arrayName = argNode.getChild(0).get("name");
                String tempArrayAccess = ollirTypes.nextTemp() + ".i32";
                computation.append("   ").append(tempArrayAccess).append(" :=.i32 ")
                        .append(arrayName).append(".array.i32[").append(tempIndex).append("].i32")
                        .append(END_STMT);

                argsCode.add(tempArrayAccess);

            } else {
                OllirExprResult arg = visit(argNode);
                computation.append(arg.getComputation());
                argsCode.add(arg.getCode());
            }
        }

        if (hasVarArgsParams(methodName)) {
            // Cria array temporário com os argumentos
            int paramSize = table.getParameters(methodName).size() - 1;
            int argsSize = (node.getNumChildren() - paramSize) - 1;
            String arrayTemp = ollirTypes.nextTemp() + ".array.i32";
            String arrayAlloc = arrayTemp + " :=.array.i32 new(array, " + argsSize + ".i32).array.i32;\n";
            computation.append(arrayAlloc);

            for (int i = 1; i < argsSize + 1; i++) {
                int index = i + paramSize;
                OllirExprResult arg = visit(node.getChild(index));
                computation.append(arg.getComputation());

                String assign = arrayTemp + "[" + (i - 1) + ".i32].i32 :=.i32 " + arg.getCode() + ";\n";
                computation.append(assign);
            }

            argsCode.clear();
            argsCode.add(arrayTemp);
        }

        Type returnType = TypeUtils.getExprType(node, (JmmSymbolTable) table);
        String ollirRetType = ollirTypes.toOllirType(returnType);

        String args = argsCode.isEmpty() ? "" : ", " + String.join(", ", argsCode);
        String code = String.format(" %s(%s, \"%s\"%s)%s", callPrefix, targetCode, methodName, args, ollirRetType);

        return new OllirExprResult(code, computation);
    }

    // Verifica se é chamada estática
    private boolean isStaticCall(JmmNode targetNode) {
        return targetNode.getKind().equals("VarRefExpr") &&
                (targetNode.get("name").equals("io") || targetNode.get("name").equals("System"));
    }

    private boolean hasVarArgsParams(String methodName) {
        if (table.getParameters(methodName) != null) {
            for (var param : table.getParameters(methodName)) {
                if (param.getType().hasAttribute("VarArgsType")) {
                    return true;
                }
            }
        }
        return false;
    }


    private OllirExprResult visitNewArrayExpr(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();

        Type nodeType = TypeUtils.getExprType(node, (JmmSymbolTable) table);

        // Visita a expressão de tamanho do array
        JmmNode sizeExprNode = node.getChild(0);
        OllirExprResult sizeExpr = visit(sizeExprNode);

        computation.append(sizeExpr.getComputation());

        // Tipo do array em OLLIR (.array.i32)
        String ollirElementType = ollirTypes.toOllirType(nodeType);

        // Cria a chamada OLLIR
        String code = String.format("new(array, %s)%s", sizeExpr.getCode(), ollirElementType);


        return new OllirExprResult(code, computation);
    }

    private OllirExprResult visitArrayAccessExpr(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();

        // Visit the array and index expressions
        OllirExprResult array = visit(node.getChild(0));
        OllirExprResult index = visit(node.getChild(1));

        computation.append(array.getComputation());
        computation.append(index.getComputation());

        // Infer the result type (e.g., i32)
        Type resultType = TypeUtils.getExprType(node, (JmmSymbolTable) table);
        String ollirType = ollirTypes.toOllirType(resultType);

        String temp = ollirTypes.nextTemp();
        String result = temp + ollirType;

        computation.append(String.format("%s :=%s %s[%s]%s;\n",
                result, ollirType, array.getCode(), index.getCode(), ollirType));

        return new OllirExprResult(result, computation);
    }



    private OllirExprResult visitRelationalExpr(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();

        OllirExprResult left = visit(node.getChild(0));
        OllirExprResult right = visit(node.getChild(1));

        computation.append(left.getComputation());
        computation.append(right.getComputation());

        // Descobre o tipo base dos operandos (para o operador OLLIR correto)
        Type leftType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table);
        String typeSuffix = ollirTypes.toOllirType(leftType); // Ex: .i32

        // Determina o operador com o sufixo de tipo
        String operator = switch (node.get("op")) {
            case "<" -> "<" + typeSuffix;
            case ">" -> ">" + typeSuffix;
            case "<=" -> "<=" + typeSuffix;
            case ">=" -> ">=" + typeSuffix;
            case "==" -> "==" + typeSuffix;
            case "!=" -> "!=" + typeSuffix;
            default -> throw new RuntimeException("Operador relacional desconhecido: " + node.get("op"));
        };

        // Gera um temporário para o resultado booleano
        String temp = ollirTypes.nextTemp();
        String resultCode = temp + ".bool";

        // Cria a chamada OLLIR
        computation.append(String.format("%s :=.bool %s %s %s;\n", resultCode, left.getCode(), operator, right.getCode()));

        return new OllirExprResult(resultCode, computation);
    }


    private OllirExprResult visitLogicalExpr(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();

        // Left and right expressions
        OllirExprResult left = visit(node.getChild(0));
        OllirExprResult right = visit(node.getChild(1));

        computation.append(left.getComputation());

        String tempResult = ollirTypes.nextTemp() + ".bool";

        String labelShortCircuit = ollirTypes.nextLabel("shortcircuit");
        String labelEnd = ollirTypes.nextLabel("end");

        String op = node.get("op");

        if (op.equals("&&")) {
            // If left == 0 (false), skip evaluating right
            computation.append("if (").append(left.getCode()).append(" ==.bool 0.bool) goto ").append(labelShortCircuit).append(";\n");

            computation.append(right.getComputation());

            computation.append("if (").append(right.getCode()).append(" ==.bool 0.bool) goto ").append(labelShortCircuit).append(";\n");
            computation.append(tempResult).append(" :=.bool 1.bool;\n");
            computation.append("goto ").append(labelEnd).append(";\n");

            computation.append(labelShortCircuit).append(":\n");
            computation.append(tempResult).append(" :=.bool 0.bool;\n");

        } else if (op.equals("||")) {
            // If left == 1 (true), skip evaluating right
            computation.append("if (").append(left.getCode()).append(" ==.bool 1.bool) goto ").append(labelShortCircuit).append(";\n");

            computation.append(right.getComputation());

            computation.append("if (").append(right.getCode()).append(" ==.bool 1.bool) goto ").append(labelShortCircuit).append(";\n");
            computation.append(tempResult).append(" :=.bool 0.bool;\n");
            computation.append("goto ").append(labelEnd).append(";\n");

            computation.append(labelShortCircuit).append(":\n");
            computation.append(tempResult).append(" :=.bool 1.bool;\n");

        } else {
            throw new RuntimeException("Unknown logical operator: " + op);
        }

        computation.append(labelEnd).append(":\n");

        return new OllirExprResult(tempResult, computation);
    }



    private OllirExprResult visitLengthExpr(JmmNode node, Void unused) {
        OllirExprResult arrayExpr = visit(node.getChild(0));

        StringBuilder computation = new StringBuilder();
        computation.append(arrayExpr.getComputation());

        String arrayCode = arrayExpr.getCode(); // código do array
        if (!arrayCode.endsWith(".i32")) {
            arrayCode += ".i32";
        }

        String temp = ollirTypes.nextTemp() + ".i32";
        computation.append(temp)
                .append(" :=.i32 arraylength(")
                .append(arrayCode)
                .append(").i32")
                .append(END_STMT);

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitNewObjectExpr(JmmNode node, Void unused) {
        StringBuilder computation = new StringBuilder();

        Type nodeType = TypeUtils.getExprType(node, (JmmSymbolTable) table);
        String objectName = ollirTypes.toOllirType(nodeType);
        String objectType = objectName.startsWith(".") ? objectName.substring(1) : objectName;
        String temp = ollirTypes.nextTemp() + "." + objectType;

        computation.append(String.format(" %s := %s new(%s)%s", temp, objectName, objectType, objectName));
        computation.append(END_STMT);
        computation.append(String.format(" invokespecial(%s, \"<init>\").V", temp));
        computation.append(END_STMT);

        return new OllirExprResult(temp, computation);
    }

    private OllirExprResult visitThisExpr(JmmNode node, Void unused) {
        String id = "this";
        Type type = TypeUtils.getExprType(node, (JmmSymbolTable) table);
        String ollirType = ollirTypes.toOllirType(type);

        String code = id + ollirType;

        return new OllirExprResult(code);
    }

    private OllirExprResult visitParenExpr(JmmNode node, Void unused) {
        return visit(node.getChild(0));
    }




    /**
     * Default visitor. Visits every child node and return an empty result.
     *
     * @param node
     * @param unused
     * @return
     */
    private OllirExprResult defaultVisit(JmmNode node, Void unused) {

        for (var child : node.getChildren()) {
            visit(child);
        }

        return OllirExprResult.EMPTY;
    }

}
