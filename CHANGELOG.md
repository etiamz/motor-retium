# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## unreleased

## 0.6.0 - 2026-12-31

### Added

 - Allow constructor patterns in lambda  parameters, as in `\(Pair x _) -> x`. Same  restrictions as
   in ordinary pattern matching apply.

## 0.5.0 - 2026-12-26

### Added

 - Allow parameters in `let` definitions, as in `let f x y = x + y in f 1u8 2u8`. Same  restrictions
   as in top-level definitions apply.

### Changed

 - Replace heartbeat scheduling with a quadratic promotion threshold. Whenever a task defers a right
   operand, it promotes the one at the front of the queue if the accumulated waiting is at least the
   square of the number of deferred right operands.

### Removed

 - Remove the `motor.heartbeat` JVM system property.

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
