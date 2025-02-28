grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
FLOAT : 'float' ;
PUBLIC : 'public' ;
IF : 'if' ;
ELSE : 'else' ;
WHILE : 'while' ;
RETURN : 'return' ;
IMPORT: 'import' ;
EXTENDS: 'extends' ;

INTEGER : [0-9]+ ;
FLOAT_LITERAL : [0-9]+ '.' [0-9]+ ;
ID : [a-zA-Z_][a-zA-Z_0-9]* ;

WS : [ \t\n\r\f]+ -> skip ;
COMMENT : '//' ~[\r\n]* -> skip ;
MULTI_LINE_COMMENT : '/*' .*? '*/' -> skip;

program
    : importDecl* classDecl EOF
    ;

importDecl
    : IMPORT ID ('.' ID)* ';'
    ;

classDecl
    : CLASS name=ID (EXTENDS ID)?
        '{'
        methodDecl*
        '}'
    ;

varDecl
    : type name=ID ';'
    ;

type
    : name= INT
    | name= FLOAT
    ;

methodDecl locals[boolean isPublic=false]
    : (PUBLIC {$isPublic=true;})?
        type name=ID
        '(' param ')'
        '{' varDecl* stmt* '}'
    ;

param
    : type name=ID
    ;

stmt
    : expr '=' expr ';' #AssignStmt
    | IF '(' expr ')' '{' stmt* '}' (ELSE '{' stmt* '}')? #IfStmt
    | WHILE '(' expr ')' '{' stmt* '}' #WhileStmt
    | RETURN expr ';' #ReturnStmt
    ;

expr
    : expr op= ('*' | '/') expr #BinaryExpr //
    | expr op= ('+' | '-') expr #BinaryExpr //
    | expr op= ('<' | '>' | '==' | '!=') expr #RelationalExpr //
    | expr op= ('&&' | '||') expr #LogicalExpr //
    | '(' expr ')' #ParenExpr //
    | value=INTEGER #IntegerLiteral //
    | value=FLOAT_LITERAL #FloatLiteral //
    | name=ID #VarRefExpr //
    ;
