package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.ReportType;
import pt.up.fe.comp.jmm.report.Stage;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class Registers {
    private final OllirResult originalResult;
    private final int registerLimit;

    public Registers(OllirResult originalResult, int registerLimit) {
        this.originalResult = originalResult;
        this.registerLimit = registerLimit;
    }

    public OllirResult optimize() {
        if (registerLimit == -1) {
            return originalResult;
        }

        Map<String, String> registerMapping = computeRegisterMapping(originalResult, registerLimit);
        String optimizedCode = originalResult.getOllirCode();
        OllirResult optimizedResult = new OllirResult(optimizedCode, originalResult.getConfig());

        try {
            var ollirClass = optimizedResult.getOllirClass();

            for (var method : ollirClass.getMethods()) {
                var variableTable = method.getVarTable();
                System.out.println("VarTable: " + variableTable);
                Map<Integer, List<String>> registerUsage = new HashMap<>();

                for (var entry : registerMapping.entrySet()) {
                    String varName = entry.getKey();
                    String regAssignment = entry.getValue();

                    String baseVar = varName.contains(".") ?
                            varName.substring(0, varName.indexOf('.')) : varName;

                    if (variableTable.containsKey(baseVar)) {
                        if (regAssignment.startsWith("r")) {
                            int regNum = Integer.parseInt(
                                    regAssignment.substring(1, regAssignment.indexOf('.')));

                            variableTable.get(baseVar).setVirtualReg(regNum);
                            registerUsage.computeIfAbsent(regNum, k -> new ArrayList<>())
                                    .add(baseVar);
                        }
                    }
                }

                int spillReg = findAvailableRegister(registerUsage);

                for (var varEntry : variableTable.entrySet()) {
                    var descriptor = varEntry.getValue();
                    if (descriptor.getVirtualReg() == -1) {
                        descriptor.setVirtualReg(spillReg);
                        registerUsage.computeIfAbsent(spillReg, k -> new ArrayList<>())
                                .add(varEntry.getKey());
                    }
                }
            }

            return optimizedResult;
        } catch (Exception e) {
            originalResult.getReports().add(new Report(
                    ReportType.ERROR, Stage.OPTIMIZATION,
                    -1, -1,
                    "Register optimization failed: " + e.getMessage()
            ));
            return originalResult;
        }
    }

    private int findAvailableRegister(Map<Integer, List<String>> registerUsage) {
        int reg = 1;
        while (registerUsage.containsKey(reg)) {
            reg++;
        }
        return reg;
    }

    private static class InstructionData {
        final int id;
        final String code;
        final Set<String> definedVars = new HashSet<>();
        final Set<String> usedVars = new HashSet<>();
        Set<String> liveIn = new HashSet<>();
        Set<String> liveOut = new HashSet<>();
        final List<Integer> nextInstructions = new ArrayList<>();
        final List<Integer> prevInstructions = new ArrayList<>();

        InstructionData(int id, String code) {
            this.id = id;
            this.code = code.trim();
        }
    }

    private static final Pattern VAR_PATTERN = Pattern.compile("([a-zA-Z0-9_]+(?:\\.[a-zA-Z0-9_]+)*)");
    private static final Pattern ASSIGNMENT_PATTERN = Pattern.compile("^([^\\s:]+)\\s*:=\\..*");
    private static final Pattern METHOD_CALL_PATTERN = Pattern.compile("invoke\\w+\\(([^,)]+)(?:,.*)?\\)");
    private static final Pattern JUMP_PATTERN = Pattern.compile("goto\\s+(\\w+);");
    private static final Pattern CONDITIONAL_JUMP_PATTERN = Pattern.compile("if\\s*\\((.*)\\)\\s*goto\\s+(\\w+);");
    private static final Pattern LABEL_DEF_PATTERN = Pattern.compile("^(\\w+):");
    private static final Pattern RETURN_VALUE_PATTERN = Pattern.compile("ret\\.\\w+\\s+(.*);");

    public static Map<String, String> computeRegisterMapping(OllirResult result, int maxRegisters) {
        performLivenessAnalysis(result);
        Map<String, Set<String>> interferenceMap = createInterferenceGraph(result.getOllirCode());
        return assignRegisters(interferenceMap, maxRegisters);
    }

    private static Map<String, Set<String>> createInterferenceGraph(String ollirCode) {
        Map<String, Set<String>> graph = new HashMap<>();
        Map<String, List<InstructionData>> methodData = extractMethodInstructions(ollirCode);

        for (var methodEntry : methodData.entrySet()) {
            List<InstructionData> instructions = methodEntry.getValue();
            Set<String> allVariables = collectAllVariables(instructions);

            for (String var : allVariables) {
                graph.putIfAbsent(var, new HashSet<>());
            }

            for (InstructionData instr : instructions) {
                for (String definedVar : instr.definedVars) {
                    for (String liveVar : instr.liveOut) {
                        if (!definedVar.equals(liveVar)) {
                            addInterference(graph, definedVar, liveVar);
                        }
                    }
                }
            }
        }

        return graph;
    }

    private static Set<String> collectAllVariables(List<InstructionData> instructions) {
        Set<String> vars = new HashSet<>();
        for (InstructionData instr : instructions) {
            vars.addAll(instr.usedVars);
            vars.addAll(instr.definedVars);
        }
        return vars;
    }

    private static void addInterference(Map<String, Set<String>> graph, String var1, String var2) {
        graph.computeIfAbsent(var1, k -> new HashSet<>()).add(var2);
        graph.computeIfAbsent(var2, k -> new HashSet<>()).add(var1);
    }

    private static Map<String, List<InstructionData>> extractMethodInstructions(String ollirCode) {
        Map<String, List<InstructionData>> methodMap = new HashMap<>();
        String[] methodSections = ollirCode.split("\\.method");

        for (int i = 1; i < methodSections.length; i++) {
            String methodSection = methodSections[i];
            Matcher methodMatcher = Pattern.compile("\\s*(public\\s+)?([\\w<>]+)\\s+(\\w+)\\s*\\(")
                    .matcher(methodSection);

            if (!methodMatcher.find()) continue;
            String methodName = methodMatcher.group(3);

            int start = methodSection.indexOf('{');
            int end = methodSection.lastIndexOf('}');
            if (start == -1 || end <= start) continue;

            String methodBody = methodSection.substring(start + 1, end).trim();
            List<String> codeLines = Arrays.stream(methodBody.split("\n"))
                    .map(String::trim)
                    .filter(line -> !line.isEmpty())
                    .collect(Collectors.toList());

            List<InstructionData> instructions = new ArrayList<>();
            Map<String, Integer> labelMap = new HashMap<>();
            int idCounter = 0;

            for (String line : codeLines) {
                Matcher labelMatcher = LABEL_DEF_PATTERN.matcher(line);
                if (labelMatcher.find()) {
                    labelMap.put(labelMatcher.group(1), idCounter);
                    line = line.substring(labelMatcher.end()).trim();
                    if (line.isEmpty()) continue;
                }

                instructions.add(new InstructionData(idCounter++, line));
            }

            if (!instructions.isEmpty()) {
                computeDefUseSets(instructions);
                buildControlFlowGraph(instructions, labelMap);
                computeLiveRanges(instructions);
                methodMap.put(methodName, instructions);
            }
        }

        return methodMap;
    }

    private static Map<String, String> assignRegisters(Map<String, Set<String>> interferenceGraph, int maxRegs) {
        Map<String, String> allocation = new HashMap<>();
        List<String> variables = interferenceGraph.keySet().stream()
                .filter(var -> var.contains(".") && !var.startsWith("."))
                .sorted((v1, v2) ->
                        Integer.compare(
                                interferenceGraph.getOrDefault(v2, Collections.emptySet()).size(),
                                interferenceGraph.getOrDefault(v1, Collections.emptySet()).size()
                        ))
                .collect(Collectors.toList());

        if (variables.contains("ret.i32")) {
            allocation.put("ret.i32", "r1.i32");
            variables.remove("ret.i32");
        } else if (variables.contains("ret.V")) {
            allocation.put("ret.V", "r1");
            variables.remove("ret.V");
        }

        for (String var : variables) {
            String type = var.substring(var.indexOf('.'));
            Set<Integer> blockedRegs = new HashSet<>();

            for (String neighbor : interferenceGraph.getOrDefault(var, Collections.emptySet())) {
                String reg = allocation.get(neighbor);
                if (reg != null && reg.startsWith("r")) {
                    int regNum = Integer.parseInt(
                            reg.substring(1, reg.indexOf('.') > 0 ? reg.indexOf('.') : reg.length()));
                    blockedRegs.add(regNum);
                }
            }

            int regNum = 1;
            while (blockedRegs.contains(regNum) && regNum <= maxRegs) {
                regNum++;
            }

            if (regNum <= maxRegs) {
                allocation.put(var, "r" + regNum + type);
            }
        }

        List<String> remainingVars = variables.stream()
                .filter(v -> !allocation.containsKey(v))
                .collect(Collectors.toList());

        for (String var : remainingVars) {
            String type = var.substring(var.indexOf('.'));
            Set<Integer> conflictingRegs = new HashSet<>();

            for (String neighbor : interferenceGraph.getOrDefault(var, Collections.emptySet())) {
                String reg = allocation.get(neighbor);
                if (reg != null && reg.startsWith("r")) {
                    int regNum = Integer.parseInt(
                            reg.substring(1, reg.indexOf('.') > 0 ? reg.indexOf('.') : reg.length()));
                    conflictingRegs.add(regNum);
                }
            }

            int regNum = maxRegs + 1;
            while (conflictingRegs.contains(regNum)) {
                regNum++;
            }

            allocation.put(var, "r" + regNum + type);
        }

        return allocation;
    }

    public static void performLivenessAnalysis(OllirResult result) {
        String[] methods = result.getOllirCode().split("\\.method");
        for (int i = 1; i < methods.length; i++) {
            analyzeMethodCode(".method" + methods[i]);
        }
    }

    private static void analyzeMethodCode(String methodCode) {
        Matcher headerMatcher = Pattern.compile("\\.method\\s+(public\\s+)?(\\w+)\\((.*?)\\)(.*?)\\{")
                .matcher(methodCode);
        if (!headerMatcher.find()) return;

        String methodName = headerMatcher.group(2);
        int bodyStart = methodCode.indexOf('{') + 1;
        int bodyEnd = methodCode.lastIndexOf('}');

        if (bodyStart <= 0 || bodyEnd < bodyStart) return;

        String methodBody = methodCode.substring(bodyStart, bodyEnd).trim();
        String[] lines = methodBody.split("\n");

        List<InstructionData> instructions = new ArrayList<>();
        Map<String, Integer> labelMap = new HashMap<>();
        int idCounter = 0;

        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;

            Matcher labelMatcher = LABEL_DEF_PATTERN.matcher(line);
            if (labelMatcher.find()) {
                labelMap.put(labelMatcher.group(1), idCounter);
                line = line.substring(labelMatcher.end()).trim();
                if (line.isEmpty()) continue;
            }

            instructions.add(new InstructionData(idCounter++, line));
        }

        if (instructions.isEmpty()) return;

        computeDefUseSets(instructions);
        buildControlFlowGraph(instructions, labelMap);
        computeLiveRanges(instructions);
    }

    private static void computeDefUseSets(List<InstructionData> instructions) {
        for (InstructionData instr : instructions) {
            String code = instr.code;

            Matcher assignMatcher = ASSIGNMENT_PATTERN.matcher(code);
            if (assignMatcher.find()) {
                String targetVar = assignMatcher.group(1);
                if (!targetVar.contains("(")) {
                    instr.definedVars.add(targetVar);
                }
            }

            List<String> potentialUses = new ArrayList<>();
            Matcher varMatcher = VAR_PATTERN.matcher(code);
            while (varMatcher.find()) {
                potentialUses.add(varMatcher.group(1));
            }

            if (!instr.definedVars.isEmpty()) {
                potentialUses.remove(instr.definedVars.iterator().next());
            }

            potentialUses.removeIf(v -> v.matches("\\d+(\\.\\w+)?|true|false|this"));

            Matcher callMatcher = METHOD_CALL_PATTERN.matcher(code);
            if (callMatcher.find()) {
                String target = callMatcher.group(1);
                if (!target.matches("\\d+(\\.\\w+)?|true|false")) {
                    instr.usedVars.add(target);
                }
            }

            Matcher ifMatcher = CONDITIONAL_JUMP_PATTERN.matcher(code);
            if (ifMatcher.find()) {
                String condition = ifMatcher.group(1);
                Matcher condVarMatcher = VAR_PATTERN.matcher(condition);
                while (condVarMatcher.find()) {
                    String v = condVarMatcher.group(1);
                    if (!v.matches("\\d+(\\.\\w+)?|true|false|this")) {
                        instr.usedVars.add(v);
                    }
                }
            }

            Matcher returnMatcher = RETURN_VALUE_PATTERN.matcher(code);
            if (returnMatcher.find()) {
                String returnVal = returnMatcher.group(1);
                if (!returnVal.isEmpty() && !returnVal.matches("\\d+(\\.\\w+)?|true|false")) {
                    instr.usedVars.add(returnVal);
                }
            }

            for (String v : potentialUses) {
                if (!v.isEmpty() && !instr.definedVars.contains(v)) {
                    instr.usedVars.add(v);
                }
            }
        }
    }

    private static void buildControlFlowGraph(List<InstructionData> instructions, Map<String, Integer> labelMap) {
        int count = instructions.size();
        for (int i = 0; i < count; i++) {
            InstructionData current = instructions.get(i);
            String code = current.code;
            boolean terminates = false;

            Matcher gotoMatcher = JUMP_PATTERN.matcher(code);
            Matcher ifMatcher = CONDITIONAL_JUMP_PATTERN.matcher(code);
            Matcher returnMatcher = RETURN_VALUE_PATTERN.matcher(code);

            if (gotoMatcher.find()) {
                String label = gotoMatcher.group(1);
                if (labelMap.containsKey(label)) {
                    int target = labelMap.get(label);
                    current.nextInstructions.add(target);
                    instructions.get(target).prevInstructions.add(current.id);
                }
                terminates = true;
            } else if (ifMatcher.find()) {
                if (i + 1 < count) {
                    current.nextInstructions.add(i + 1);
                    instructions.get(i + 1).prevInstructions.add(current.id);
                }
                String label = ifMatcher.group(2);
                if (labelMap.containsKey(label)) {
                    int target = labelMap.get(label);
                    current.nextInstructions.add(target);
                    instructions.get(target).prevInstructions.add(current.id);
                }
            } else if (returnMatcher.find() || code.startsWith("ret.")) {
                terminates = true;
            }

            if (!terminates && i + 1 < count) {
                if (!current.nextInstructions.contains(i + 1)) {
                    current.nextInstructions.add(i + 1);
                    instructions.get(i + 1).prevInstructions.add(current.id);
                }
            }
        }
    }

    private static void computeLiveRanges(List<InstructionData> instructions) {
        boolean changed;
        int iterations = 0;
        int maxIterations = 10;

        do {
            changed = false;
            iterations++;

            for (int i = instructions.size() - 1; i >= 0; i--) {
                InstructionData current = instructions.get(i);

                Set<String> newOut = new HashSet<>();
                for (int nextId : current.nextInstructions) {
                    if (nextId < instructions.size()) {
                        newOut.addAll(instructions.get(nextId).liveIn);
                    }
                }

                if (!current.liveOut.equals(newOut)) {
                    current.liveOut = new HashSet<>(newOut);
                    changed = true;
                }

                Set<String> newIn = new HashSet<>(current.usedVars);
                Set<String> outMinusDef = new HashSet<>(current.liveOut);
                outMinusDef.removeAll(current.definedVars);
                newIn.addAll(outMinusDef);

                if (!current.liveIn.equals(newIn)) {
                    current.liveIn = new HashSet<>(newIn);
                    changed = true;
                }
            }
        } while (changed && iterations < maxIterations);
    }
}