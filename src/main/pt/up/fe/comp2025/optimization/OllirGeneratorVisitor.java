package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.comp2025.symboltable.JmmSymbolTable;

import java.util.List;
import java.util.stream.Collectors;

import static pt.up.fe.comp2025.ast.Kind.*;

/**
 * Generates OLLIR code from JmmNodes that are not expressions.
 */
public class OllirGeneratorVisitor extends AJmmVisitor<Void, String> {

    private static final String SPACE = " ";
    private static final String ASSIGN = ":=";
    private final String END_STMT = ";\n";
    private final String NL = "\n";
    private final String L_BRACKET = " {\n";
    private final String R_BRACKET = "}\n";


    private final SymbolTable table;

    private final TypeUtils types;
    private final OptUtils ollirTypes;

    private String currentMethod;


    private final OllirExprGeneratorVisitor exprVisitor;

    public OllirGeneratorVisitor(SymbolTable table) {
        this.table = table;
        this.types = new TypeUtils(table);
        this.ollirTypes = new OptUtils(types);
        exprVisitor = new OllirExprGeneratorVisitor(table);
    }


    @Override
    protected void buildVisitor() {

        addVisit(PROGRAM, this::visitProgram);
        addVisit(CLASS_DECL, this::visitClass);
        addVisit(METHOD_DECL, this::visitMethodDecl);
        addVisit(PARAM, this::visitParam);
        addVisit(PARAM_LIST, this::visitParam);
        addVisit(RETURN_STMT, this::visitReturn);
        addVisit(ASSIGN_STMT, this::visitAssignStmt);
        addVisit(ARRAY_ASSIGN_STMT, this::visitAssignStmt);
        addVisit(IMPORT_STMT, this::visitImportStmt);
        addVisit(EXPR_STMT, this::visitExprStmt);
        addVisit(IF_STMT, this::visitIfStmt);
        addVisit(WHILE_STMT, this::visitWhileStmt);

        setDefaultVisit(this::defaultVisit);
    }


    private String visitExprStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        if (!node.getChildren().isEmpty()) {
            var expr = exprVisitor.visit(node.getChild(0));
            code.append(expr.getComputation());
            code.append(expr.getCode());
            code.append(END_STMT);
        }

