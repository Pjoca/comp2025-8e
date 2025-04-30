package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ollir.OllirResult;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class Registers {

    private final OllirResult ollirResult;
    private final int n;
    private final Map<String, String> varToRegMap = new HashMap<>();
    private int nextRegister = 0;

    public Registers(OllirResult ollirResult, int n) {
        this.ollirResult = ollirResult;
        this.n = n;
    }

    public void assignRegisters() {
        System.out.println("Attempting to assign up to " + n + " registers...");

        String ollirCode = ollirResult.getOllirCode();
        Map<String, Map<String, Set<Integer>>> methodLiveness = new HashMap<>();
        Map<String, List<String>> methodInstructions = new HashMap<>();
        Map<String, Set<String>> methodLocals = new HashMap<>();

        // Split OLLIR code into methods
        Pattern methodPattern = Pattern.compile("(.+?)\\((.*?)\\) (.+?) \\{\\s*(.*)\\s*\\}");
        Matcher methodMatcher = methodPattern.matcher(ollirCode);

        while (methodMatcher.find()) {
            String methodSignature = methodMatcher.group(1).trim();
            String methodName = methodSignature.split("\\(")[0].split("\\s+")[2];
            String paramsStr = methodMatcher.group(2).trim();
            String methodBody = methodMatcher.group(4);

            List<String> instructions = Arrays.stream(methodBody.split(";\\s*"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            methodInstructions.put(methodName, instructions);

            Set<String> locals = new HashSet<>();

            // Debugging parameter extraction for soManyRegisters
            if (methodName.equals("soManyRegisters")) {
                System.out.println("\n--- Debugging soManyRegisters ---");
                System.out.println("Method Signature: " + methodSignature);
                System.out.println("Parameters String: " + paramsStr);
                if (!paramsStr.isEmpty()) {
                    Arrays.stream(paramsStr.split(","))
                            .map(String::trim)
                            .forEach(param -> {
                                String baseName = param.split("\\.")[0];
                                System.out.println("Extracted Parameter: " + baseName);
                                locals.add(baseName);
                            });
                }
                System.out.println("Locals after parameters: " + locals);
                System.out.println("Instructions:");
                instructions.forEach(System.out::println);
                Set<String> definedInBody = new HashSet<>();
                for (String instruction : instructions) {
                    Set<String> defsInInstruction = defs(instruction);
                    System.out.println("Defs in '" + instruction + "': " + defsInInstruction);
                    definedInBody.addAll(defsInInstruction);
                }
                locals.addAll(definedInBody);
                System.out.println("Final extracted locals for soManyRegisters: " + locals);
                System.out.println("--- End Debugging ---");
            } else {
                // Standard extraction for other methods
                if (!paramsStr.isEmpty()) {
                    Arrays.stream(paramsStr.split(","))
                            .map(String::trim)
                            .forEach(param -> locals.add(param.split("\\.")[0]));
                }
                for (String instruction : instructions) {
                    locals.addAll(defs(instruction));
                }
            }
            methodLocals.put(methodName, locals);
            methodLiveness.put(methodName, computeLiveness(instructions, locals));
        }

        for (Map.Entry<String, List<String>> entry : methodInstructions.entrySet()) {
            String methodName = entry.getKey();
            List<String> instructions = entry.getValue();
            Map<String, Set<Integer>> liveness = methodLiveness.get(methodName);
            Set<String> locals = methodLocals.get(methodName);

            System.out.println("Locals in " + methodName + " (before graph): " + locals);

            Map<String, Integer> varColors = colorGraph(buildInterferenceGraph(liveness, locals), n);

            if (varColors != null) {
                System.out.println("Register assignment for method " + methodName + ":");
                Map<String, String> methodVarToRegMap = new HashMap<>();
                for (Map.Entry<String, Integer> colorEntry : varColors.entrySet()) {
                    String varName = colorEntry.getKey();
                    String registerName = "r" + colorEntry.getValue();
                    System.out.println("Variable " + varName + " -> " + registerName);
                    methodVarToRegMap.put(varName, registerName);
                }
                System.out.println("\nOriginal OLLIR for " + methodName + ":\n" + String.join(";\n", instructions) + ";\n");
                // String modifiedOllir = applyRegisterAssignment(instructions, methodVarToRegMap);
                // System.out.println("\nModified OLLIR for " + methodName + ":\n" + modifiedOllir + "\n");
            } else {
                System.err.println("Could not assign registers for method " + methodName + " with " + n + " registers.");
            }
        }
    }

    private Map<String, Set<Integer>> computeLiveness(List<String> instructions, Set<String> locals) {
        Map<Integer, Set<String>> liveOut = new HashMap<>();
        for (int i = 0; i < instructions.size(); i++) {
            liveOut.put(i, new HashSet<>());
        }

        boolean changed;
        do {
            changed = false;
            for (int i = instructions.size() - 1; i >= 0; i--) {
                String instruction = instructions.get(i);
                Set<String> liveAfter = new HashSet<>();

                if (i < instructions.size() - 1) {
                    liveAfter.addAll(liveOut.get(i + 1));
                }

                Set<String> newLive = new HashSet<>(liveAfter);
                newLive.removeAll(defs(instruction));
                newLive.addAll(uses(instruction));

                if (!liveOut.get(i).equals(newLive)) {
                    liveOut.put(i, newLive);
                    changed = true;
                }
            }
        } while (changed);

        Map<String, Set<Integer>> liveness = new HashMap<>();
        for (String local : locals) {
            liveness.put(local, new HashSet<>());
            for (int i = 0; i < instructions.size(); i++) {
                if (liveOut.get(i).contains(local) || defs(instructions.get(i)).contains(local) || uses(instructions.get(i)).contains(local)) {
                    liveness.get(local).add(i);
                }
            }
        }
        return liveness;
    }

    private Set<String> defs(String instruction) {
        Set<String> defs = new HashSet<>();
        Pattern assignmentPattern = Pattern.compile("(.+?) := .+");
        Matcher assignmentMatcher = assignmentPattern.matcher(instruction);
        if (assignmentMatcher.matches()) {
            defs.add(assignmentMatcher.group(1).split(" ")[0]); // Get the variable name before the type
        }
        return defs;
    }

    private Set<String> uses(String instruction) {
        Set<String> uses = new HashSet<>();
        Pattern usePattern = Pattern.compile("\\b([a-zA-Z_][a-zA-Z0-9_]*)\\.[a-zA-Z]+\\b");
        Matcher useMatcher = usePattern.matcher(instruction);
        while (useMatcher.find()) {
            uses.add(useMatcher.group(1));
        }

        Pattern simpleVarPattern = Pattern.compile("\\b([a-zA-Z_][a-zA-Z0-9_]*)::[a-zA-Z]+\\b");
        Matcher simpleVarMatcher = simpleVarPattern.matcher(instruction);
        while (simpleVarMatcher.find()) {
            uses.add(simpleVarMatcher.group(1));
        }

        Pattern callArgPattern = Pattern.compile("(.+?)\\(.+?\\)");
        Matcher callArgMatcher = callArgPattern.matcher(instruction);
        if (callArgMatcher.matches()) {
            String argsPart = instruction.substring(instruction.indexOf('(') + 1, instruction.lastIndexOf(')'));
            Arrays.stream(argsPart.split(","))
                    .map(String::trim)
                    .forEach(arg -> {
                        String[] parts = arg.split("::");
                        if (parts.length == 2 && parts[0].matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                            uses.add(parts[0]);
                        }
                    });
        }

        Pattern binaryOpPattern = Pattern.compile("(.+) := (.+) [+\\-*/%<&>|] (.+)");
        Matcher binaryOpMatcher = binaryOpPattern.matcher(instruction);
        if (binaryOpMatcher.matches()) {
            String[] operands = {binaryOpMatcher.group(2).split("::")[0].trim(), binaryOpMatcher.group(3).split("::")[0].trim()};
            for (String operand : operands) {
                if (operand.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                    uses.add(operand);
                }
            }
        }

        Pattern unaryOpPattern = Pattern.compile("(.+) := (!|-) (.+)");
        Matcher unaryOpMatcher = unaryOpPattern.matcher(instruction);
        if (unaryOpMatcher.matches()) {
            String operand = unaryOpMatcher.group(3).split("::")[0].trim();
            if (operand.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                uses.add(operand);
            }
        }

        Pattern loadStorePattern = Pattern.compile("(.+) := (.+)\\[(.+)\\]|(.+)\\[(.+)\\] := (.+)");
        Matcher loadStoreMatcher = loadStorePattern.matcher(instruction);
        if (loadStoreMatcher.matches()) {
            if (loadStoreMatcher.group(2) != null && loadStoreMatcher.group(3) != null) { // Load
                String array = loadStoreMatcher.group(2).split("::")[0].trim();
                String index = loadStoreMatcher.group(3).split("::")[0].trim();
                if (array.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(array);
                if (index.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(index);
            } else if (loadStoreMatcher.group(4) != null && loadStoreMatcher.group(5) != null && loadStoreMatcher.group(6) != null) { // Store
                String array = loadStoreMatcher.group(4).split("::")[0].trim();
                String index = loadStoreMatcher.group(5).split("::")[0].trim();
                String value = loadStoreMatcher.group(6).split("::")[0].trim();
                if (array.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(array);
                if (index.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(index);
                if (value.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(value);
            }
        }

        Pattern returnPattern = Pattern.compile("return (.+)");
        Matcher returnMatcher = returnPattern.matcher(instruction);
        if (returnMatcher.matches()) {
            String value = returnMatcher.group(1).split("::")[0].trim();
            if (value.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(value);
        }

        Pattern putFieldPattern = Pattern.compile("putfield\\((.+?), (.+?), (.+?)\\)");
        Matcher putFieldMatcher = putFieldPattern.matcher(instruction);
        if (putFieldMatcher.matches()) {
            String obj = putFieldMatcher.group(1).split("::")[0].trim();
            String field = putFieldMatcher.group(2).split("::")[0].trim();
            String value = putFieldMatcher.group(3).split("::")[0].trim();
            if (obj.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(obj);
            if (value.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(value);
        }

        Pattern getFieldPattern = Pattern.compile("(.+) := getfield\\((.+?), (.+?)\\)");
        Matcher getFieldMatcher = getFieldPattern.matcher(instruction);
        if (getFieldMatcher.matches()) {
            String obj = getFieldMatcher.group(2).split("::")[0].trim();
            String field = getFieldMatcher.group(3).split("::")[0].trim();
            if (obj.matches("[a-zA-Z_][a-zA-Z0-9_]*")) uses.add(obj);
        }

        return uses;
    }

    private Map<String, Set<String>> buildInterferenceGraph(Map<String, Set<Integer>> liveness, Set<String> locals) {
        Map<String, Set<String>> interferenceGraph = new HashMap<>();
        List<String> localList = new ArrayList<>(locals);

        for (int i = 0; i < localList.size(); i++) {
            String var1 = localList.get(i);
            interferenceGraph.put(var1, new HashSet<>());
            for (int j = i + 1; j < localList.size(); j++) {
                String var2 = localList.get(j);
                Set<Integer> liveRange1 = liveness.get(var1);
                Set<Integer> liveRange2 = liveness.get(var2);
                if (liveRange1 != null && liveRange2 != null && !Collections.disjoint(liveRange1, liveRange2)) {
                    interferenceGraph.get(var1).add(var2);
                    interferenceGraph.get(var2).add(var1);
                }
            }
        }
        return interferenceGraph;
    }

    private Map<String, Integer> colorGraph(Map<String, Set<String>> adjList, int numColors) {
        Map<String, Integer> coloring = new HashMap<>();
        List<String> nodes = new ArrayList<>(adjList.keySet());

        // Simple greedy graph coloring
        for (String node : nodes) {
            Set<Integer> usedColors = new HashSet<>();
            for (String neighbor : adjList.get(node)) {
                if (coloring.containsKey(neighbor)) {
                    usedColors.add(coloring.get(neighbor));
                }
            }

            for (int color = 0; color < numColors; color++) {
                if (!usedColors.contains(color)) {
                    coloring.put(node, color);
                    break;
                }
            }
            if (!coloring.containsKey(node)) {
                return null; // Graph cannot be colored with numColors
            }
        }
        return coloring;
    }

    // Placeholder for OLLIR modification
    private String applyRegisterAssignment(List<String> instructions, Map<String, String> varToRegMap) {
        StringBuilder modifiedOllir = new StringBuilder();
        for (String instruction : instructions) {
            String modifiedInstruction = instruction;
            for (Map.Entry<String, String> entry : varToRegMap.entrySet()) {
                String variable = entry.getKey();
                String register = entry.getValue();
                modifiedInstruction = modifiedInstruction.replaceAll("\\b" + Pattern.quote(variable) + "\\b", register);
            }
            modifiedOllir.append(modifiedInstruction).append(";\n");
        }
        return modifiedOllir.toString().trim();
    }
}