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
LENGTH : 'length' ;
NEW : 'new' ;
TRUE : 'true' ;
FALSE : 'false' ;
THIS : 'this' ;
NULL : 'null';

INTEGER : [0-9]+ ;
FLOAT_LITERAL : [0-9]+ '.' [0-9]+ ;
STRING_LITERAL : '"' ( ~["\\] | ESC )* '"';

fragment ESC : '\\' [btnr"\\];
ID : [$a-zA-Z_][$a-zA-Z_0-9]* ;

WS : [ \t\n\r\f]+ -> skip ;
COMMENT : '//' ~[\r\n]* -> skip ;
MULTI_LINE_COMMENT : '/*' .*? '*/' -> skip;

program
    : importDecl* classDecl EOF
    ;

importDecl
    : IMPORT name=ID ('.' subname=ID)* ';'    #ImportStmt
    ;

classDecl
    : CLASS name=ID (EXTENDS extended=ID)?
        '{'
        varDecl*
        methodDecl*
        '}'
    ;

varDecl
    : type name=ID ('=' expr) ';' #VarInitStmt
    | type name=ID ';' #VarDeclStmt
    ;



arrayInit
    : '[' INTEGER (',' INTEGER)* ']' #IntArrayInitExpr
    | '[' BOOLEAN (',' BOOLEAN)* ']' #BoolArrayInitExpr
    | '[' FLOAT_LITERAL (',' FLOAT_LITERAL)* ']' #FloatArrayInitExpr
    | '[' STRING (',' STRING)* ']' #StringArrayInitExpr
    ;

type
    : name= (BOOLEAN | INT | FLOAT | STRING) '[' ']'    # arrayType
    | name= BOOLEAN        # booleanType
    | name= INT            # intType
    | name= FLOAT          # floatType
    | name= STRING         # stringType
    | name= ID             # classType
    | name= VOID           # voidType
    ;

methodDecl locals[boolean isPublic=false, boolean isStatic=false]
    : (PUBLIC {$isPublic=true;})? (STATIC {$isStatic=true;}) type name='main' '(' param ')'
      '{' varDecl* stmt* '}'
    | (PUBLIC {$isPublic=true;})?
      (STATIC {$isStatic=true;})?
        type name=ID
        '(' paramList? ')'
        '{' varDecl* stmt* '}'
    ;

paramList
    : param (',' param)* (',' varArgsParam)?
    | varArgsParam
    ;

param
    : type name=ID
    ;

varArgsParam
    : type '...' name=ID
    ;

stmt
    : '{' ( stmt )* '}' #InStmt
    | IF '(' expr ')' stmt  ( ELSE stmt )? #IfStmt
    | WHILE '(' expr ')' stmt #WhileStmt
    | RETURN expr ';' #ReturnStmt
    | expr ';' #ExprStmt
    | expr '=' expr ';' #AssignStmt
    | ID '[' expr ']' '=' expr ';' #ArrayAssignStmt
    ;

expr
    : '(' expr ')' #ParenExpr
    | expr '[' expr ']' #ArrayAccessExpr
    | op='!' expr #UnaryExpr
    | expr '.' LENGTH #LengthExpr
    | expr '.' methodName=ID '(' ( expr ( ',' expr )* )? ')' #MethodCallExpr
    | THIS #ThisExpr
    | '(' 'int' ')' expr #TypeCasting
    | expr op= ('*' | '/') expr #BinaryExpr
    | expr op= ('+' | '-') expr #BinaryExpr
    | expr op= ('<' | '>' | '<=' | '>=' | '==' | '!=') expr #RelationalExpr
    | expr op= ('==' | '!=') expr #RelationalExpr
    | expr op= ('&&' | '||') expr #LogicalExpr
    | NEW (INT | FLOAT | STRING | BOOLEAN) '[' expr ']' #NewArrayExpr
    | NEW className=ID '(' ( expr ( ',' expr )* )? ')' #NewObjectExpr
    | arrayInit #ArrayInitExpr
    | value=INTEGER #IntegerLiteral
    | value=FLOAT_LITERAL #FloatLiteral
    | value=STRING_LITERAL #StringLiteral
    | value=TRUE #BooleanLiteral
    | value=FALSE #BooleanLiteral
    | value=NULL #NullLiteral
    | name=ID #VarRefExpr
    ;
