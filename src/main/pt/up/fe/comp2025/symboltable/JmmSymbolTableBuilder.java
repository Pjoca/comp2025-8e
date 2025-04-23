package pt.up.fe.comp2025.symboltable;

import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.Type;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp2025.ast.Kind;
import pt.up.fe.comp2025.ast.TypeUtils;
import pt.up.fe.specs.util.SpecsCheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static pt.up.fe.comp2025.ast.Kind.*;

public class JmmSymbolTableBuilder {

    private List<Report> reports;

    public List<Report> getReports() {
        return reports;
    }


    private static Report newError(JmmNode node, String message) {
        return Report.newError(
                Stage.SEMANTIC,
                node.getLine(),
                node.getColumn(),
                message,
                null);
    }

    public JmmSymbolTable build(JmmNode root) {
        reports = new ArrayList<>();

        var classDecl = root.getChildren(CLASS_DECL).get(0);
        SpecsCheck.checkArgument(Kind.CLASS_DECL.check(classDecl), () -> "Expected a class declaration: " + classDecl);
        String className = classDecl.get("name");

        String superClass = classDecl.hasAttribute("extended") ? classDecl.get("extended") : null;

        var imports = buildImports(root);
        var methods = buildMethods(classDecl);
        var returnTypes = buildReturnTypes(classDecl);
        var params = buildParams(classDecl);
        var locals = buildLocals(classDecl);
        var fields = buildFields(classDecl);

        return new JmmSymbolTable(className, methods, imports, returnTypes, params, locals, superClass, fields);
    }

    private Map<String, Type> buildReturnTypes(JmmNode classDecl) {
        return classDecl.getChildren(METHOD_DECL).stream()
                .collect(Collectors.toMap(
                        method -> method.get("name"),
                        method -> TypeUtils.convertType(method.getChildren(TYPE).get(0))
                ));
    }

    private Map<String, List<Symbol>> buildParams(JmmNode classDecl) {
        return classDecl.getChildren(METHOD_DECL).stream()
                .collect(Collectors.toMap(
                        method -> method.get("name"),
                        method -> {
                            List<Symbol> symbols = new ArrayList<>();
                            var paramList = method.getChildren(PARAM_LIST);

                            if (!paramList.isEmpty()) {
                                // Normal params
                                for (JmmNode param : paramList.get(0).getChildren(PARAM)) {
                                    Type type = TypeUtils.convertType(param.getChildren(TYPE).get(0));
                                    String name = param.get("name");
                                    symbols.add(new Symbol(type, name));
                                }

                                // Varargs param (no máximo 1, no fim da lista)
                                for (JmmNode varargs : paramList.get(0).getChildren(VAR_ARGS_PARAM)) {
                                    Type type = TypeUtils.convertType(varargs.getChildren(TYPE).get(0));
                                    type = new Type(type.getName(), true); // Varargs = array
                                    type.put("VarArgsType", "true");
                                    String name = varargs.get("name");
                                    symbols.add(new Symbol(type, name));
                                }
                            }

                            return symbols;
                        }
                ));
    }


    private Map<String, List<Symbol>> buildLocals(JmmNode classDecl) {
        return classDecl.getChildren(METHOD_DECL).stream()
                .collect(Collectors.toMap(
                        method -> method.get("name"),
                        method -> method.getChildren(VAR_DECL).stream()
                                .map(varDecl -> new Symbol(
                                        TypeUtils.convertType(varDecl.getChildren(TYPE).get(0)),
                                        varDecl.get("name")))
                                .toList()
                ));
    }

    private List<String> buildMethods(JmmNode classDecl) {
        return classDecl.getChildren(METHOD_DECL).stream()
                .map(method -> method.get("name"))
                .toList();
    }

    private List<Symbol> buildFields(JmmNode classDecl) {
        return classDecl.getChildren(VAR_DECL).stream()
                .map(varDecl -> new Symbol(
                        TypeUtils.convertType(varDecl.getChildren(TYPE).get(0)),
                        varDecl.get("name")))
                .toList();
    }
/*
    private List<String> buildImports(JmmNode root) {
        List<String> importsList = new ArrayList<>();
        for (JmmNode node : root.getChildren(IMPORT_STMT)) {
            List<String> importParts = new ArrayList<>();
            importParts.add(node.get("name"));
            System.out.println("Imports Node: " + node);
            for (JmmNode subNode : node.getChildren(ID)) {
                importParts.add(subNode.get("subname"));
            }
            importsList.add(String.join(".", importParts));
        }
        return importsList;
    }
*/
    private List<String> buildImports(JmmNode root) {
        List<String> importsList = new ArrayList<>();
        for (JmmNode node : root.getChildren(IMPORT_STMT)) {
            if (node.hasAttribute("subname")) {
                importsList.add(node.get("subname"));
            } else {
                // Se não houver subname, usa o name
                importsList.add(node.get("name"));
            }
        }
        return importsList;
    }
}
