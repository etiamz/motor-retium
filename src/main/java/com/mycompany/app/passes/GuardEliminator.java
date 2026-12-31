package com.mycompany.app.passes;

import com.mycompany.app.Program;
import com.mycompany.app.Renamer;
import com.mycompany.app.Term;

public final class GuardEliminator {
    private final io.vavr.collection.Set<String> banlist;

    public GuardEliminator() {
        this(io.vavr.collection.HashSet.empty());
    }

    private GuardEliminator(final io.vavr.collection.Set<String> banlist) {
        this.banlist = banlist;
    }

    // Transformes all `when`-guards into if-then-else expressions: same-constructor case-groups of
    // the form `C x1 ... xN when b1, ..., bK -> t1; ...; C z1 ... zN -> tN` become single
    // case-statements of the form `C f1 ... fN -> if (b1 && (... && bK))[f1/x1, ..., fN/xN] then
    // t1[f1/x1, ..., fN/xN] else if ... else tN[f1/z1, ..., fN/zN]`, where `f1 ... fN` are fresh
    // variables not occurring anywhere else.
    public Program eliminate(final Program program) {
        return switch (program) {
            case Program(var main, var definitions) ->
                new Program(eliminate(main), definitions.mapValues(this::eliminate));
        };
    }

    public Term eliminate(final Term term) {
        return switch (term) {
            case Term.Lambda(var x, var t) ->
                new Term.Lambda(x, bind(io.vavr.collection.Vector.of(x)).eliminate(t));
            case Term.Let(var x, var e, var t) ->
                new Term.Let(x, eliminate(e), bind(io.vavr.collection.Vector.of(x)).eliminate(t));
            case Term.Destructure(var name, var xs, var e, var t) ->
                new Term.Destructure(name, xs, eliminate(e), bind(xs).eliminate(t));
            case Term.Application(var t1, var t2) ->
                new Term.Application(eliminate(t1), eliminate(t2));
            case Term.StrictApplication(var t1, var t2, var source) ->
                new Term.StrictApplication(eliminate(t1), eliminate(t2), source);
            case Term.Constructor(var name, var ts, var missing) ->
                new Term.Constructor(name, ts.map(this::eliminate), missing);
            case Term.CaseOf(var s, var alternatives) -> new Term.CaseOf(
                    eliminate(s),
                    alternatives.map(this::eliminateAlternative)
                            .transform(GuardEliminator::groupAlternatives)
                            .map(this::renameAlternativesInGroup)
                            .map(GuardEliminator::foldGroup));
            case Term.IfThenElse(var t1, var t2, var t3) ->
                new Term.IfThenElse(eliminate(t1), eliminate(t2), eliminate(t3));
            case Term.Select(var name, var index, var t) ->
                new Term.Select(name, index, eliminate(t));
            case Term.Not(var t) -> new Term.Not(eliminate(t));
            case Term.And(var t1, var t2) -> new Term.And(eliminate(t1), eliminate(t2));
            case Term.Or(var t1, var t2) -> new Term.Or(eliminate(t1), eliminate(t2));
            case Term.Range(var t1, var t2, var inclusive) ->
                new Term.Range(t1.map(this::eliminate), t2.map(this::eliminate), inclusive);
            case Term.StrictOp1(var op, var t) -> new Term.StrictOp1(op, eliminate(t));
            case Term.StrictOp2(var t1, var op, var t2) ->
                new Term.StrictOp2(eliminate(t1), op, eliminate(t2));
            case Term.StrictOp3(var op, var t1, var t2, var t3) ->
                new Term.StrictOp3(op, eliminate(t1), eliminate(t2), eliminate(t3));
            case Term.Variable _,Term.Operator _,Term.Reference _,Term.BooleanLiteral _,Term.IntegerLiteral _,Term.BigIntegerLiteral _,Term.StringLiteral _ ->
                term;
        };
    }

    private Term.Alternative eliminateAlternative(final Term.Alternative alternative) {
        final var inner = bind(alternative.xs());
        return new Term.Alternative(
                alternative.name(),
                alternative.xs(),
                alternative.guards().map(inner::eliminate),
                inner.eliminate(alternative.t()));
    }

    private GuardEliminator bind(final io.vavr.collection.Vector<String> xs) {
        return new GuardEliminator(banlist.addAll(xs));
    }

    // Groups the alternatives by constructor name, preserving the relative order of both the groups
    // & the order of alternatives within each group.
    private static io.vavr.collection.Vector<io.vavr.collection.Vector<Term.Alternative>> groupAlternatives(
            final io.vavr.collection.Vector<Term.Alternative> alternatives) {
        final var groups = alternatives.groupBy(Term.Alternative::name).values().toVector();
        for (final var group : groups) {
            final var representative = group.head();
            final var branches = group.init();
            final var fallback = group.last();
            final var name = representative.name();
            if (branches.exists(alternative -> alternative.guards().isEmpty())) {
                throw new IllegalStateException(
                        String.format("Unreachable case(s) in the group `%s`", name));
            }
            if (!fallback.guards().isEmpty()) {
                throw new IllegalStateException(
                        String.format("No fallback case in the group `%s`", name));
            }
        }
        return groups;
    }

    // Unifies all the variable names in the provided case patterns; the fresh variable names will
    // constitute the new pattern.
    private io.vavr.collection.Vector<Term.Alternative> renameAlternativesInGroup(
            final io.vavr.collection.Vector<Term.Alternative> group) {
        if (group.isEmpty()) {
            throw new IllegalStateException("Case group must be non-empty");
        }
        if (group.size() == 1) {
            return group;
        }
        final var representative = group.head();
        final var ys = Term.freshNames(representative.xs().size(), banlist::contains);
        final var myBanlist = banlist.addAll(ys);
        return group.map(alternative -> switch (alternative) {
            case Term.Alternative(var name, var xs, var guards, var t) -> new Term.Alternative(
                    name,
                    ys,
                    guards.map(new Renamer(xs, ys, myBanlist)::rename),
                    new Renamer(xs, ys, myBanlist).rename(t));
        });
    }

    // Once the pattern variables in the group are renamed, fold the group into a single alternative
    // with an if-then-else body.
    private static Term.Alternative foldGroup(
            final io.vavr.collection.Vector<Term.Alternative> group) {
        if (group.isEmpty()) {
            throw new IllegalStateException("Case group must be non-empty");
        }
        final var branches = group.init();
        final var fallback = group.last();
        final var name = fallback.name();
        final var parameters = fallback.xs();
        if (!fallback.guards().isEmpty()) { // checked in `groupAlternatives`
            throw new IllegalStateException("Fallback case must have no guards");
        }
        final var body = branches.foldRight(
                fallback.t(),
                (alternative, rest) -> new Term.IfThenElse(
                        foldGuards(alternative.guards()),
                        alternative.t(),
                        rest));
        return new Term.Alternative(name, parameters, io.vavr.collection.Vector.empty(), body);
    }

    private static Term foldGuards(final io.vavr.collection.Vector<Term> guards) {
        if (guards.isEmpty()) { // checked in `groupAlternatives`
            throw new IllegalStateException("Guard list must be non-empty");
        }
        // Using Haskell's `infixr 3` association.
        return guards.reduceRight(Term.And::new);
    }
}
