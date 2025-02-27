grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
FLOAT : 'float' ;
PUBLIC : 'public' ;
RETURN : 'return' ;

INTEGER : [0-9]+;
ID : [a-zA-Z]+;

WS : [ \t\n\r\f]+ -> skip ;
COMMENT : '//' ~[\r\n]* -> skip ;

program
    : classDecl EOF
    ;


classDecl
    : CLASS name=ID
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
    : expr '=' expr ';' #AssignStmt //
    | RETURN expr ';' #ReturnStmt
    ;

expr
    : expr op= ('*' | '/') expr #BinaryExpr //
    | expr op= ('+' | '-') expr #BinaryExpr //
    | value=INTEGER #IntegerLiteral //
    | name=ID #VarRefExpr //
    ;