        return code.toString();
    }


    private String visitImportStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        code.append("import");
        code.append(SPACE);
        code.append(node.get("name"));
        code.append(END_STMT);

        return code.toString();
    }

    private String visitAssignStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        JmmNode lhs = node.getChild(0);
        JmmNode rhsNode = node.getChild(1);
        OllirExprResult rhs = exprVisitor.visit(rhsNode);

        code.append(rhs.getComputation());

        if (lhs.getKind().equals("ArrayAccessExpr")) {
            // Assign to array element
            OllirExprResult array = exprVisitor.visit(lhs.getChild(0));
            OllirExprResult index = exprVisitor.visit(lhs.getChild(1));

            code.append(array.getComputation());
            code.append(index.getComputation());

            Type rhsType = TypeUtils.getExprType(rhsNode, (JmmSymbolTable) table);
            String ollirType = ollirTypes.toOllirType(rhsType);

            code.append(String.format("%s[%s]%s :=%s %s%s",
                    array.getCode(), index.getCode(), ollirType, ollirType,
                    rhs.getCode(), END_STMT));

        } else {
            // Regular variable assignment
            Type thisType = TypeUtils.getExprType(lhs, (JmmSymbolTable) table);
            String typeString = ollirTypes.toOllirType(thisType);
            String varName = lhs.get("name");

            // Se for variável da classe, usar putfield
            if (isVarField(varName)&&
                    (node.getNumChildren() > 0 && node.getChild(0).getKind().equals("VarRefExpr"))) {
                code.append("putfield(this, ")
                        .append(varName).append(typeString).append(", ")
                        .append(rhs.getCode())
                        .append(").V").append(END_STMT);
            } else {
                code.append(varName).append(typeString)
                        .append(SPACE).append(ASSIGN)
                        .append(typeString).append(SPACE)
                        .append(rhs.getCode()).append(END_STMT);
            }

        }

        return code.toString();
    }



    private String visitReturn(JmmNode node, Void unused) {
        Type retType = TypeUtils.getExprType(node.getChild(0), (JmmSymbolTable) table);
        StringBuilder code = new StringBuilder();
        String type = ollirTypes.toOllirType(retType);

        var expr = node.getNumChildren() > 0 ? exprVisitor.visit(node.getChild(0)) : OllirExprResult.EMPTY;
        code.append(expr.getComputation());

        String returnVar = " ";
        if (node.getNumChildren() > 0) {
            JmmNode returnNode = node.getChild(0);
            if (returnNode.getKind().equals("VarRefExpr")) {
                returnVar = returnNode.get("name");
            }
        }

        if (isVarField(returnVar) &&
                (node.getNumChildren() > 0 && node.getChild(0).getKind().equals("VarRefExpr"))) {
            // Variável de instância -> getfield
            String tmp = ollirTypes.nextTemp();
            code.append(tmp).append(ollirTypes.toOllirType(retType))
                    .append(" :=.").append(ollirTypes.toOllirType(retType).substring(1)) // remove o "." do tipo
                    .append(" getfield(this, ").append(expr.getCode()).append(")")
                    .append(ollirTypes.toOllirType(retType)).append(END_STMT);
            code.append("ret").append(ollirTypes.toOllirType(retType)).append(" ").append(tmp)
                    .append(ollirTypes.toOllirType(retType)).append(END_STMT);
        } else {
            if (!expr.getComputation().isEmpty() || expr.getCode().contains("invoke")) {
                String temp = ollirTypes.nextTemp() + type;
                code.append(temp).append(" :=").append(type);
                code.append(SPACE).append(expr.getCode()).append(END_STMT);
                code.append("ret");
                code.append(type);
                code.append(SPACE);
                code.append(temp);
                code.append(END_STMT);
            } else {
                code.append("ret");
                code.append(type);
                code.append(SPACE);
                code.append(expr.getCode());
                code.append(END_STMT);
            }
        }

        return code.toString();
    }


    private String visitParam(JmmNode param, Void unused) {
        var typeCode = ollirTypes.toOllirType(param.getChild(0));
        var id = param.get("name");

        if (param.getKind().equals("VarArgsParam")) {
            typeCode = ".array" + typeCode;
        }

        String code = id + typeCode;

        return code;
    }


    private String visitMethodDecl(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder(".method ");

        boolean isPublic = node.getBoolean("isPublic", false);
        if (isPublic) {
            code.append("public ");
        }

        boolean isStatic = node.getBoolean("isStatic", false);
        if (isStatic) {
            code.append("static ");
        }

        var listParams = node.getChildren(PARAM_LIST);
        boolean isVarArg = false;
        for (var param : listParams) {
            int lastChild = param.getNumChildren() - 1;
            if (param.getKind().equals("ParamList") &&
                    param.getChild(lastChild).getKind().equals("VarArgsParam")) {
                isVarArg = true;
            }
            if (param.getKind().equals("VarArgsParam")) {
                isVarArg = true;
            }
        }
        if (isVarArg) {
            code.append("varargs ");
        }

        // Set the method name in the JmmNode using TypeUtils
        String methodName = node.get("name");
        currentMethod = node.get("name");
        TypeUtils.setMethodName(node, methodName);  // Storing method name in the node

        // Retrieve the method name from the JmmNode using TypeUtils
        String retrievedMethodName = TypeUtils.getMethodName(node); // Fetching method name from the node
        code.append(retrievedMethodName); // Using the retrieved method name

        // params
        code.append("(");
        if (node.getChild(1).getKind().equals("ParamList")) {
            List<JmmNode> params = node.getChild(1).getChildren();
            String paramsCode = params.stream()
                    .map(p -> visitParam(p, null))
                    .collect(Collectors.joining(", "));
            code.append(paramsCode);
        } else if (node.getChild(1).getKind().equals("Param")) {
            // metodo com apenas 1 parâmetro (sem ParamList)
            code.append(visitParam(node.getChild(1), null));
        }
        code.append(")");

        // type
        var returnTypeNode = node.getChild(0);
        var retType = ollirTypes.toOllirType(TypeUtils.convertType(returnTypeNode));
        code.append(retType);
        code.append(L_BRACKET);

        // Method body (statements)
        var stmtsCode = node.getChildren(STMT).stream()
                .map(this::visit)
                .collect(Collectors.joining("\n   ", "   ", ""));
        code.append(stmtsCode);

        // Se o metodo for .V e não houver return explícito, adiciona ret.V;
        if (retType.equals(".V") && node.getChildren(RETURN_STMT).isEmpty()) {
            code.append("ret.V;");
        }

        code.append(R_BRACKET);
        code.append(NL);



        return code.toString();
    }


    private String visitClass(JmmNode node, Void unused) {

        StringBuilder code = new StringBuilder();

        code.append(NL);
        code.append(table.getClassName());

        if (table.getSuper() != null) {
            code.append(" extends ").append(table.getSuper());
        }

        code.append(L_BRACKET);
        code.append(NL);

        // Adiciona campos da classe (fields)
        for (var field : table.getFields()) {
            String ollirType = ollirTypes.toOllirType(field.getType());
            code.append(".field public ").append(field.getName()).append(ollirType).append(";\n");
        }

        code.append(NL);
        code.append(buildConstructor());
        code.append(NL);

        for (var child : node.getChildren(METHOD_DECL)) {
            var result = visit(child);
            code.append(result);
        }

        code.append(R_BRACKET);
        return code.toString();
    }


    private String buildConstructor() {

        return """
                .construct %s().V {
                    invokespecial(this, "<init>").V;
                }
                """.formatted(table.getClassName());
    }


    private String visitProgram(JmmNode node, Void unused) {

        StringBuilder code = new StringBuilder();

        node.getChildren().stream()
                .map(this::visit)
                .forEach(code::append);

        return code.toString();
    }

    private String visitIfStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        var cond = exprVisitor.visit(node.getChild(0));
        code.append(cond.getComputation());

        String thenLabel = ollirTypes.nextLabel("then");
        String endLabel = ollirTypes.nextLabel("endif");

        code.append("if (").append(cond.getCode()).append(") goto ").append(thenLabel).append(END_STMT);

        var elseStmts = node.getChild(2).getChildren();
        for (var stmt : elseStmts) {
            code.append(visit(stmt));
        }
        code.append("goto ").append(endLabel).append(END_STMT);

        code.append(thenLabel).append(":\n");
        var thenStmts = node.getChild(1).getChildren();
        for (var stmt : thenStmts) {
            code.append(visit(stmt));
        }

        code.append(endLabel).append(":\n");

        return code.toString();
    }


    private String visitWhileStmt(JmmNode node, Void unused) {
        StringBuilder code = new StringBuilder();

        String condLabel = ollirTypes.nextLabel("whileCond");
        String bodyLabel = ollirTypes.nextLabel("whileBody");
        String endLabel = ollirTypes.nextLabel("endWhile");

        code.append(condLabel).append(":\n");

        var cond = exprVisitor.visit(node.getChild(0));
        code.append(cond.getComputation());
        code.append("if (").append(cond.getCode()).append(") goto ").append(bodyLabel).append(END_STMT);
        code.append("goto ").append(endLabel).append(END_STMT);

        code.append(bodyLabel).append(":\n");
        for (var stmt : node.getChild(1).getChildren()) {
            code.append(visit(stmt));
        }
        code.append("goto ").append(condLabel).append(END_STMT);

        code.append(endLabel).append(":\n");

        return code.toString();
    }


    /**
     * Default visitor. Visits every child node and return an empty string.
     *
     * @param node
     * @param unused
     * @return
     */
    private String defaultVisit(JmmNode node, Void unused) {

        for (var child : node.getChildren()) {
            visit(child);
        }

        return "";
    }

    private boolean isVarField(String varName) {
        for (var param : table.getParameters(currentMethod)) {
            if (param.getName().equals(varName)) {
                return false;
            }
        }

        for (var local : table.getLocalVariables(currentMethod)) {
            if (local.getName().equals(varName)) {
                return false;
            }
        }

        return true;
    }
}
