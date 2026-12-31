#!/usr/bin/env python3

# $ black -l 80 command/test_syntax.py

import subprocess
import sys

from helper.java import openjdk
from test_nofib import JAR

# Programs rejected under the README's syntactic restrictions.
_TESTS: list[tuple[str, str]] = [
    # Program structure.
    (
        'f = "";',
        "No `main` top-level definition",
    ),
    (
        'f = ""; f = ""; main = "";',
        "<stdin>:1:9: Found a duplicate definition: `f`",
    ),
    (
        '_ = ""; main = "";',
        "<stdin>:1:1: `_` cannot be a definition name",
    ),
    (
        'f x x = x; main = "";',
        "<stdin>:1:1: Found a duplicate parameter in the definition: `x`",
    ),
    (
        'f = x; main = "";',
        "<stdin>:1:5: Variable not in scope: `x`",
    ),
    (
        'f = C; main = "";',
        "<stdin>:1:5: Constructor not declared: `C`",
    ),
    (
        'data T = C; data T = D; main = "";',
        "<stdin>:1:13: Found a duplicate `data` declaration: `T`",
    ),
    (
        'data T = C; data U = C; main = "";',
        "<stdin>:1:22: Found a duplicate constructor declaration: `C`",
    ),
    (
        'data T a a = C; main = "";',
        "<stdin>:1:1: Found a duplicate `data` parameter: `a`",
    ),
    (
        'data T _ = C; main = "";',
        "<stdin>:1:1: `_` cannot be a type variable",
    ),
    (
        'data T = C _; main = "";',
        "<stdin>:1:10: `_` cannot be a type variable",
    ),
    (
        'data T a = C b; main = "";',
        "<stdin>:1:12: Type variable not declared: `b`",
    ),
    (
        'data T = C U; main = "";',
        "<stdin>:1:10: Datatype not declared: `U`",
    ),
    # Primitive data types & literals.
    (
        "main = $show -1u8;",
        "<stdin>:1:14: `-1u8` is out of range",
    ),
    (
        "main = $show 256u8;",
        "<stdin>:1:14: `256u8` is out of range",
    ),
    (
        "main = $show -129i8;",
        "<stdin>:1:14: `-129i8` is out of range",
    ),
    # Lambdas & applications.
    (
        'main = (\\x x -> x) "A" "B";',
        "<stdin>:1:9: Found a duplicate parameter in the lambda function: `x`",
    ),
    (
        'main = (\\_ -> _) "A";',
        "<stdin>:1:15: Variable not in scope: `_`",
    ),
    (
        "main = (\\x -> x) x;",
        "<stdin>:1:18: Variable not in scope: `x`",
    ),
    (
        'data P a = P a a; main = (\\(P x x) -> x) (P "A" "B");',
        "<stdin>:1:27: Found a duplicate parameter in the lambda function: `x`",
    ),
    (
        'data P a = P a a; main = (\\(P x _) x -> x) (P "A" "B") "C";',
        "<stdin>:1:27: Found a duplicate parameter in the lambda function: `x`",
    ),
    (
        'data P a = P a a; main = (\\(P x) -> x) (P "A" "B");',
        "<stdin>:1:28: Constructor `P` expects 2 argument(s), but got 1",
    ),
    (
        'main = (\\(Box x) -> x) "A";',
        "<stdin>:1:10: Constructor not declared: `Box`",
    ),
    (
        'data P a = P a a; main = (\\(P x _) -> x) (P "A" "B") ++ x;',
        "<stdin>:1:57: Variable not in scope: `x`",
    ),
    # Local bindings & sharing.
    (
        'main = (let x = "A" in x) ++ x;',
        "<stdin>:1:30: Variable not in scope: `x`",
    ),
    (
        'main = let f x x = x in f "A" "B";',
        "<stdin>:1:12: Found a duplicate parameter in the definition: `x`",
    ),
    (
        "main = let f x = x in x;",
        "<stdin>:1:23: Variable not in scope: `x`",
    ),
    (
        'main = (let f x = x in f "A") ++ f "B";',
        "<stdin>:1:34: Variable not in scope: `f`",
    ),
    (
        'main = let f x = f x in f "A";',
        "<stdin>:1:8: Recursive `let` is not supported: `f` occurs in its own definition",
    ),
    (
        'x = "A"; main = let x = x ++ "B" in x;',
        "<stdin>:1:17: Recursive `let` is not supported: `x` occurs in its own definition",
    ),
    (
        "data Box a = Box a; main = let Box x = Box x in x;",
        "<stdin>:1:28: Recursive `let` is not supported: `x` occurs in its own definition",
    ),
    (
        'data P a = P a a; main = let P x x = P "A" "B" in x;',
        "<stdin>:1:26: Found a duplicate variable in the `let`-pattern: `x`",
    ),
    (
        'data P a = P a a; main = let P x = P "A" "B" in x;',
        "<stdin>:1:26: Constructor `P` expects 2 argument(s), but got 1",
    ),
    # Constructors & their fields.
    (
        'data List a = Nil | Cons a (List a); main = let Cons x = Cons "A" Nil in x;',
        "<stdin>:1:45: Constructor `Cons` expects 2 argument(s), but got 1",
    ),
    # Pattern matching & guards.
    (
        'data Box a = Box a; main = case Box "A" of { Box -> "B" };',
        "<stdin>:1:46: Constructor `Box` expects 1 argument(s), but got 0",
    ),
    (
        'data P a = P a a; main = case P "A" "B" of { P x x -> x };',
        "<stdin>:1:46: Found a duplicate variable in a case pattern: `x`",
    ),
    (
        'data T a = C a | D; main = case C "A" of { C x -> x; D -> x };',
        "<stdin>:1:59: Variable not in scope: `x`",
    ),
    (
        'data T = C | D; main = case C of { C when true -> "A"; D -> "B" };',
        "<stdin>:1:36: No fallback case for `C` is provided",
    ),
    (
        'data T = C; main = case C of { C -> "A"; C -> "B" };',
        "<stdin>:1:42: Found a provably unreachable case for `C`",
    ),
    # Operator precedence & associativity.
    (
        "main = $show (1u8 < 2u8 < 3u8);",
        "<stdin>:1:15: Chained comparisons require parentheses",
    ),
    (
        'main = "abc" @@ (0u64 .. 1u64 .. 2u64);',
        "<stdin>:1:18: Chained ranges require parentheses",
    ),
    # Comparisons & type conversions.
    (
        "main = $show (1u8 < 2u8 == true);",
        "<stdin>:1:15: Chained comparisons require parentheses",
    ),
    # Ranges, indexing, & slicing.
    (
        'main = "ABCD" @@ (1u64 .. 2u64 ..= 3u64);',
        "<stdin>:1:19: Chained ranges require parentheses",
    ),
]


def main() -> None:
    if not JAR.is_file():
        sys.exit(f"Missing `{JAR}`. Run `mvn clean package` first.")
    command = [
        openjdk(),
        "-ea",
        "-XX:+UseNUMA",
        "-XX:+ExitOnOutOfMemoryError",
        "-jar",
        JAR,
    ]
    nfailures = 0
    for input, error in _TESTS:
        print(f"Testing `{input}`...", file=sys.stderr)
        process = subprocess.run(
            command,
            input=input,
            capture_output=True,
            text=True,
        )
        checks = [
            ("exit code", 1, process.returncode),
            ("standard output", "", process.stdout),
            ("standard error", error + "\n", process.stderr),
        ]
        for description, expected, got in checks:
            if got != expected:
                print(
                    f"Expected {description} {expected!r}, got {got!r}.",
                    file=sys.stderr,
                )
                nfailures += 1
                break
    if nfailures > 0:
        sys.exit(f"{nfailures} test(s) failed")
    print("All tests passed.", file=sys.stderr)


if __name__ == "__main__":
    main()
