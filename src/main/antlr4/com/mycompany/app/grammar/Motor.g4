grammar Motor;

program
    : dataDeclaration* (definition ';')+ EOF
    ;

dataDeclaration
    : 'data' CONSTRUCTOR SYMBOL* '=' constructorDeclaration ('|' constructorDeclaration)* ';'
    ;

constructorDeclaration
    : CONSTRUCTOR typeAtom*
    ;

typeExpression
    : typeApplication ('->' typeExpression)?
    ;

typeApplication
    : typeAtom+
    ;

typeAtom
    : CONSTRUCTOR
    | SYMBOL
    | STRING
    | '(' typeExpression ')'
    ;

definition
    : SYMBOL SYMBOL* '=' term
    ;

term
    : <assoc=right> term op='.' term # compositionTerm
    | term op=('@' | '@@') term # indexingTerm
    | term op=('*' | '/' | '%') term # multiplicativeTerm
    | term op=('+' | '-') term # additiveTerm
    | term op=('<<' | '>>') term # shiftTerm
    | term op='&' term # strictAndTerm
    | term op='^' term # strictXorTerm
    | term op='|' term # strictOrTerm
    | <assoc=right> term op='++' term # concatenationTerm
    | term op=('==' | '!=' | '<' | '<=' | '>' | '>=') term # comparisonTerm
    | term op='&&' term # conjunctionTerm
    | term op='||' term # disjunctionTerm
    | term '..' term # rangeTerm
    | term '..=' term # inclusiveRangeTerm
    | term '..' # rangeFromTerm
    | '..' term # rangeToTerm
    | '..=' term # inclusiveRangeToTerm
    | '..' # rangeFullTerm
    | <assoc=right> term op=('$' | '$!') term # applyOpTerm
    | '\\' lambdaParameter+ '->' term # lambdaTerm
    | 'let' definition 'in' term # letTerm
    | 'let' CONSTRUCTOR SYMBOL* '=' term 'in' term # caseLetTerm
    | 'if' term 'then' term 'else' term # ifThenElseTerm
    | 'case' term 'of' '{' case (';' case)* '}' # caseTerm
    | application # applicationTerm
    ;

lambdaParameter
    : SYMBOL
    | CONSTRUCTOR
    | '(' CONSTRUCTOR SYMBOL* ')'
    ;

case
    : CONSTRUCTOR SYMBOL* ('when' term (',' term)*)? '->' term
    ;

application
    : application atom # applyTerm
    | atom # atomTerm
    ;

atom
    : '(' op2 ')' # operatorTerm
    | '(' term ')' # groupTerm
    | op1 # op1Term
    | intrinsic # intrinsicTerm
    | CONSTRUCTOR # constructorTerm
    | TRUE # trueTerm
    | FALSE # falseTerm
    | INTEGER_LITERAL # integerTerm
    | BIG_INTEGER_LITERAL # bigIntegerTerm
    | CHARACTER # characterTerm
    | STRING # stringTerm
    | SYMBOL # variableTerm
    ;

op1
    : 'not' | 'negate'
    ;

op2
    : '&&' | '||' | '+' | '-' | '*' | '/' | '%' | '|' | '&' | '^' | '<<' | '>>' | '==' | '!=' | '<' | '<=' | '>' | '>=' | '@' | '@@' | '++' | '$' | '$!'
    ;

intrinsic
    : intrinsic1
    | intrinsic2
    | intrinsic3
    ;

intrinsic1
    : '$show' | '$chr' | '$signum' | '$abs' | '$ffs' | '$clz' | '$ctz' | '$clrsb' | '$popcount' | '$parity' | '$length' | '$panic' | '$hash'
    ;

intrinsic2
    : '$min' | '$max' | '$oftype'
    | '$strcmp' | '$strchr' | '$strrchr' | '$strstr' | '$strspn' | '$strcspn' | '$strpbrk' | '$startswith' | '$endswith'
    | '$make8' | '$make16' | '$make32' | '$make64'
    | '$prepend8' | '$prepend16' | '$prepend32' | '$prepend64'
    | '$append8' | '$append16' | '$append32' | '$append64'
    | '$remove8' | '$remove16' | '$remove32' | '$remove64'
    | '$read8' | '$read16' | '$read32' | '$read64'
    | '$find8' | '$find16' | '$find32' | '$find64'
    | '$rfind8' | '$rfind16' | '$rfind32' | '$rfind64'
    ;

intrinsic3
    : '$update8' | '$update16' | '$update32' | '$update64'
    | '$insert8' | '$insert16' | '$insert32' | '$insert64'
    ;

// Literals.
TRUE : 'true' ;
FALSE : 'false' ;
INTEGER_LITERAL : '-'? UnsignedInteger IntegerTy ;
BIG_INTEGER_LITERAL : '-'? UnsignedInteger 'bigint' ;
INTEGER : '-'? UnsignedInteger ;
// Permit onely printable ASCII code points in characters and strings.
CHARACTER : '\'' ( Escape | ~[\u{0}-\u{1F}'\\\u{7F}-\u{10FFFF}] ) '\'' ;
STRING : '"' ( Escape | ~[\u{0}-\u{1F}"\\\u{7F}-\u{10FFFF}] )* '"' ;

// Identifiers.
SYMBOL : ('_' | [a-z]) [a-zA-Z0-9_']* ;
CONSTRUCTOR : [A-Z] [a-zA-Z0-9_']* ;

// Skipped.
COMMENT : '--' ~[\r\n]* -> skip ;
WHITESPACE : [ \t\r\n]+ -> skip ;

fragment IntegerTy : 'u8' | 'u16' | 'u32' | 'u64' | 'i8' | 'i16' | 'i32' | 'i64' ;

fragment UnsignedInteger : Binary | Octal | Hexadecimal | Decimal ;
fragment Binary : ('0b' | '0B') [01]+ ;
fragment Octal : ('0o' | '0O') [0-7]+ ;
fragment Hexadecimal : ('0x' | '0X') Hex+ ;
fragment Decimal : [0-9]+ ;
fragment Hex : [0-9a-fA-F] ;

fragment Escape : '\\' ( [fnrtv\\'"] | 'x' Hex Hex ) ;
