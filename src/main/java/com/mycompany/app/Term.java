package com.mycompany.app;

import com.mycompany.app.CheckedInteger.Value;
import java.util.function.Predicate;

public sealed interface Term {
    public record Variable(String x) implements Term {
    }

    public record Reference(String name) implements Term {
    }

    public record Lambda(String x, Term t) implements Term {
    }

    public record Let(String x, Term e, Term t) implements Term {
    }

    public record Destructure(String name, io.vavr.collection.Vector<String> xs, Term e, Term t)
            implements
                Term {
    }

    public record Application(Term t1, Term t2) implements Term {
    }

    public record StrictApplication(Term t1, Term t2, StrictnessSource source) implements Term {
    }

    public record Constructor(String name, io.vavr.collection.Vector<Term> ts, int missing)
            implements
                Term {
    }

    public record Operator(Primitives.Operator op) implements Term {
    }

    public record BooleanLiteral(boolean b) implements Term {
    }

    public record IntegerLiteral(Value i) implements Term {
    }

    public record BigIntegerLiteral(MyBigInteger i) implements Term {
    }

    public record StringLiteral(MyString s) implements Term {
    }

    public record IfThenElse(Term t1, Term t2, Term t3) implements Term {
    }

    public record CaseOf(Term s, io.vavr.collection.Vector<Alternative> alternatives)
            implements
                Term {
    }

    public record Alternative(
            String name,
            io.vavr.collection.Vector<String> xs,
            io.vavr.collection.Vector<Term> guards,
            Term t) {
    }

    public record Select(String name, int index, Term t) implements Term {
    }

    public record Not(Term t) implements Term {
    }

    public record And(Term t1, Term t2) implements Term {
    }

    public record Or(Term t1, Term t2) implements Term {
    }

    public record Range(
            io.vavr.control.Option<Term> t1,
            io.vavr.control.Option<Term> t2,
            boolean inclusive) implements Term {
    }

    public record StrictOp1(Primitives.StrictOp1 op, Term t) implements Term {
    }

    public record StrictOp2(Term t1, Primitives.StrictOp2 op, Term t2) implements Term {
    }

    public record StrictOp3(Primitives.StrictOp3 op, Term t1, Term t2, Term t3) implements Term {
    }

    public enum StrictnessSource {
        USER_SPECIFIED, INFERRED
    }

    public record Spine(Term head, io.vavr.collection.Vector<Term> arguments) {
    }

    public default Spine nonStrictSpine() {
        var arguments = io.vavr.collection.Vector.<Term>empty();
        Term head = this;
        while (head instanceof Application(var rator, var rand)) {
            arguments = arguments.prepend(rand);
            head = rator;
        }
        return new Spine(head, arguments);
    }

    public static io.vavr.collection.Vector<String> freshNames(
            final int n,
            final Predicate<String> isTaken) {
        return io.vavr.collection.Vector.tabulate(n, i -> freshen("v" + i, isTaken));
    }

    public static String freshen(final String x, final Predicate<String> isTaken) {
        var y = x;
        while (isTaken.test(y)) {
            y += "'";
        }
        return y;
    }

    public default io.vavr.collection.Set<String> freeVariables() {
        return switch (this) {
            case Variable(var x) -> io.vavr.collection.LinkedHashSet.of(x);
            case Lambda(var x, var t) -> t.freeVariables().remove(x);
            case Let(var x, var e, var t) -> t.freeVariables().remove(x).union(e.freeVariables());
            case Destructure(var _, var xs, var e, var t) ->
                t.freeVariables().removeAll(xs).union(e.freeVariables());
            case Application(var t1, var t2) -> t1.freeVariables().union(t2.freeVariables());
            case StrictApplication(var t1, var t2, var _) ->
                t1.freeVariables().union(t2.freeVariables());
            case Constructor(var _, var ts, var _) -> ts.foldLeft(
                    io.vavr.collection.LinkedHashSet.<String>empty(),
                    (acc, t) -> acc.union(t.freeVariables()));
            case IfThenElse(var t1, var t2, var t3) ->
                t1.freeVariables().union(t2.freeVariables()).union(t3.freeVariables());
            case CaseOf(var s, var alternatives) -> alternatives
                    .foldLeft(s.freeVariables(), (acc, alternative) -> switch (alternative) {
                        case Alternative(_, var xs, var guards, var t) -> acc.union(
                                guards.foldLeft(
                                        t.freeVariables(),
                                        (vars, guard) -> vars.union(guard.freeVariables()))
                                        .removeAll(xs));
                    });
            case Select(var _, var _, var t) -> t.freeVariables();
            case Not(var t) -> t.freeVariables();
            case And(var t1, var t2) -> t1.freeVariables().union(t2.freeVariables());
            case Or(var t1, var t2) -> t1.freeVariables().union(t2.freeVariables());
            case Range(var t1, var t2, var _) -> {
                final var left = t1.map(Term::freeVariables)
                        .getOrElse(io.vavr.collection.LinkedHashSet::empty);
                final var right = t2.map(Term::freeVariables)
                        .getOrElse(io.vavr.collection.LinkedHashSet::empty);
                yield left.union(right);
            }
            case StrictOp1(var _, var t) -> t.freeVariables();
            case StrictOp2(var t1, var _, var t2) -> t1.freeVariables().union(t2.freeVariables());
            case StrictOp3(var _, var t1, var t2, var t3) ->
                t1.freeVariables().union(t2.freeVariables()).union(t3.freeVariables());
            case Operator _,Reference _,BooleanLiteral _,IntegerLiteral _,BigIntegerLiteral _,StringLiteral _ ->
                io.vavr.collection.LinkedHashSet.empty();
        };
    }
}
