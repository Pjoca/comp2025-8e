# Compiler Project

Contains a reference implementation for the compiler project.

# Java-- Compiler - Checkpoint 2

## ✅ Funcionalidades Implementadas

### 1. Geração de OLLIR

A conversão de AST para OLLIR foi implementada no método `toOllir` da classe `JmmOptimizationImpl`, com base no visitor `OllirGeneratorVisitor`. As seguintes construções são corretamente traduzidas para OLLIR:

- ✅ Estrutura básica da classe (incluindo construtor `<init>`)
- ✅ Campos da classe
- ✅ Estrutura de métodos
- ✅ Atribuições (`assignments`)
- ✅ Operações aritméticas (com precedência correta)
- ✅ Chamadas de métodos
- ✅ Condicionais (`if`, `if-else`)
- ✅ Ciclos (`while`)
- ✅ Arrays e varargs
    - Declaração e uso de arrays
    - Acessos e atribuições a arrays
    - Passagem de arrays como parâmetros (incluindo varargs)

---

### 2. Otimizações

As otimizações são aplicadas tanto a nível de AST quanto no OLLIR.

#### 🧠 Otimizações na AST (`optimize(JmmSemanticsResult)`)

- ✅ **Constant Folding**  
  Expressões com constantes literais são avaliadas em tempo de compilação.
    - Exemplo: `a = 10 + 5;` ⇒ `a = 15;`

- ✅ **Constant Propagation**  
  Variáveis com valores constantes são propagadas.
    - Exemplo:
      ```java
      a = 10;
      b = a + 5;  // fica: b = 10 + 5;
      ```

### 3. Alocação de Registos (`--r=<n>`)

Implementada a opção de alocação de registos com base no valor de `<n>`:

- `--r=-1`: usa o número original de variáveis do OLLIR (modo default).
- `--r=0`: minimiza o número de variáveis locais, com base em análise de *lifetime*.
- `--r=n` (com `n >= 1`): tenta usar no máximo `n` variáveis locais.
    - Se não for possível, o compilador aborta e reporta o número mínimo necessário.



