package com.mycompany.app;

import com.mycompany.app.Term.*;

public final class Renamer {
    private final io.vavr.collection.Map<String, String> renaming;
    private final io.vavr.collection.Set<String> banlist;

    public Renamer(
            final io.vavr.collection.Map<String, String> renaming,
            final io.vavr.collection.Set<String> banlist) {
        this.renaming = renaming;
        this.banlist = banlist;
    }

    public Renamer(
            final io.vavr.collection.Vector<String> from,
            final io.vavr.collection.Vector<String> to,
            final io.vavr.collection.Set<String> banlist) {
        if (from.size() != to.size()) {
            throw new IllegalStateException("Renaming source and target must be equally sized");
        }
        this.renaming = io.vavr.collection.HashMap.ofEntries(from.zip(to));
        this.banlist = banlist;
    }

    public Term rename(final Term term) {
        return switch (term) {
            case Variable(var x) -> new Variable(renaming.getOrElse(x, x));
            case Lambda(var x, var t) -> {
                final var inner = bind(io.vavr.collection.Vector.of(x));
                yield new Lambda(inner.renaming.get(x).get(), inner.rename(t));
            }
            case Let(var x, var e, var t) -> {
                final var inner = bind(io.vavr.collection.Vector.of(x));
                yield new Let(inner.renaming.get(x).get(), rename(e), inner.rename(t));
            }
            case Destructure(var name, var xs, var e, var t) -> {
                final var inner = bind(xs);
                yield new Destructure(
                        name,
                        xs.map(x -> inner.renaming.get(x).get()),
                        rename(e),
                        inner.rename(t));
            }
            case Application(var t1, var t2) -> new Application(rename(t1), rename(t2));
            case StrictApplication(var t1, var t2, var source) ->
                new StrictApplication(rename(t1), rename(t2), source);
            case Constructor(var name, var ts, var missing) ->
                new Constructor(name, ts.map(this::rename), missing);
            case IfThenElse(var t1, var t2, var t3) ->
                new IfThenElse(rename(t1), rename(t2), rename(t3));
            case CaseOf(var s, var alternatives) ->
                new CaseOf(rename(s), alternatives.map(this::renameAlternative));
            case Select(var name, var index, var t) -> new Select(name, index, rename(t));
            case Not(var t) -> new Not(rename(t));
            case And(var t1, var t2) -> new And(rename(t1), rename(t2));
            case Or(var t1, var t2) -> new Or(rename(t1), rename(t2));
            case Range(var t1, var t2, var inclusive) ->
                new Range(t1.map(this::rename), t2.map(this::rename), inclusive);
            case StrictOp1(var op, var t) -> new StrictOp1(op, rename(t));
            case StrictOp2(var t1, var op, var t2) -> new StrictOp2(rename(t1), op, rename(t2));
            case StrictOp3(var op, var t1, var t2, var t3) ->
                new StrictOp3(op, rename(t1), rename(t2), rename(t3));
            case Operator _,Reference _,BooleanLiteral _,IntegerLiteral _,BigIntegerLiteral _,StringLiteral _ ->
                term;
        };
    }

    private Alternative renameAlternative(final Alternative alternative) {
        final var inner = bind(alternative.xs());
        return new Alternative(
                alternative.name(),
                alternative.xs().map(x -> inner.renaming.get(x).get()),
                alternative.guards().map(inner::rename),
                inner.rename(alternative.t()));
    }

    private Renamer bind(final io.vavr.collection.Vector<String> xs) {
        var myRenaming = renaming;
        var myBanlist = banlist;
        for (final var x : xs) {
            final var y = Term.freshen(x, myBanlist::contains);
            myRenaming = myRenaming.put(x, y);
            myBanlist = myBanlist.add(y);
        }
        return new Renamer(myRenaming, myBanlist);
    }
}
