grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
FLOAT : 'float' ;
BOOLEAN : 'boolean' ;
STRING : 'String' ;
PUBLIC : 'public' ;
IF : 'if' ;
ELSE : 'else' ;
WHILE : 'while' ;
RETURN : 'return' ;
IMPORT: 'import' ;
EXTENDS: 'extends' ;
STATIC : 'static' ;
VOID : 'void' ;
MAIN : 'main' ;
LENGTH : 'length' ;
NEW : 'new' ;
TRUE : 'true' ;
FALSE : 'false' ;
THIS : 'this' ;

INTEGER : [0-9]+ ;
FLOAT_LITERAL : [0-9]+ '.' [0-9]+ ;
ID : [a-zA-Z_][a-zA-Z_0-9]* ;

WS : [ \t\n\r\f]+ -> skip ;
COMMENT : '//' ~[\r\n]* -> skip ;
MULTI_LINE_COMMENT : '/*' .*? '*/' -> skip;

program
    : EOF
    | importDecl* classDecl EOF
    ;

importDecl
    : IMPORT ID ('.' ID)* ';'
    ;

classDecl
    : CLASS name=ID (EXTENDS ID)?
        '{'
        varDecl*
        methodDecl*
        '}'
    ;

varDecl
    : type name=ID ';'
    ;

type
    : name= INT '[' ']'    # arrayType
    | name= INT '...'      # varargsType
    | name= BOOLEAN        # booleanType
    | name= INT            # intType
    | name= FLOAT          # floatType
    | name= ID             # classType
    ;

methodDecl locals[boolean isPublic=false]
    : (PUBLIC {$isPublic=true;})?
        type name=ID
        '(' param? ')'
        '{' varDecl* stmt* '}'
    | (PUBLIC {$isPublic=true;})?
        type name=ID
        '(' args? ')'
        '{' varDecl* stmt* '}'
    // Isto falha mais tests
    /*| (PUBLIC {$isPublic=true;})?
        STATIC VOID MAIN '(' STRING '[' ']' ID ')'
        '{' varDecl* stmt* '}'*/
    ;

args
    : param (',' param)*
    ;

param
    : type name=ID
    ;

stmt
    : '{' ( stmt )* '}' #InStmt
    | IF '(' expr ')' '{' stmt* '}' (ELSE '{' stmt* '}')? #IfStmt
    | WHILE '(' expr ')' '{' stmt* '}' #WhileStmt
    | RETURN expr ';' #ReturnStmt
    | expr ';' #ExprStmt
    | expr '=' expr ';' #AssignStmt
    | ID '[' expr ']' '=' expr ';' #ArrayAssignStmt
    ;

expr
    : op='!' expr #UnaryExpr
    | expr op= ('*' | '/') expr #BinaryExpr
    | expr op= ('+' | '-') expr #BinaryExpr
    | expr op= ('<' | '>' | '<=' | '>=' | '==' | '!=') expr #RelationalExpr
    | expr op= ('&&' | '||') expr #LogicalExpr
    | expr '[' expr ']' #ArrayAccessExpr
    | expr '.' LENGTH #ArrayLengthExpr
    | expr '.' methodName=ID '(' ( expr ( ',' expr )* )? ')' #MethodCallExpr
    | NEW INT '[' expr ']' #NewArrayExpr
    | NEW className=ID '(' ')' #NewObjectExpr
    | '(' expr ')' #ParenExpr
    | '[' ( expr ( ',' expr )* )? ']' #ArrayInitExpr
    | value=INTEGER #IntegerLiteral
    | value=FLOAT_LITERAL #FloatLiteral
    | value=TRUE #BooleanLiteral
    | value=FALSE #BooleanLiteral
    | name=ID #VarRefExpr
    | THIS #ThisExpr
    ;

