# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## unreleased

### Added

 - Allow parameters in `let` definitions, as in `let f x y = x + y in f 1u8 2u8`. Same  restrictions
   as in top-level definitions apply.

### Fixed

 - Check that _N_ in `motor.heartbeat=N` is a positive integer.

## 0.4.0 - 2026-12-22

### Changed

 - `C x y z | condition -> M` is now  `C x y z when condition -> M`  to  avoid  visually displeasing
   combinations like `C x y z | x | y -> M`.

## 0.3.0 - 2026-12-19

### Added

 - Document the supported JVM system properties `motor.heartbeat` & `motor.stats`.

### Changed

 - The  compiler now  computes  strict parameters  compositionally  as part  of  each term's  demand
   summary, rather than peeling off consecutive lambdas syntactically.  The effect of this change is
   that it lets the analyzer  propagate strict  parameters through  aliases, `let`-bindings, partial
   applications, & mutually exclusive branches.
 - Change strictnesse analysis from least fixed point to greatest fixed point.

## 0.2.0 - 2026-12-16

### Fixed

 - The interpreter now  panics instead  of failing  with an unhandled exception  when a  big-integer
   operation overflows $(-2^{2^{31}-1}, 2^{2^{31}-1})$.

## 0.1.0 - 2026-12-15

### Added

 - `motor-retium`.
