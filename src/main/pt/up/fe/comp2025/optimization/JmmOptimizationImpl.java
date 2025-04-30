package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.comp.jmm.ollir.JmmOptimization;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp2025.ConfigOptions;

import java.util.Collections;
import java.util.HashMap;

public class JmmOptimizationImpl implements JmmOptimization {

    @Override
    public OllirResult toOllir(JmmSemanticsResult semanticsResult) {

        // Create visitor that will generate the OLLIR code
        var visitor = new OllirGeneratorVisitor(semanticsResult.getSymbolTable());

        // Visit the AST and obtain OLLIR code
        var ollirCode = visitor.visit(semanticsResult.getRootNode());

        //System.out.println("\nOLLIR:\n\n" + ollirCode);

        return new OllirResult(semanticsResult, ollirCode, Collections.emptyList());
    }

    @Override
    public JmmSemanticsResult optimize(JmmSemanticsResult semanticsResult) {
        // Verifica se a flag -o está ativa
        boolean shouldOptimize = semanticsResult.getConfig()
                .getOrDefault(ConfigOptions.getOptimize(), "false")
                .equals("true");

        if (!shouldOptimize) {
            return semanticsResult; // Retorna sem otimizações se -o não estiver presente
        }

        // Apply constant propagation
        ConstantPropagationVisitor propagationVisitor = new ConstantPropagationVisitor(semanticsResult.getSymbolTable());
        propagationVisitor.visit(semanticsResult.getRootNode(), new HashMap<>());

        ConstantFoldingVisitor foldingVisitor = new ConstantFoldingVisitor();
        foldingVisitor.visit(semanticsResult.getRootNode());


        return semanticsResult;
    }


    @Override
    public OllirResult optimize(OllirResult ollirResult) {
        if (ollirResult.getConfig().containsKey("registerAllocation")
                && (Integer.parseInt(ollirResult.getConfig().get("registerAllocation")) >= 0)) {
            int n = Integer.parseInt(ollirResult.getConfig().get("registerAllocation"));
            Registers optimizer = new Registers(ollirResult, n);
            optimizer.assignRegisters();
        }
        return ollirResult;
    }


}
