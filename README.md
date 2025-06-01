# Compiler Project

## GROUP: 8e

| Name          | Number    | E-Mail            | CONTRIBUTION |
|---------------|-----------|-------------------|-----------|
| Elton Tamele  | 201908676 | up201908676@up.pt | 33%       |
| Pedro Paixão  | 202008467 | up202008467@up.pt | 33%       |
| Tiago Torrado | 202206399 | up202206399@up.pt | 33%       |

# Java-- Compiler - Checkpoint 1

# Compilador Java-- - Implementação do Frontend

## Funcionalidades Implementadas

### 1. Linguagem Java--
- Gramática completa em ANTLR com:
  - Declarações de importação
  - Classes (com campos e métodos)
  - Todos os tipos de declarações e expressões
- Precedência de operadores correta
- Geração de AST com nós nomeados e anotados

### 2. Tabela de Símbolos
- Controlo de classes importadas
- Informação sobre classes e herança
- Campos e métodos declarados
- Parâmetros e tipos de retorno
- Variáveis locais
- Tipos de todos os símbolos

### 3. Análise Semântica
#### Verificação de Tipos e Declarações:
- Verificação de identificadores declarados
- Compatibilidade de tipos em operações
- Uso correto de arrays
- Validação de atribuições
- Expressões condicionais booleanas
- Regras de uso do "this"
- Validação de varargs
- Suporte a inicializadores de arrays

#### Verificação de Métodos:
- Verificação de argumentos em chamadas
- Suporte a métodos com varargs
- Resolução de métodos de herança




# Java-- Compiler - Checkpoint 2

## Funcionalidades Implementadas

### 1. Geração de OLLIR

A conversão de AST para OLLIR foi implementada no método `toOllir` da classe `JmmOptimizationImpl`, com base no visitor `OllirGeneratorVisitor`. As seguintes construções são corretamente traduzidas para OLLIR:

- Estrutura básica da classe (incluindo construtor `<init>`)
- Campos da classe
- Estrutura de métodos
- Atribuições (`assignments`)
- Operações aritméticas (com precedência correta)
- Chamadas de métodos
- Condicionais (`if`, `if-else`)
- Ciclos (`while`)
- Arrays e varargs
    - Declaração e uso de arrays
    - Acessos e atribuições a arrays
    - Passagem de arrays como parâmetros (incluindo varargs)

---

### 2. Otimizações

As otimizações são aplicadas tanto a nível de AST quanto no OLLIR.

#### Otimizações na AST (`optimize(JmmSemanticsResult)`)

- **Constant Folding**  
  Expressões com constantes literais são avaliadas em tempo de compilação.
    - Exemplo: `a = 10 + 5;` ⇒ `a = 15;`

- **Constant Propagation**  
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


# Java-- Compiler - Checkpoint 3
## Checkpoint 3: Geração de Código Jasmin

### Objetivo

Traduzir a representação intermediária OLLIR para **Jasmin**, um formato de montagem que pode ser transformado em bytecode Java e executado pela JVM. Este é o **backend** final do compilador, que torna possível executar programas escritos em Java--.

---

### Arquitetura

- **Classe principal**: `JasminBackendImpl`
- **Interface**: `JasminBackend`
  - Método principal: `JasminResult toJasmin(OllirResult ollirResult)`
- **Saída**: Código Jasmin formatado em `String`, que pode ser:
  - Compilado com `.compile()`
  - Executado com `.run()` diretamente via JasminResult

---

### Funcionalidades Implementadas

- Geração do código Jasmin a partir do OLLIR
- Conversão correta de tipos para _descriptors_ da JVM
- Geração de:
  - Estrutura de classes e construtores
  - Campos e métodos
  - Atribuições e operações aritméticas
  - Invocações de métodos
  - Condicionais (`if`, `if-else`)
  - Ciclos (`while`)
  - Manipulação de arrays (declaração, acesso, atribuição, passagem como parâmetro)
- Cálculo correto de:
  - `.limit locals`
  - `.limit stack`
- Uso de instruções de **baixo custo**:
  - `iload_x`, `istore_x`, `aload_x`, `astore_x`
  - `iconst_0`, `bipush`, `sipush`, `ldc`
  - `iinc` para incrementos simples
  - Instruções como `iflt`, `ifne`, `ifeq`, etc.

---


