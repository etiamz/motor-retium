package com.mycompany.app.passes;

import com.mycompany.app.Primitives;
import com.mycompany.app.Program;
import com.mycompany.app.Term;
import java.util.function.Function;

public final class OperatorSaturator {
    private final io.vavr.collection.Set<String> banlist;

    public OperatorSaturator() {
        this(io.vavr.collection.HashSet.empty());
    }

    private OperatorSaturator(final io.vavr.collection.Set<String> banlist) {
        this.banlist = banlist;
    }

    // Saturates all constructors, wrapping lambdas for yet-unavailable operands: `C e1 ... eN`
    // becomes `\x1, ..., xK-N -> C e1 ... eN x1 ... xK-N`, where `C` is a constructor, `N >= 0` is
    // the number of the applied arguments, & `K > N` is the declared arity of `C`. Since
    // constructors are strict in captures, for immediately applied arguments onely their free
    // variables are evaluated; on the other hand, subsequent arguments applied at run-time will be
    // evaluated eagerly, because the constructor's captures will force them. For instance, if `Foo`
    // has arity 3, then `let foo = Foo a in foo b c` will evaluate the captures of `a`, then
    // evaluate `b` itself, then evaluate `c` itself.
    // All fully-applied unary & binary operators are rendered as primitive operations;
    // under-applied operators such as `negate` or `(+) a` are wrapped in as many lambdas as their
    // arity dictates: `\x -> negate x` & `(\x y -> x + y) a`, respectively. This behaviour respects
    // the termination property of operands: it would be incorrect to, say, render `(+) a` as `(\y
    // -> a + x)` over `(\x y -> x + y) a`, because unlike the latter term, the former one forces
    // onely the captures of `a` instead of `a` itself.
    // We doe not throw any errors on over-saturation.
    public Program saturate(final Program program) {
        return switch (program) {
            case Program(var main, var definitions) ->
                new Program(saturate(main), definitions.mapValues(this::saturate));
        };
    }

    public Term saturate(final Term term) {
        return switch (term) {
            case Term.StrictApplication(var t1, var t2, var source) ->
                new Term.StrictApplication(saturate(t1), saturate(t2), source);
            case Term.Application _ -> {
                // We could use `Term.nonStrictSpine` here, but it would not be much simpler.
                var arguments = io.vavr.collection.Vector.<Term>empty();
                Term head = term;
                while (head instanceof Term.Application(var rator, var rand)) {
                    arguments = arguments.prepend(saturate(rand));
                    head = rator;
                }
                final int supplied = arguments.size();
                final int applied;
                Term result;
                switch (head) {
                    case Term.Constructor(var name, var provided, var missing) -> {
                        if (!provided.isEmpty()) {
                            throw new IllegalStateException("Constructor arguments must be empty");
                        }
                        applied = Math.min(supplied, missing);
                        result = wrap(
                                ts -> new Term.Constructor(name, ts, 0),
                                arguments.take(applied),
                                missing - applied);
                    }
                    case Term.Operator(var op) when supplied >= op.arity() -> {
                        applied = op.arity();
                        result = apply(op, arguments.take(applied));
                    }
                    default -> {
                        applied = 0;
                        result = saturate(head);
                    }
                }
                final var leftover = arguments.drop(applied);
                for (final var argument : leftover) {
                    result = new Term.Application(result, argument);
                }
                yield result;
            }
            case Term.Constructor(var name, var provided, var missing) -> {
                if (!provided.isEmpty()) {
                    throw new IllegalStateException("Constructor arguments must be empty");
                }
                yield wrap(
                        ts -> new Term.Constructor(name, ts, 0),
                        io.vavr.collection.Vector.empty(),
                        missing);
            }
            case Term.Operator(var op) ->
                wrap(ts -> apply(op, ts), io.vavr.collection.Vector.empty(), op.arity());
            case Term.Lambda(var x, var t) ->
                new Term.Lambda(x, bind(io.vavr.collection.Vector.of(x)).saturate(t));
            case Term.Let(var x, var e, var t) ->
                new Term.Let(x, saturate(e), bind(io.vavr.collection.Vector.of(x)).saturate(t));
            case Term.Destructure(var name, var xs, var e, var t) ->
                new Term.Destructure(name, xs, saturate(e), bind(xs).saturate(t));
            case Term.CaseOf(var s, var alternatives) ->
                new Term.CaseOf(saturate(s), alternatives.map(this::saturateAlternative));
            case Term.IfThenElse(var t1, var t2, var t3) ->
                new Term.IfThenElse(saturate(t1), saturate(t2), saturate(t3));
            case Term.Select(var name, var index, var t) ->
                new Term.Select(name, index, saturate(t));
            case Term.Not(var t) -> new Term.Not(saturate(t));
            case Term.And(var t1, var t2) -> new Term.And(saturate(t1), saturate(t2));
            case Term.Or(var t1, var t2) -> new Term.Or(saturate(t1), saturate(t2));
            case Term.Range(var t1, var t2, var inclusive) ->
                new Term.Range(t1.map(this::saturate), t2.map(this::saturate), inclusive);
            case Term.StrictOp1(var op, var t) -> new Term.StrictOp1(op, saturate(t));
            case Term.StrictOp2(var t1, var op, var t2) ->
                new Term.StrictOp2(saturate(t1), op, saturate(t2));
            case Term.StrictOp3(var op, var t1, var t2, var t3) ->
                new Term.StrictOp3(op, saturate(t1), saturate(t2), saturate(t3));
            case Term.Variable _,Term.Reference _,Term.BooleanLiteral _,Term.IntegerLiteral _,Term.BigIntegerLiteral _,Term.StringLiteral _ ->
                term;
        };
    }

