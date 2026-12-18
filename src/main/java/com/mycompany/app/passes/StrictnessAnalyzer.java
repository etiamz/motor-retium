package com.mycompany.app.passes;

import com.mycompany.app.Program;
import com.mycompany.app.Term;
import io.vavr.collection.HashMap;
import io.vavr.collection.HashSet;
import io.vavr.collection.Set;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class StrictnessAnalyzer {
    public StrictnessAnalyzer() {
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
        final var analyzer = fix(program.definitions());
        final var main = analyzer.annotate(program.main());
        final var definitions = new LinkedHashMap<String, Term>();
        program.definitions().forEach((name, t) -> definitions.put(name, analyzer.annotate(t)));
        return new Program(main, definitions);
    }

    private static Analyzer fix(final Map<String, Term> definitions) {
        final var phi = new LinkedHashMap<String, Long>();
        definitions.forEach((name, _) -> phi.put(name, 0L));
        final var analyzer = new Analyzer(phi);
        boolean changed;
        do {
            changed = false;
            for (final var entry : definitions.entrySet()) {
                final var name = entry.getKey();
                final var term = entry.getValue();
                final var summary = analyzer.computeStrictParameters(term, new Locals());
                if (summary != phi.put(name, summary)) {
                    changed = true;
                }
            }
        } while (changed);
        return new Analyzer(Map.copyOf(phi));
    }

    // Limiting demand summaries to 64 positions keeps the fixed point finite even for functions
    // that returne themselves.
    private record Summary(Set<String> demand, long strictParameters) {
        public Summary intersect(final Summary other) {
            return new Summary(
                    demand.intersect(other.demand),
                    strictParameters & other.strictParameters);
        }

        public Summary demanding(final Set<String> additional) {
            return new Summary(demand.union(additional), strictParameters);
        }

        public Summary without(final String x) {
            return new Summary(demand.remove(x), strictParameters);
        }

        public Summary without(final List<String> xs) {
            return new Summary(demand.removeAll(xs), strictParameters);
        }
    }

    private record Locals(HashMap<String, Long> bindings) {
        public Locals() {
            this(HashMap.empty());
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

    private static final class Analyzer {
        private final Map<String, Long> phi;

        public Analyzer(final Map<String, Long> phi) {
            this.phi = phi;
        }

        public Set<String> computeDemand(final Term term, final Locals locals) {
            return summarize(term, locals).demand;
        }

        public long computeStrictParameters(final Term term, final Locals locals) {
            return summarize(term, locals).strictParameters;
        }

        private Summary summarize(final Term term, final Locals locals) {
            return switch (term) {
                case Term.Reference(var name) -> new Summary(HashSet.empty(), phi.get(name));
                case Term.Variable(var x) -> new Summary(HashSet.of(x), locals.lookup(x));
                case Term.Lambda(var x, var t) -> {
                    final var body = summarize(t, locals.shadow(x));
                    final long positions = (body.strictParameters << 1)
                            | (body.demand.contains(x) ? 1L : 0L);
                    // Unlike normal-order reduction, our closures are strict in captures. The
                    // engine is however free to either evaluate a capture or not, depending on the
                    // context of application.
                    yield new Summary(HashSet.ofAll(term.freeVariables()), positions);
                }
                case Term.Let(var x, var e, var t) -> {
                    final var value = summarize(e, locals);
                    final var result = summarize(t, locals.bind(x, value));
                    yield result.demand.contains(x)
                            ? result.without(x).demanding(value.demand)
                            : result;
                }
                case Term.Destructure(var _, var xs, var e, var t) -> {
                    final var result = summarize(t, locals.shadow(xs));
                    yield xs.stream().anyMatch(result.demand::contains)
                            ? result.demanding(computeDemand(e, locals)).without(xs)
                            : result;
                }
                case Term.StrictApplication(var t1, var t2, var _) -> {
                    final var function = summarize(t1, locals);
                    yield new Summary(
                            function.demand.union(computeDemand(t2, locals)),
                            function.strictParameters >>> 1);
                }
                case Term.Application _ -> {
                    final var spine = term.nonStrictSpine();
                    final var function = summarize(spine.head(), locals);
                    var result = function.demand;
                    long positions = function.strictParameters;
                    for (final var argument : spine.arguments()) {
                        if ((positions & 1L) != 0) {
                            result = result.union(computeDemand(argument, locals));
                        }
                        positions >>>= 1;
                    }
                    yield new Summary(result, positions);
                }
                case Term.IfThenElse(var t1, var t2, var t3) -> summarize(t2, locals)
                        .intersect(summarize(t3, locals)).demanding(computeDemand(t1, locals));
                case Term.Match(var s, var cases) -> {
                    var common = summarizeCase(cases.getFirst(), locals);
                    for (final var myCase : cases.subList(1, cases.size())) {
                        common = common.intersect(summarizeCase(myCase, locals));
                    }
                    yield common.demanding(computeDemand(s, locals));
                }
                case Term.Select(var _, var _, var t) -> new Summary(computeDemand(t, locals), 0L);
                case Term.Not(var t) -> new Summary(computeDemand(t, locals), 0L);
                case Term.And(var t1, var _) -> new Summary(computeDemand(t1, locals), 0L);
                case Term.Or(var t1, var _) -> new Summary(computeDemand(t1, locals), 0L);
                case Term.Range(var t1, var t2, var _) -> {
                    final var start = t1.map(t -> computeDemand(t, locals))
                            .orElseGet(HashSet::empty);
                    final var end = t2.map(t -> computeDemand(t, locals)).orElseGet(HashSet::empty);
                    yield new Summary(start.union(end), 0L);
                }
                case Term.StrictOp1(var _, var t) -> new Summary(computeDemand(t, locals), 0L);
                case Term.StrictOp2(var t1, var _, var t2) ->
                    new Summary(computeDemand(t1, locals).union(computeDemand(t2, locals)), 0L);
                case Term.StrictOp3(var _, var t1, var t2, var t3) -> new Summary(
                        computeDemand(t1, locals).union(computeDemand(t2, locals))
                                .union(computeDemand(t3, locals)),
                        0L);
                case Term.Constructor(var _, var _, var missing) -> {
                    if (missing != 0) {
                        throw new IllegalStateException("Constructors must be already saturated");
                    }
                    // Just like with lambdas, we treat constructors as strict in captures.
                    yield new Summary(HashSet.ofAll(term.freeVariables()), 0L);
                }
                case Term.Operator _ ->
                    throw new IllegalStateException("Operators must be already saturated");
                case Term.BooleanLiteral _,Term.IntegerLiteral _,Term.BigIntegerLiteral _,Term.StringLiteral _ ->
                    new Summary(HashSet.empty(), 0L);
            };
        }

        private Summary summarizeCase(final Term.Case myCase, final Locals locals) {
            return summarize(myCase.t(), locals.shadow(myCase.xs())).without(myCase.xs());
        }

        public Term annotate(final Term term) {
            return goAnnotate(term, new Locals());
        }

        private Term goAnnotate(final Term term, final Locals locals) {
            return switch (term) {
                case Term.Lambda(var x, var t) ->
                    new Term.Lambda(x, goAnnotate(t, locals.shadow(x)));
                case Term.Let(var x, var e, var t) -> new Term.Let(
                        x,
                        goAnnotate(e, locals),
                        goAnnotate(t, locals.bind(x, summarize(e, locals))));
                case Term.Destructure myTerm -> destructure(myTerm, locals);
                case Term.StrictApplication(var t1, var t2, var source) ->
                    new Term.StrictApplication(
                            goAnnotate(t1, locals),
                            goAnnotate(t2, locals),
                            source);
                case Term.Application _ -> {
                    final var spine = term.nonStrictSpine();
                    long positions = computeStrictParameters(spine.head(), locals);
                    Term result = goAnnotate(spine.head(), locals);
                    for (final var argument : spine.arguments()) {
                        final var myArgument = goAnnotate(argument, locals);
                        result = (positions & 1L) != 0
                                ? new Term.StrictApplication(
                                        result,
                                        myArgument,
                                        Term.StrictnessSource.INFERRED)
                                : new Term.Application(result, myArgument);
                        positions >>>= 1;
                    }
                    yield result;
                }
                case Term.Constructor(var name, var ts, var missing) -> {
                    if (missing != 0) {
                        throw new IllegalStateException("Constructors must be already saturated");
                    }
                    yield new Term.Constructor(
                            name,
                            ts.stream().map(t -> goAnnotate(t, locals)).toList(),
                            0);
                }
                case Term.Match(var s, var cases) -> new Term.Match(
                        goAnnotate(s, locals),
                        cases.stream().map(myCase -> annotateCase(myCase, locals)).toList());
                case Term.IfThenElse(var t1, var t2, var t3) -> new Term.IfThenElse(
                        goAnnotate(t1, locals),
                        goAnnotate(t2, locals),
                        goAnnotate(t3, locals));
                case Term.Select(var name, var index, var t) ->
                    new Term.Select(name, index, goAnnotate(t, locals));
                case Term.Not(var t) -> new Term.Not(goAnnotate(t, locals));
                case Term.And(var t1, var t2) ->
                    new Term.And(goAnnotate(t1, locals), goAnnotate(t2, locals));
                case Term.Or(var t1, var t2) ->
                    new Term.Or(goAnnotate(t1, locals), goAnnotate(t2, locals));
                case Term.Range(var t1, var t2, var inclusive) -> new Term.Range(
                        t1.map(t -> goAnnotate(t, locals)),
                        t2.map(t -> goAnnotate(t, locals)),
                        inclusive);
                case Term.StrictOp1(var op, var t) -> new Term.StrictOp1(op, goAnnotate(t, locals));
                case Term.StrictOp2(var t1, var op, var t2) ->
                    new Term.StrictOp2(goAnnotate(t1, locals), op, goAnnotate(t2, locals));
                case Term.StrictOp3(var op, var t1, var t2, var t3) -> new Term.StrictOp3(
                        op,
                        goAnnotate(t1, locals),
                        goAnnotate(t2, locals),
                        goAnnotate(t3, locals));
                case Term.Operator _ ->
                    throw new IllegalStateException("Operators must be already saturated");
                case Term.Variable _,Term.Reference _,Term.BooleanLiteral _,Term.IntegerLiteral _,Term.BigIntegerLiteral _,Term.StringLiteral _ ->
                    term;
            };
        }

        private Term.Case annotateCase(final Term.Case myCase, final Locals locals) {
            if (!myCase.guards().isEmpty()) {
                throw new IllegalStateException("`|`-guards must be already eliminated");
            }
            return new Term.Case(
                    myCase.name(),
                    myCase.xs(),
                    List.of(),
                    goAnnotate(myCase.t(), locals.shadow(myCase.xs())));
        }

        // If the demand of `t` conteyns at least one variable from `xs`, use the cheaper lowering
        // `Term.Match`; otherwise, use Haskell's lazy lowering.
        private Term destructure(final Term.Destructure term, final Locals locals) {
            final var myDemand = computeDemand(term.t(), locals.shadow(term.xs()));
            if (term.xs().stream().anyMatch(myDemand::contains)) {
                return strictDestructure(term, locals);
            }
            return lazyDestructure(term, locals);
        }

        private Term strictDestructure(final Term.Destructure term, final Locals locals) {
            final var name = term.name();
            final var xs = term.xs();
            final var e = term.e();
            final var t = term.t();
            final List<Term> guards = List.of();
            return new Term.Match(
                    goAnnotate(e, locals),
                    List.of(new Term.Case(name, xs, guards, goAnnotate(t, locals.shadow(xs)))));
        }

        private Term lazyDestructure(final Term.Destructure term, final Locals locals) {
            final var name = term.name();
            final var xs = term.xs();
            final var e = term.e();
            final var t = term.t();
            final var scrutinee = goAnnotate(e, locals);
            final var continuation = goAnnotate(t, locals.shadow(xs));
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
            return new Term.Let(v, scrutinee, result);
        }
    }
}
