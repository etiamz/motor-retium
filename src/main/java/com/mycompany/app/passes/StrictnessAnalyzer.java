package com.mycompany.app.passes;

import com.mycompany.app.Program;
import com.mycompany.app.Term;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class StrictnessAnalyzer {
    public StrictnessAnalyzer() {
    }

    // The read-only view of demand summaries accepted by `summarize` and `annotate`.
    @FunctionalInterface
    private interface Phi {
        long lookup(String name);
    }

    // Poor man's strictnesse analyzer: applications become strict when proven safe.
    // Recall two facts: (1) strict applicators are "duplex" in the engine, meaning that their right
    // operands are considered for parallel evaluation; (2) the majority of applications in a
    // typical functional program are strict in nature. Our incentive is thus to strictifie as many
    // source program's applications as possible, inasmuch as doing so has a higher chance of
    // saturating all the target machine's cores with work.
    // Thanks to heartbeat scheduling, there is no concern of strictifying "too many" applications,
    // as long as each of them is strict in nature.
    public Program analyze(final Program program) {
        return switch (program) {
            case Program(var main, var definitions) -> {
                final var phi = fix(definitions);
                final var mainAnn = annotate(phi, main);
                final var definitionsAnn = new LinkedHashMap<String, Term>();
                definitions.forEach((name, t) -> definitionsAnn.put(name, annotate(phi, t)));
                yield new Program(mainAnn, definitionsAnn);
            }
        };
    }

    private static Phi fix(final Map<String, Term> definitions) {
        final var summaries = new LinkedHashMap<String, Long>();
        final Phi phi = summaries::get;
        definitions.forEach((name, _) -> summaries.put(name, -1L)); // greatest fixed-point analysis
        boolean changed;
        do {
            changed = false;
            for (final var entry : definitions.entrySet()) {
                final var name = entry.getKey();
                final var term = entry.getValue();
                final var signature = computeStrictParameters(phi, term, new Locals());
                if (signature != summaries.put(name, signature)) {
                    changed = true;
                }
            }
        } while (changed);
        return phi;
    }

    // Limiting demand summaries to 64 positions keeps the fixed point finite even for functions
    // that returne themselves.
    private record Summary(io.vavr.collection.Set<String> demand, long strictParameters) {
        public Summary intersect(final Summary other) {
            return switch (other) {
                case Summary(var otherDemand, var otherStrictParameters) -> new Summary(
                        demand.intersect(otherDemand),
                        strictParameters & otherStrictParameters);
            };
        }

        public Summary demanding(final io.vavr.collection.Set<String> additional) {
            return new Summary(demand.union(additional), strictParameters);
        }

        public Summary without(final String x) {
            return new Summary(demand.remove(x), strictParameters);
        }

        public Summary without(final List<String> xs) {
            return new Summary(demand.removeAll(xs), strictParameters);
        }
    }

    private record Locals(io.vavr.collection.HashMap<String, Long> bindings) {
        public Locals() {
            this(io.vavr.collection.HashMap.empty());
        }

        public long lookup(final String x) {
            return bindings.getOrElse(x, 0L);
        }

        public Locals bind(final String x, final Summary value) {
            return new Locals(bindings.put(x, value.strictParameters));
        }

        public Locals shadow(final String x) {
            return new Locals(bindings.remove(x));
        }

        public Locals shadow(final List<String> xs) {
            return new Locals(bindings.removeAll(xs));
        }
    }

    private static io.vavr.collection.Set<String> computeDemand(
            final Phi phi,
            final Term term,
            final Locals locals) {
        return summarize(phi, term, locals).demand;
    }

    private static long computeStrictParameters(
            final Phi phi,
            final Term term,
            final Locals locals) {
        return summarize(phi, term, locals).strictParameters;
    }

    private static Summary summarize(final Phi phi, final Term term, final Locals locals) {
        return switch (term) {
            case Term.Reference(var name) ->
                new Summary(io.vavr.collection.HashSet.empty(), phi.lookup(name));
            case Term.Variable(var x) ->
                new Summary(io.vavr.collection.HashSet.of(x), locals.lookup(x));
            case Term.Lambda(var x, var t) -> {
                final var tSummary = summarize(phi, t, locals.shadow(x));
                final long positions = switch (tSummary) {
                    case Summary(var demand, var strictParameters) ->
                        (strictParameters << 1) | (demand.contains(x) ? 1L : 0L);
                };
                // Unlike normal-order reduction, our closures are strict in captures. (The engine
                // is however free to skip evaluation of a capture, depending on when the closure is
                // applied during the course of reduction.)
                yield new Summary(
                        io.vavr.collection.HashSet.ofAll(term.freeVariables()),
                        positions);
            }
            case Term.Let(var x, var e, var t) -> {
                final var eSummary = summarize(phi, e, locals);
                final var tSummary = summarize(phi, t, locals.bind(x, eSummary));
                yield tSummary.demand.contains(x)
                        ? tSummary.without(x).demanding(eSummary.demand)
                        : tSummary;
            }
            case Term.Destructure(var _, var xs, var e, var t) -> {
                final var tSummary = summarize(phi, t, locals.shadow(xs));
                yield xs.stream().anyMatch(tSummary.demand::contains)
                        ? tSummary.demanding(computeDemand(phi, e, locals)).without(xs)
                        : tSummary;
            }
            case Term.StrictApplication(var t1, var t2, var _) -> {
                final var t1Summary = summarize(phi, t1, locals);
                final var t2Demand = computeDemand(phi, t2, locals);
                yield switch (t1Summary) {
                    case Summary(var demand, var strictParameters) ->
                        new Summary(demand.union(t2Demand), strictParameters >>> 1);
                };
            }
            case Term.Application _ -> {
                yield switch (term.nonStrictSpine()) {
                    case Term.Spine(var head, var arguments) -> {
                        final var function = summarize(phi, head, locals);
                        yield switch (function) {
                            case Summary(var result, var positions) -> {
                                for (final var t : arguments) {
                                    if ((positions & 1L) != 0) {
                                        result = result.union(computeDemand(phi, t, locals));
                                    }
                                    positions >>>= 1;
                                }
                                yield new Summary(result, positions);
                            }
                        };
                    }
                };
            }
            case Term.IfThenElse(var t1, var t2, var t3) -> {
                final var t1Demand = computeDemand(phi, t1, locals);
                final var t2Summary = summarize(phi, t2, locals);
                final var t3Summary = summarize(phi, t3, locals);
                yield t2Summary.intersect(t3Summary).demanding(t1Demand);
            }
            case Term.Match(var s, var cases) -> {
                final var sDemand = computeDemand(phi, s, locals);
                var commonSummary = summarizeCase(phi, cases.getFirst(), locals);
                for (final var myCase : cases.subList(1, cases.size())) {
                    commonSummary = commonSummary.intersect(summarizeCase(phi, myCase, locals));
                }
                yield commonSummary.demanding(sDemand);
            }
            case Term.Select(var _, var _, var t) -> {
                final var tDemand = computeDemand(phi, t, locals);
                yield new Summary(tDemand, 0L);
            }
            case Term.Not(var t) -> {
                final var tDemand = computeDemand(phi, t, locals);
                yield new Summary(tDemand, 0L);
            }
            case Term.And(var t1, var _) -> {
                final var t1Demand = computeDemand(phi, t1, locals);
                yield new Summary(t1Demand, 0L);
            }
            case Term.Or(var t1, var _) -> {
                final var t1Demand = computeDemand(phi, t1, locals);
                yield new Summary(t1Demand, 0L);
            }
            case Term.Range(var t1, var t2, var _) -> {
                final var t1Demand = t1.map(t -> computeDemand(phi, t, locals))
                        .orElseGet(io.vavr.collection.HashSet::empty);
                final var t2Demand = t2.map(t -> computeDemand(phi, t, locals))
                        .orElseGet(io.vavr.collection.HashSet::empty);
                yield new Summary(t1Demand.union(t2Demand), 0L);
            }
            case Term.StrictOp1(var _, var t) -> {
                final var tDemand = computeDemand(phi, t, locals);
                yield new Summary(tDemand, 0L);
            }
            case Term.StrictOp2(var t1, var _, var t2) -> {
                final var t1Demand = computeDemand(phi, t1, locals);
                final var t2Demand = computeDemand(phi, t2, locals);
                yield new Summary(t1Demand.union(t2Demand), 0L);
            }
            case Term.StrictOp3(var _, var t1, var t2, var t3) -> {
                final var t1Demand = computeDemand(phi, t1, locals);
                final var t2Demand = computeDemand(phi, t2, locals);
                final var t3Demand = computeDemand(phi, t3, locals);
                yield new Summary(t1Demand.union(t2Demand).union(t3Demand), 0L);
            }
            case Term.Constructor(var _, var _, var missing) -> {
                if (missing != 0) {
                    throw new IllegalStateException("Constructors must be already saturated");
                }
                // Just like with lambdas, we treat constructors as strict in captures.
                yield new Summary(io.vavr.collection.HashSet.ofAll(term.freeVariables()), 0L);
            }
            case Term.Operator _ ->
                throw new IllegalStateException("Operators must be already saturated");
            case Term.BooleanLiteral _,Term.IntegerLiteral _,Term.BigIntegerLiteral _,Term.StringLiteral _ ->
                new Summary(io.vavr.collection.HashSet.empty(), 0L);
        };
    }

    private static Summary summarizeCase(
            final Phi phi,
            final Term.Case myCase,
            final Locals locals) {
        return switch (myCase) {
            case Term.Case(_, var xs, _, var t) -> summarize(phi, t, locals.shadow(xs)).without(xs);
        };
    }

    private static Term annotate(final Phi phi, final Term term) {
        return goAnnotate(phi, term, new Locals());
    }

    private static Term goAnnotate(final Phi phi, final Term term, final Locals locals) {
        return switch (term) {
            case Term.Lambda(var x, var t) -> {
                final var tAnn = goAnnotate(phi, t, locals.shadow(x));
                yield new Term.Lambda(x, tAnn);
            }
            case Term.Let(var x, var e, var t) -> {
                final var eAnn = goAnnotate(phi, e, locals);
                final var eSummary = summarize(phi, e, locals);
                final var tAnn = goAnnotate(phi, t, locals.bind(x, eSummary));
                yield new Term.Let(x, eAnn, tAnn);
            }
            case Term.Destructure myTerm -> {
                yield destructure(phi, myTerm, locals);
            }
            case Term.StrictApplication(var t1, var t2, var source) -> {
                final var t1Ann = goAnnotate(phi, t1, locals);
                final var t2Ann = goAnnotate(phi, t2, locals);
                yield new Term.StrictApplication(t1Ann, t2Ann, source);
            }
            case Term.Application _ -> {
                yield switch (term.nonStrictSpine()) {
                    case Term.Spine(var head, var arguments) -> {
                        long positions = computeStrictParameters(phi, head, locals);
                        Term result = goAnnotate(phi, head, locals);
                        for (final var t : arguments) {
                            final var tAnn = goAnnotate(phi, t, locals);
                            result = (positions & 1L) != 0
                                    ? new Term.StrictApplication(
                                            result,
                                            tAnn,
                                            Term.StrictnessSource.INFERRED)
                                    : new Term.Application(result, tAnn);
                            positions >>>= 1;
                        }
                        yield result;
                    }
                };
            }
            case Term.Constructor(var name, var ts, var missing) -> {
                if (missing != 0) {
                    throw new IllegalStateException("Constructors must be already saturated");
                }
                final var tsAnn = ts.stream().map(t -> goAnnotate(phi, t, locals)).toList();
                yield new Term.Constructor(name, tsAnn, 0);
            }
            case Term.Match(var s, var cases) -> {
                final var sAnn = goAnnotate(phi, s, locals);
                final var casesAnn = cases.stream().map(myCase -> annotateCase(phi, myCase, locals))
                        .toList();
                yield new Term.Match(sAnn, casesAnn);
            }
            case Term.IfThenElse(var t1, var t2, var t3) -> {
                final var t1Ann = goAnnotate(phi, t1, locals);
                final var t2Ann = goAnnotate(phi, t2, locals);
                final var t3Ann = goAnnotate(phi, t3, locals);
                yield new Term.IfThenElse(t1Ann, t2Ann, t3Ann);
            }
            case Term.Select(var name, var index, var t) -> {
                final var tAnn = goAnnotate(phi, t, locals);
                yield new Term.Select(name, index, tAnn);
            }
            case Term.Not(var t) -> {
                final var tAnn = goAnnotate(phi, t, locals);
                yield new Term.Not(tAnn);
            }
            case Term.And(var t1, var t2) -> {
                final var t1Ann = goAnnotate(phi, t1, locals);
                final var t2Ann = goAnnotate(phi, t2, locals);
                yield new Term.And(t1Ann, t2Ann);
            }
            case Term.Or(var t1, var t2) -> {
                final var t1Ann = goAnnotate(phi, t1, locals);
                final var t2Ann = goAnnotate(phi, t2, locals);
                yield new Term.Or(t1Ann, t2Ann);
            }
            case Term.Range(var t1, var t2, var inclusive) -> {
                final var t1Ann = t1.map(t -> goAnnotate(phi, t, locals));
                final var t2Ann = t2.map(t -> goAnnotate(phi, t, locals));
                yield new Term.Range(t1Ann, t2Ann, inclusive);
            }
            case Term.StrictOp1(var op, var t) -> {
                final var tAnn = goAnnotate(phi, t, locals);
                yield new Term.StrictOp1(op, tAnn);
            }
            case Term.StrictOp2(var t1, var op, var t2) -> {
                final var t1Ann = goAnnotate(phi, t1, locals);
                final var t2Ann = goAnnotate(phi, t2, locals);
                yield new Term.StrictOp2(t1Ann, op, t2Ann);
            }
            case Term.StrictOp3(var op, var t1, var t2, var t3) -> {
                final var t1Ann = goAnnotate(phi, t1, locals);
                final var t2Ann = goAnnotate(phi, t2, locals);
                final var t3Ann = goAnnotate(phi, t3, locals);
                yield new Term.StrictOp3(op, t1Ann, t2Ann, t3Ann);
            }
            case Term.Operator _ ->
                throw new IllegalStateException("Operators must be already saturated");
            case Term.Variable _,Term.Reference _,Term.BooleanLiteral _,Term.IntegerLiteral _,Term.BigIntegerLiteral _,Term.StringLiteral _ ->
                term;
        };
    }

    private static Term.Case annotateCase(
            final Phi phi,
            final Term.Case myCase,
            final Locals locals) {
        if (!myCase.guards().isEmpty()) {
            throw new IllegalStateException("`when`-guards must be already eliminated");
        }
        return new Term.Case(
                myCase.name(),
                myCase.xs(),
                List.of(),
                goAnnotate(phi, myCase.t(), locals.shadow(myCase.xs())));
    }

    // If the demand of `t` conteyns at least one variable from `xs`, use the cheaper lowering
    // `Term.Match`; otherwise, use Haskell's lazy lowering.
    private static Term destructure(
            final Phi phi,
            final Term.Destructure term,
            final Locals locals) {
        return switch (term) {
            case Term.Destructure(_, var xs, _, var t) -> {
                final var myDemand = computeDemand(phi, t, locals.shadow(xs));
                if (xs.stream().anyMatch(myDemand::contains)) {
                    yield strictDestructure(phi, term, locals);
                }
                yield lazyDestructure(phi, term, locals);
            }
        };
    }

    private static Term strictDestructure(
            final Phi phi,
            final Term.Destructure term,
            final Locals locals) {
        return switch (term) {
            case Term.Destructure(var name, var xs, var e, var t) -> {
                final List<Term> guards = List.of();
                final var scrutinee = goAnnotate(phi, e, locals);
                final var continuation = goAnnotate(phi, t, locals.shadow(xs));
                yield new Term.Match(
                        scrutinee,
                        List.of(new Term.Case(name, xs, guards, continuation)));
            }
        };
    }

    private static Term lazyDestructure(
            final Phi phi,
            final Term.Destructure term,
            final Locals locals) {
        return switch (term) {
            case Term.Destructure(var name, var xs, var e, var t) -> {
                final var scrutinee = goAnnotate(phi, e, locals);
                final var continuation = goAnnotate(phi, t, locals.shadow(xs));
                final var banlist = new LinkedHashSet<>(t.freeVariables());
                banlist.addAll(xs);
                final var v = Term.freshen("v", banlist);
                Term result = continuation;
                for (int i = xs.size() - 1; i >= 0; i--) {
                    result = new Term.Let(
                            xs.get(i),
                            new Term.Select(name, i, new Term.Variable(v)),
                            result);
                }
                yield new Term.Let(v, scrutinee, result);
            }
        };
    }
}