    private Term.Alternative saturateAlternative(final Term.Alternative alternative) {
        return switch (alternative) {
            case Term.Alternative(var name, var xs, var guards, var t) -> {
                if (!guards.isEmpty()) {
                    throw new IllegalStateException("`when`-guards must be already eliminated");
                }
                yield new Term.Alternative(
                        name,
                        xs,
                        io.vavr.collection.Vector.empty(),
                        bind(xs).saturate(t));
            }
        };
    }

    private OperatorSaturator bind(final io.vavr.collection.Vector<String> xs) {
        return new OperatorSaturator(banlist.addAll(xs));
    }

    // Submits exactly `provided.size() + remaining` arguments to `build`, wrapping lambdas for
    // `remaining` arguments.
    private Term wrap(
            final Function<io.vavr.collection.Vector<Term>, Term> build,
            final io.vavr.collection.Vector<Term> provided,
            final int remaining) {
        final var parameters = Term.freshNames(remaining, banlist::contains);
        final var arguments = provided.appendAll(parameters.map(Term.Variable::new));
        return parameters.foldRight(build.apply(arguments), Term.Lambda::new);
    }

    private static Term apply(
            final Primitives.Operator op,
            final io.vavr.collection.Vector<Term> ts) {
        return switch (op) {
            case Primitives.Apply _ -> new Term.Application(ts.get(0), ts.get(1));
            case Primitives.StrictApply _ -> new Term.StrictApplication(
                    ts.get(0),
                    ts.get(1),
                    Term.StrictnessSource.USER_SPECIFIED);
            case Primitives.Not _ -> new Term.Not(ts.get(0));
            case Primitives.And _ -> new Term.And(ts.get(0), ts.get(1));
            case Primitives.Or _ -> new Term.Or(ts.get(0), ts.get(1));
            case Primitives.StrictOp1 op1 -> new Term.StrictOp1(op1, ts.get(0));
            case Primitives.StrictOp2 op2 -> new Term.StrictOp2(ts.get(0), op2, ts.get(1));
            case Primitives.StrictOp3 op3 ->
                new Term.StrictOp3(op3, ts.get(0), ts.get(1), ts.get(2));
        };
    }
}
