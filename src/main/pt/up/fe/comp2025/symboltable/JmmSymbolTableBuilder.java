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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static pt.up.fe.comp2025.JavammLexer.EXTENDS;
import static pt.up.fe.comp2025.ast.Kind.*;

public class JmmSymbolTableBuilder {

    // In case we want to already check for some semantic errors during symbol table building.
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

        // TODO: After your grammar supports more things inside the program (e.g., imports) you will have to change this
        var classDecl = root.getChildren(CLASS_DECL).get(0); // primeira declaração da classe

        SpecsCheck.checkArgument(Kind.CLASS_DECL.check(classDecl), () -> "Expected a class declaration: " + classDecl);
        String className = classDecl.get("name");

        String superClass = null;

        var extendsNode = classDecl.getChildren().stream()
                .filter(child -> child.getKind().equals(EXTENDS)) // Filtra por EXTENDS
                .findFirst();

        if (extendsNode.isPresent()) {
            superClass = extendsNode.get().get("name");
        }






        var imports = buildImports(root);
        var fields = buildFields(classDecl);
        var methods = buildMethods(classDecl);
        var returnTypes = buildReturnTypes(classDecl);
        var params = buildParams(classDecl);
        var locals = buildLocals(classDecl);

        return new JmmSymbolTable(className, methods, imports, returnTypes, params, locals, superClass, fields);
    }


    private Map<String, Type> buildReturnTypes(JmmNode classDecl) {
        Map<String, Type> map = new HashMap<>();

        for (var method : classDecl.getChildren(METHOD_DECL)) {
            var name = method.get("name");
            var returnTypeNode = method.getChildren("Type").get(0);
            var returnType = TypeUtils.convertType(returnTypeNode);
            map.put(name, returnType);
        }

        return map;
    }


    private Map<String, List<Symbol>> buildParams(JmmNode classDecl) {
        Map<String, List<Symbol>> map = new HashMap<>();

        for (var method : classDecl.getChildren(METHOD_DECL)) {
            var methodName = method.get("name");

            var params = method.getChildren(PARAM).stream()
                    .map(param -> new Symbol(
                            TypeUtils.convertType(param.getChildren("Type").get(0)),
                            param.get("name")))
                    .collect(Collectors.toList());

            map.put(methodName, params);
        }

        return map;
    }



    private Map<String, List<Symbol>> buildLocals(JmmNode classDecl) {
        Map<String, List<Symbol>> map = new HashMap<>();

        for (var method : classDecl.getChildren(METHOD_DECL)) {
            var name = method.get("name");

            var locals = method.getChildren(VAR_DECL).stream()
                    .map(varDecl -> new Symbol(
                            TypeUtils.convertType(varDecl.getChildren("Type").get(0)),  // FIX: Extract actual type
                            varDecl.get("name")))
                    .toList();

            map.put(name, locals);
        }

        return map;
    }

    private List<String> buildMethods(JmmNode classDecl) {
        return classDecl.getChildren(METHOD_DECL).stream()
                .map(method -> method.get("name"))
                .toList();
    }

    private List<Symbol> buildFields(JmmNode classDecl) {
        return classDecl.getChildren(VAR_DECL).stream()
                .map(varDecl -> new Symbol(
                        TypeUtils.convertType(varDecl.getChildren("Type").get(0)),  // FIX: Extract actual type
                        varDecl.get("name")))
                .toList();
    }

    private List<String> buildImports(JmmNode root) {
        return root.getChildren("ImportDecl").stream()
                .map(importDecl -> String.join(".",
                        importDecl.getChildren("ID").stream()
                                .map(id -> id.get("value"))
                                .toList()))
                .toList();
    }

}
