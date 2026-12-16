#!/usr/bin/env python3

# $ black -l 80 command/test_primitives.py

import subprocess
import sys

from helper.java import openjdk
from test_nofib import JAR

_TESTS: list[tuple[str, str]] = [
    # Primitive literals.
    ("true", '"true"'),
    ("false", '"false"'),
    ("0b101010u8 + 0o52u8 + 42u8 + 0x2Au8", '"168"'),
    ("0B101010u16 == 0O52u16 && 0O52u16 == 0X2Au16", '"true"'),
    ("255u8", '"255"'),
    ("65535u16", '"65535"'),
    ("4294967295u32", '"4294967295"'),
    ("18446744073709551615u64", '"18446744073709551615"'),
    ("-128i8", '"-128"'),
    ("-32768i16", '"-32768"'),
    ("-2147483648i32", '"-2147483648"'),
    ("-9223372036854775808i64", '"-9223372036854775808"'),
    ("-18446744073709551616bigint", '"-18446744073709551616"'),
    ("'A' == '\\x41' && '\\x41' == 65u8", '"true"'),
    ('"A\\x00\\xFF"', '"A\\x00\\xFF"'),
    ('"\\t\\n\\v\\f\\r" == "\\x09\\x0A\\x0B\\x0C\\x0D"', '"true"'),
    # Booleans & short-circuiting.
    ("not true", '"false"'),
    ("true & false", '"false"'),
    ("false | true", '"true"'),
    ("true ^ true", '"false"'),
    ('false && $panic "Stop"', '"false"'),
    ('true || $panic "Stop"', '"true"'),
    ('(true && "A") ++ (false || "B")', '"AB"'),
    ('if not true then $panic "Stop" else 42u8', '"42"'),
    # Arithmetic & bitwise operations.
    ("negate 42i8", '"-42"'),
    ("negate 0u8", '"0"'),
    ("2u8 + 3u8 * 4u8", '"14"'),
    ("(2u8 + 3u8) * 4u8", '"20"'),
    ("10u8 - 3u8 - 2u8", '"5"'),
    ("-7i32 / 3i32", '"-2"'),
    ("-7i32 % 3i32", '"-1"'),
    ("18446744073709551615u64 / 2u64", '"9223372036854775807"'),
    ("4294967296bigint * 4294967296bigint", '"18446744073709551616"'),
    ("-7bigint % 3bigint", '"-1"'),
    ("not 0u8", '"255"'),
    ("not 0bigint", '"-1"'),
    ("0b1100u8 & 0b1010u8", '"8"'),
    ("0b1100u8 | 0b1010u8", '"14"'),
    ("0b1100u8 ^ 0b1010u8", '"6"'),
    ("1i8 << 7i8", '"-128"'),
    ("128u8 << 1u8", '"0"'),
    ("-4i16 >> 1i16", '"-2"'),
    ("0x8000000000000000u64 >> 63u64", '"1"'),
    ("12bigint << -2bigint", '"3"'),
    ("12bigint >> -2bigint", '"48"'),
    ("$abs -44i8", '"44"'),
    ("$signum -42bigint", '"-1"'),
    ("$ffs 0i8", '"0"'),
    ("$ffs 0b00101100i8", '"3"'),
    ("$clz 0b00101100i8", '"2"'),
    ("$ctz 0b00101100i8", '"2"'),
    ("$clrsb 0b00101100i8", '"1"'),
    ("$popcount -1i8 == 8i8", '"true"'),
    ("$parity 0b00101100i8 == 1i8", '"true"'),
    ("$length 0b00101100i8 == 6u64", '"true"'),
    ("$popcount -1bigint == 0u64", '"true"'),
    ("$parity -8bigint == 1u64", '"true"'),
    ("$length -8bigint == 3u64", '"true"'),
    # Comparisons & type conversions.
    ("false < true", '"true"'),
    ("-1i64 <= -1i64", '"true"'),
    ("0xFFFFFFFFFFFFFFFFu64 > 0u64", '"true"'),
    ("-2bigint >= -1bigint", '"false"'),
    ('"cat" != "car"', '"true"'),
    ('"\\xFF" > "\\x7F"', '"true"'),
    ('$min "car" "cart"', '"car"'),
    ("$max 17u8 42u8", '"42"'),
    ('$strcmp "A" "C" == -2i64', '"true"'),
    ("$oftype 0u16 1u8 == 1u16", '"true"'),
    ("$oftype 0bigint 18446744073709551615u64", '"18446744073709551615"'),
    ("$oftype 0i8 -128bigint == -128i8", '"true"'),
    ("$oftype 0i32 true == 1i32", '"true"'),
    ("$oftype 1bigint false == 0bigint", '"true"'),
    ("$oftype false true", '"true"'),
    ('$oftype "A" "B"', '"B"'),
    ('$show 65u8 ++ " " ++ $chr 65u8', '"65 A"'),
    # Indexing & slicing.
    ('"ABCD" @ 1u64 == 66u8', '"true"'),
    ("0b1010u8 @ 1u64", '"true"'),
    ("0b1010u8 @ 0u64", '"false"'),
    ("-1bigint @ 100u64", '"true"'),
    ('"ABCD" @@ (1u64 .. 3u64)', '"BC"'),
    ('"ABCD" @@ (1u64 ..= 3u64)', '"BCD"'),
    ('"ABCD" @@ (1u64 ..)', '"BCD"'),
    ('"ABCD" @@ (.. 3u64)', '"ABC"'),
    ('"ABCD" @@ (..= 3u64)', '"ABCD"'),
    ('"ABCD" @@ (..)', '"ABCD"'),
    ('"ABCD" @@ (4u64 .. 4u64)', '""'),
    ("-1i8 @@ (4u64 ..)", '"15"'),
    ("255u8 @@ (8u64 .. 8u64)", '"0"'),
    ("-8bigint @@ (2u64 .. 6u64)", '"14"'),
    ("-8bigint @@ (2u64 ..)", '"-2"'),
    # Byte strings.
    ('"banana" ++ "!"', '"banana!"'),
    ('$length "A\\x00\\xFF" == 3u64', '"true"'),
    ('$hash "banana"', '"13029959021517523088"'),
    ("$strchr \"banana\" 'a'", '"1"'),
    ("$strrchr \"banana\" 'a'", '"5"'),
    ("$strchr \"banana\" 'z'", '"-1"'),
    ('$strstr "banana" "ana"', '"1"'),
    ('$strstr "banana" ""', '"0"'),
    ('$strstr "banana" "apple" == -1i64', '"true"'),
    ('$strpbrk "banana" "nx"', '"2"'),
    ('$strspn "banana" "ab"', '"2"'),
    ('$strcspn "banana" "an"', '"1"'),
    ('$startswith "banana" "ban"', '"true"'),
    ('$endswith "banana" "ban"', '"false"'),
    ('$endswith "banana" ""', '"true"'),
    # Packed strings.
    ("$make8 3u64 'A'", '"AAA"'),
    ("$prepend8 \"ABA\" 'C'", '"CABA"'),
    ("$append8 \"ABA\" 'C'", '"ABAC"'),
    ('$read8 "ABA" 1u64', '"66"'),
    ("$update8 \"ABA\" 1u64 'C'", '"ACA"'),
    ("$insert8 \"ABA\" 1u64 'C'", '"ACBA"'),
    ("$insert8 \"ABA\" 3u64 'C'", '"ABAC"'),
    ('$remove8 "ABA" 1u64', '"AA"'),
    ("$find8 \"ABA\" 'A'", '"0"'),
    ("$rfind8 \"ABA\" 'A'", '"2"'),
    ("$make16 2u64 0x4241u16", '"ABAB"'),
    ('$prepend16 "C" 0x4241u16', '"ABC"'),
    ('$append16 "A" 0x4342u16', '"ABC"'),
    ('$read16 "\\x01\\x00\\x00\\x01" 1u64 == 256u16', '"true"'),
    ('$update16 "ABCD" 1u64 0x4645u16', '"ABEF"'),
    ('$insert16 "ABEF" 1u64 0x4443u16', '"ABCDEF"'),
    ('$remove16 "ABCDEF" 1u64', '"ABEF"'),
    ('$find16 "ABCD" 0x4443u16', '"1"'),
    ('$rfind16 "ABCD" 0u16', '"-1"'),
    ('$read32 "ABCD" 0u64 == 0x44434241u32', '"true"'),
    ('$read64 "ABCDEFGH" 0u64 == 0x4847464544434241u64', '"true"'),
    # Explicit panics & strict operands.
    ('$panic "Stop"', 'Panic: User panic: "Stop"'),
    ('false & $panic "Stop"', 'Panic: User panic: "Stop"'),
    ('true | $panic "Stop"', 'Panic: User panic: "Stop"'),
    ('$oftype ($panic "Stop") 0u8', 'Panic: User panic: "Stop"'),
    # Checked arithmetic, shifts, & conversions.
    ("255u8 + 1u8", "Panic: Out of range: an unsigned 8-bit integer"),
    ("0u16 - 1u16", "Panic: Out of range: an unsigned 16-bit integer"),
    ("65536u32 * 65536u32", "Panic: Out of range: an unsigned 32-bit integer"),
    ("1u64 / 0u64", "Panic: Out of range: an unsigned 64-bit integer"),
    ("1i32 % 0i32", "Panic: Out of range: a signed 32-bit integer"),
    ("-128i8 / -1i8", "Panic: Out of range: a signed 8-bit integer"),
    ("-128i8 % -1i8", "Panic: Out of range: a signed 8-bit integer"),
    ("negate 1u8", "Panic: Out of range: an unsigned 8-bit integer"),
    ("negate -128i8", "Panic: Out of range: a signed 8-bit integer"),
    ("$abs -32768i16", "Panic: Out of range: a signed 16-bit integer"),
    ("1u8 << 8u8", "Panic: Out of range: an unsigned 8-bit integer"),
    ("1i64 >> -1i64", "Panic: Out of range: a signed 64-bit integer"),
    ("1bigint / 0bigint", "Panic: Out of big-integer range"),
    ("1bigint << 2147483648bigint", "Panic: Out of big-integer range"),
    ("$clz 0u8", "Panic: Out of range: an unsigned 8-bit integer"),
    ("$ctz 0i8", "Panic: Out of range: a signed 8-bit integer"),
    ("$oftype 0u8 256u16", "Panic: Out of range: an unsigned 8-bit integer"),
    ("$oftype 0u8 -1i8", "Panic: Out of range: an unsigned 8-bit integer"),
    ("$oftype 0i8 128bigint", "Panic: Out of range: a signed 8-bit integer"),
    # Invalid indices, ranges, & packed strings.
    (
        '"ABCD" @ 4u64',
        "Panic: Index out of bounds: indexing",
    ),
    (
        "1u8 @ 8u64",
        "Panic: Index out of bounds: indexing",
    ),
    (
        "1bigint @ 2147483648u64",
        "Panic: Index out of bounds: indexing",
    ),
    (
        '"ABCD" @@ (1u64 ..= 4u64)',
        "Panic: Range out of bounds: slicing",
    ),
    (
        "1u8 @@ (3u64 .. 2u64)",
        "Panic: Range out of bounds: slicing",
    ),
    (
        "1bigint @@ (..= 2147483647u64)",
        "Panic: Range out of bounds: slicing",
    ),
    (
        "$make64 268435456u64 0u64",
        "Panic: Length out of bounds: 64-bit packed construction",
    ),
    (
        '$read16 "ABC" 0u64',
        "Panic: Index out of bounds: 16-bit packed read",
    ),
    (
        '$find32 "ABC" 0u32',
        "Panic: Index out of bounds: 32-bit packed search",
    ),
    (
        '$update8 "A" 1u64 0u8',
        "Panic: Index out of bounds: 8-bit packed update",
    ),
    (
        '$insert8 "A" 2u64 0u8',
        "Panic: Index out of bounds: 8-bit packed insert",
    ),
    (
        '$remove8 "A" 1u64',
        "Panic: Index out of bounds: 8-bit packed remove",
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
    for input, output in _TESTS:
        print(f"Testing `{input}`...", file=sys.stderr)
        process = subprocess.run(
            command,
            input=f"main = $show ({input});\n",
            capture_output=True,
            text=True,
        )
        panic = output.startswith("Panic: ")
        line = output + "\n"
        checks = [
            ("exit code", 1 if panic else 0, process.returncode),
            ("standard output", "" if panic else line, process.stdout),
            ("standard error", line if panic else "", process.stderr),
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
