package pt.up.fe.comp2025.optimization;

import pt.up.fe.comp.jmm.ollir.OllirResult;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Registers {

    private final OllirResult ollirResult;
    private final int numRegisters;
    private final Map<String, Integer> registerMap = new HashMap<>();

    public Registers(OllirResult ollirResult, int registers) {
        this.ollirResult = ollirResult;
        this.numRegisters = registers;
    }

    public void assignRegisters() {
        System.out.println("Assigning up to " + numRegisters + " registers...");

        String ollirCode = ollirResult.getOllirCode();

        // Find variables: naive regex for .var:type
        Pattern varPattern = Pattern.compile("\\.(\\w+):");
        Matcher matcher = varPattern.matcher(ollirCode);

        int reg = 0;
        while (matcher.find()) {
            String varName = matcher.group(1);
            if (!registerMap.containsKey(varName)) {
                registerMap.put(varName, reg % numRegisters);
                reg++;
            }
        }

        System.out.println("Register mapping:");
        for (Map.Entry<String, Integer> entry : registerMap.entrySet()) {
            System.out.println("Variable " + entry.getKey() + " -> r" + entry.getValue());
        }
    }
}
