package com.mycompany.app;

import static com.mycompany.app.Primitives.StrictOp2.*;

import com.mycompany.app.CheckedInteger.IntegerTy;
import com.mycompany.app.grammar.MotorBaseVisitor;
import com.mycompany.app.grammar.MotorLexer;
import com.mycompany.app.grammar.MotorParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.antlr.v4.runtime.tree.Trees;
import org.apache.commons.text.StringEscapeUtils;

public final class Parser {
    private static final Map<String, Primitives.Operator> UNARY_OPS = Map.ofEntries(
            Map.entry("not", new Primitives.Not()),
            Map.entry("$show", Primitives.StrictOp1.STRING_OF),
            Map.entry("$chr", Primitives.StrictOp1.STRING_OF_CHARACTER),
            Map.entry("negate", Primitives.StrictOp1.NEGATE),
            Map.entry("$signum", Primitives.StrictOp1.SIGNUM),
            Map.entry("$abs", Primitives.StrictOp1.ABS),
            Map.entry("$ffs", Primitives.StrictOp1.FFS),
            Map.entry("$clz", Primitives.StrictOp1.CLZ),
            Map.entry("$ctz", Primitives.StrictOp1.CTZ),
            Map.entry("$clrsb", Primitives.StrictOp1.CLRSB),
            Map.entry("$popcount", Primitives.StrictOp1.POPCOUNT),
            Map.entry("$parity", Primitives.StrictOp1.PARITY),
            Map.entry("$length", Primitives.StrictOp1.LENGTH),
            Map.entry("$panic", Primitives.StrictOp1.PANIC),
            Map.entry("$hash", Primitives.StrictOp1.HASH));

    private static final Map<String, Primitives.Operator> BINARY_OPS = Map.ofEntries(
            Map.entry("$", new Primitives.Apply()),
            Map.entry("$!", new Primitives.StrictApply()),
            Map.entry("&&", new Primitives.And()),
            Map.entry("||", new Primitives.Or()),
            Map.entry("+", Primitives.StrictOp2.ADD),
            Map.entry("-", Primitives.StrictOp2.SUBTRACT),
            Map.entry("*", Primitives.StrictOp2.MULTIPLY),
            Map.entry("/", Primitives.StrictOp2.DIVIDE),
            Map.entry("%", Primitives.StrictOp2.REMAINDER),
            Map.entry("|", Primitives.StrictOp2.STRICT_OR),
            Map.entry("&", Primitives.StrictOp2.STRICT_AND),
            Map.entry("^", Primitives.StrictOp2.STRICT_XOR),
            Map.entry("<<", Primitives.StrictOp2.SHIFT_LEFT),
            Map.entry(">>", Primitives.StrictOp2.SHIFT_RIGHT),
            Map.entry("==", Primitives.StrictOp2.EQUALS),
            Map.entry("!=", Primitives.StrictOp2.NOT_EQUALS),
            Map.entry("<", Primitives.StrictOp2.LESS),
            Map.entry("<=", Primitives.StrictOp2.LESS_OR_EQUALS),
            Map.entry(">", Primitives.StrictOp2.GREATER),
            Map.entry(">=", Primitives.StrictOp2.GREATER_OR_EQUALS),
            Map.entry("$min", Primitives.StrictOp2.MIN),
            Map.entry("$max", Primitives.StrictOp2.MAX),
            Map.entry("$oftype", Primitives.StrictOp2.OFTYPE),
            Map.entry("@", Primitives.StrictOp2.INDEX),
            Map.entry("@@", Primitives.StrictOp2.SLICE),
            Map.entry("++", Primitives.StrictOp2.PLUS_PLUS),
            Map.entry("$strcmp", Primitives.StrictOp2.STRCMP),
            Map.entry("$strchr", Primitives.StrictOp2.STRCHR),
            Map.entry("$strrchr", Primitives.StrictOp2.STRRCHR),
            Map.entry("$strstr", Primitives.StrictOp2.STRSTR),
            Map.entry("$strspn", Primitives.StrictOp2.STRSPN),
            Map.entry("$strcspn", Primitives.StrictOp2.STRCSPN),
            Map.entry("$strpbrk", Primitives.StrictOp2.STRPBRK),
            Map.entry("$startswith", Primitives.StrictOp2.STARTSWITH),
            Map.entry("$endswith", Primitives.StrictOp2.ENDSWITH),
            Map.entry("$make8", Primitives.StrictOp2.MAKE8),
            Map.entry("$make16", Primitives.StrictOp2.MAKE16),
            Map.entry("$make32", Primitives.StrictOp2.MAKE32),
            Map.entry("$make64", Primitives.StrictOp2.MAKE64),
            Map.entry("$prepend8", Primitives.StrictOp2.PREPEND8),
            Map.entry("$prepend16", Primitives.StrictOp2.PREPEND16),
            Map.entry("$prepend32", Primitives.StrictOp2.PREPEND32),
            Map.entry("$prepend64", Primitives.StrictOp2.PREPEND64),
            Map.entry("$append8", Primitives.StrictOp2.APPEND8),
            Map.entry("$append16", Primitives.StrictOp2.APPEND16),
            Map.entry("$append32", Primitives.StrictOp2.APPEND32),
            Map.entry("$append64", Primitives.StrictOp2.APPEND64),
            Map.entry("$remove8", Primitives.StrictOp2.REMOVE8),
            Map.entry("$remove16", Primitives.StrictOp2.REMOVE16),
            Map.entry("$remove32", Primitives.StrictOp2.REMOVE32),
            Map.entry("$remove64", Primitives.StrictOp2.REMOVE64),
            Map.entry("$read8", Primitives.StrictOp2.READ8),
            Map.entry("$read16", Primitives.StrictOp2.READ16),
            Map.entry("$read32", Primitives.StrictOp2.READ32),
            Map.entry("$read64", Primitives.StrictOp2.READ64),
            Map.entry("$find8", Primitives.StrictOp2.FIND8),
            Map.entry("$find16", Primitives.StrictOp2.FIND16),
            Map.entry("$find32", Primitives.StrictOp2.FIND32),
            Map.entry("$find64", Primitives.StrictOp2.FIND64),
            Map.entry("$rfind8", Primitives.StrictOp2.RFIND8),
            Map.entry("$rfind16", Primitives.StrictOp2.RFIND16),
            Map.entry("$rfind32", Primitives.StrictOp2.RFIND32),
            Map.entry("$rfind64", Primitives.StrictOp2.RFIND64));

    private static final Map<String, Primitives.Operator> TERNARY_OPS = Map.ofEntries(
            Map.entry("$update8", Primitives.StrictOp3.UPDATE8),
            Map.entry("$update16", Primitives.StrictOp3.UPDATE16),
            Map.entry("$update32", Primitives.StrictOp3.UPDATE32),
            Map.entry("$update64", Primitives.StrictOp3.UPDATE64),
            Map.entry("$insert8", Primitives.StrictOp3.INSERT8),
            Map.entry("$insert16", Primitives.StrictOp3.INSERT16),
            Map.entry("$insert32", Primitives.StrictOp3.INSERT32),
            Map.entry("$insert64", Primitives.StrictOp3.INSERT64));

    private static final Set<Class<?>> RANGE_CONTEXTS = Set.of(
            MotorParser.RangeTermContext.class,
            MotorParser.InclusiveRangeTermContext.class,
            MotorParser.RangeFromTermContext.class,
            MotorParser.RangeToTermContext.class,
            MotorParser.InclusiveRangeToTermContext.class,
            MotorParser.RangeFullTermContext.class);

    private static final Map<String, IntegerTy> INTEGER_TYPES = Map.ofEntries(
            Map.entry("u8", IntegerTy.U8),
            Map.entry("u16", IntegerTy.U16),
            Map.entry("u32", IntegerTy.U32),
            Map.entry("u64", IntegerTy.U64),
            Map.entry("i8", IntegerTy.I8),
            Map.entry("i16", IntegerTy.I16),
            Map.entry("i32", IntegerTy.I32),
            Map.entry("i64", IntegerTy.I64));

    private Parser() {
    }

    public static Program parse(final String filename, final String source) {
        final MotorLexer lexer = new MotorLexer(CharStreams.fromString(source));
        final var listener = new ThrowingErrorListener(filename);
        lexer.removeErrorListeners();
        lexer.addErrorListener(listener);
        final CommonTokenStream tokens = new CommonTokenStream(lexer);
        final MotorParser parser = new MotorParser(tokens);
        parser.removeErrorListeners();
        parser.addErrorListener(listener);
        final var builder = new Builder(filename);
        final var main = builder.visit(parser.program());
        return new Program(main, io.vavr.collection.LinkedHashMap.ofAll(builder.definitions));
    }

    private static final class ThrowingErrorListener extends BaseErrorListener {
        private final String filename;

        private ThrowingErrorListener(final String filename) {
            this.filename = filename;
        }

        @Override
        public void syntaxError(
                final Recognizer<?, ?> recognizer,
                final Object offendingSymbol,
                final int line,
                final int charPositionInLine,
                final String msg,
                final RecognitionException e) {
            throw error(filename, line, charPositionInLine, "%s", msg);
        }
    }

    private static SyntaxError error(
            final String filename,
            final ParserRuleContext ctx,
            final String format,
            final Object... arguments) {
        return error(
                filename,
                ctx.getStart().getLine(),
                ctx.getStart().getCharPositionInLine(),
                format,
                arguments);
    }

    private static SyntaxError error(
            final String filename,
            final int line,
            final int charPositionInLine,
            final String format,
            final Object... arguments) {
        return new SyntaxError(
                String.format(
                        "%s:%d:%d: %s",
                        filename,
                        line,
                        charPositionInLine + 1,
                        String.format(format, arguments)));
    }

    private static final class Builder extends MotorBaseVisitor<Term> {
        private final String filename;
        private final Map<String, Term> definitions = new LinkedHashMap<>();
        private final Map<String, Integer> arities = new LinkedHashMap<>();
        private final Set<String> globals = new LinkedHashSet<>();
        private final List<String> bound = new ArrayList<>();

        private Builder(final String filename) {
            this.filename = filename;
        }

        private void push(final String x) {
            bound.add(x);
        }

        private void pop(final String x) {
            bound.remove(x);
        }

        @Override
        public Term visitProgram(final MotorParser.ProgramContext ctx) {
            checkDataDeclarations(ctx.dataDeclaration());
            for (final var d : ctx.definition()) {
                final String dName = d.SYMBOL(0).getText();
                if (dName.equals("_")) {
                    throw error(filename, d, "`_` cannot be a definition name");
                }
                if (!globals.add(dName)) {
                    throw error(filename, d, "Found a duplicate definition: `%s`", dName);
                }
            }
            for (final var d : ctx.definition()) {
                final String dName = d.SYMBOL(0).getText();
                final var parameters = d.SYMBOL().subList(1, d.SYMBOL().size());
                final List<String> parameterNames = bindingNames(d, parameters);
                checkDefinitionParameters(d, parameterNames);
                parameterNames.forEach(this::push);
                Term body = visit(d.term());
                parameterNames.forEach(this::pop);
                for (final var x : parameterNames.reversed()) {
                    body = new Term.Lambda(x, body);
                }
                definitions.put(dName, body);
            }
            if (!globals.contains("main")) {
                throw new SyntaxError("No `main` top-level definition");
            }
            return new Term.Reference("main");
        }

        private void checkDataDeclarations(
                final List<MotorParser.DataDeclarationContext> declarations) {
            final var datatypes = new LinkedHashSet<String>();
            for (final var d : declarations) {
                final String dName = d.CONSTRUCTOR().getText();
                if (!datatypes.add(dName)) {
                    throw error(filename, d, "Found a duplicate `data` declaration: `%s`", dName);
                }
            }
            for (final var d : declarations) {
                final var parameters = new LinkedHashSet<String>();
                for (final var p : d.SYMBOL()) {
                    final String pName = p.getText();
                    if (pName.equals("_")) {
                        throw error(filename, d, "`_` cannot be a type variable");
                    }
                    if (!parameters.add(pName)) {
                        throw error(filename, d, "Found a duplicate `data` parameter: `%s`", pName);
                    }
                }
                for (final var c : d.constructorDeclaration()) {
                    final String cName = c.CONSTRUCTOR().getText();
                    if (arities.containsKey(cName)) {
                        throw error(
                                filename,
                                c,
                                "Found a duplicate constructor declaration: `%s`",
                                cName);
                    }
                    for (final var v : freeVariables(c)) {
                        if (v.equals("_")) {
                            throw error(filename, c, "`_` cannot be a type variable");
                        }
                        if (!parameters.contains(v)) {
                            throw error(filename, c, "Type variable not declared: `%s`", v);
                        }
                    }
                    for (final var node : Trees.findAllTokenNodes(c, MotorLexer.CONSTRUCTOR)) {
                        final String tyName = node.getText();
                        if (node != c.CONSTRUCTOR() && !datatypes.contains(tyName)) {
                            throw error(filename, c, "Datatype not declared: `%s`", tyName);
                        }
                    }
                    arities.put(cName, c.typeAtom().size());
                }
            }
        }

        @Override
        public Term visitIndexingTerm(final MotorParser.IndexingTermContext ctx) {
            final var op = switch (ctx.op.getText()) {
                case "@" -> INDEX;
                case "@@" -> SLICE;
                default -> throw unknownOperator(ctx.op);
            };
            return new Term.StrictOp2(visit(ctx.term(0)), op, visit(ctx.term(1)));
        }

        @Override
        public Term visitMultiplicativeTerm(final MotorParser.MultiplicativeTermContext ctx) {
            final var op = switch (ctx.op.getText()) {
                case "*" -> MULTIPLY;
                case "/" -> DIVIDE;
                case "%" -> REMAINDER;
                default -> throw unknownOperator(ctx.op);
            };
            return new Term.StrictOp2(visit(ctx.term(0)), op, visit(ctx.term(1)));
        }

        @Override
        public Term visitAdditiveTerm(final MotorParser.AdditiveTermContext ctx) {
            final var op = switch (ctx.op.getText()) {
                case "+" -> ADD;
                case "-" -> SUBTRACT;
                default -> throw unknownOperator(ctx.op);
            };
            return new Term.StrictOp2(visit(ctx.term(0)), op, visit(ctx.term(1)));
        }

        @Override
        public Term visitShiftTerm(final MotorParser.ShiftTermContext ctx) {
            final var op = switch (ctx.op.getText()) {
                case "<<" -> SHIFT_LEFT;
                case ">>" -> SHIFT_RIGHT;
                default -> throw unknownOperator(ctx.op);
            };
            return new Term.StrictOp2(visit(ctx.term(0)), op, visit(ctx.term(1)));
        }

        @Override
        public Term visitStrictAndTerm(final MotorParser.StrictAndTermContext ctx) {
            return new Term.StrictOp2(visit(ctx.term(0)), STRICT_AND, visit(ctx.term(1)));
        }

        @Override
        public Term visitStrictXorTerm(final MotorParser.StrictXorTermContext ctx) {
            return new Term.StrictOp2(visit(ctx.term(0)), STRICT_XOR, visit(ctx.term(1)));
        }

        @Override
        public Term visitStrictOrTerm(final MotorParser.StrictOrTermContext ctx) {
            return new Term.StrictOp2(visit(ctx.term(0)), STRICT_OR, visit(ctx.term(1)));
        }

        @Override
        public Term visitConcatenationTerm(final MotorParser.ConcatenationTermContext ctx) {
            return new Term.StrictOp2(visit(ctx.term(0)), PLUS_PLUS, visit(ctx.term(1)));
        }

        @Override
        public Term visitComparisonTerm(final MotorParser.ComparisonTermContext ctx) {
            for (final var t : ctx.term()) {
                if (t instanceof MotorParser.ComparisonTermContext) {
                    throw error(filename, ctx, "Chained comparisons require parentheses");
                }
            }
            final var op = switch (ctx.op.getText()) {
                case "==" -> EQUALS;
                case "!=" -> NOT_EQUALS;
                case "<" -> LESS;
                case "<=" -> LESS_OR_EQUALS;
                case ">" -> GREATER;
                case ">=" -> GREATER_OR_EQUALS;
                default -> throw unknownOperator(ctx.op);
            };
            return new Term.StrictOp2(visit(ctx.term(0)), op, visit(ctx.term(1)));
        }

        @Override
        public Term visitConjunctionTerm(final MotorParser.ConjunctionTermContext ctx) {
            return new Term.And(visit(ctx.term(0)), visit(ctx.term(1)));
        }

        @Override
        public Term visitDisjunctionTerm(final MotorParser.DisjunctionTermContext ctx) {
            return new Term.Or(visit(ctx.term(0)), visit(ctx.term(1)));
        }

        @Override
        public Term visitRangeTerm(final MotorParser.RangeTermContext ctx) {
            ctx.term().forEach(this::checkNotRange);
            final boolean inclusive = false;
            return new Term.Range(
                    io.vavr.control.Option.some(visit(ctx.term(0))),
                    io.vavr.control.Option.some(visit(ctx.term(1))),
                    inclusive);
        }

        @Override
        public Term visitInclusiveRangeTerm(final MotorParser.InclusiveRangeTermContext ctx) {
            ctx.term().forEach(this::checkNotRange);
            final boolean inclusive = true;
            return new Term.Range(
                    io.vavr.control.Option.some(visit(ctx.term(0))),
                    io.vavr.control.Option.some(visit(ctx.term(1))),
                    inclusive);
        }

        @Override
        public Term visitRangeFromTerm(final MotorParser.RangeFromTermContext ctx) {
            checkNotRange(ctx.term());
            final boolean inclusive = false;
            return new Term.Range(
                    io.vavr.control.Option.some(visit(ctx.term())),
                    io.vavr.control.Option.none(),
                    inclusive);
        }

        @Override
        public Term visitRangeToTerm(final MotorParser.RangeToTermContext ctx) {
            checkNotRange(ctx.term());
            final boolean inclusive = false;
            return new Term.Range(
                    io.vavr.control.Option.none(),
                    io.vavr.control.Option.some(visit(ctx.term())),
                    inclusive);
        }

        @Override
        public Term visitInclusiveRangeToTerm(final MotorParser.InclusiveRangeToTermContext ctx) {
            checkNotRange(ctx.term());
            final boolean inclusive = true;
            return new Term.Range(
                    io.vavr.control.Option.none(),
                    io.vavr.control.Option.some(visit(ctx.term())),
                    inclusive);
        }

        @Override
        public Term visitRangeFullTerm(final MotorParser.RangeFullTermContext ctx) {
            final boolean inclusive = false;
            return new Term.Range(
                    io.vavr.control.Option.none(),
                    io.vavr.control.Option.none(),
                    inclusive);
        }

        @Override
        public Term visitApplyOpTerm(final MotorParser.ApplyOpTermContext ctx) {
            final Term t1 = visit(ctx.term(0)), t2 = visit(ctx.term(1));
            return switch (ctx.op.getText()) {
                case "$" -> new Term.Application(t1, t2);
                case "$!" ->
                    new Term.StrictApplication(t1, t2, Term.StrictnessSource.USER_SPECIFIED);
                default -> throw unknownOperator(ctx.op);
            };
        }

        @Override
        public Term visitCompositionTerm(final MotorParser.CompositionTermContext ctx) {
            final Term f = visit(ctx.term(0));
            final Term g = visit(ctx.term(1));
            final var banlist = f.freeVariables().union(g.freeVariables());
            final var v = Term.freshen("v", banlist::contains);
            return new Term.Lambda(
                    v,
                    new Term.Application(f, new Term.Application(g, new Term.Variable(v))));
        }

        @Override
        public Term visitLambdaTerm(final MotorParser.LambdaTermContext ctx) {
            final var parameters = ctx.lambdaParameter();
            final var symbols = new ArrayList<TerminalNode>();
            for (final var p : parameters) {
                if (p.CONSTRUCTOR() != null) {
                    checkArity(p, p.CONSTRUCTOR().getText(), p.SYMBOL().size());
                }
                symbols.addAll(p.SYMBOL());
            }
            final var parameterNames = bindingNames(ctx, symbols);
            final var seen = new LinkedHashSet<String>();
            for (final var x : parameterNames) {
                if (!seen.add(x)) {
                    throw error(
                            filename,
                            ctx,
                            "Found a duplicate parameter in the lambda function: `%s`",
                            x);
                }
            }
            parameterNames.forEach(this::push);
            Term result = visit(ctx.term());
            parameterNames.forEach(this::pop);
            int end = parameterNames.size();
            for (final var p : parameters.reversed()) {
                final int start = end - p.SYMBOL().size();
                final var xs = parameterNames.subList(start, end);
                end = start;
                if (p.CONSTRUCTOR() == null) {
                    result = new Term.Lambda(xs.getFirst(), result);
                } else {
                    final var v = Term.freshen("v", result.freeVariables()::contains);
                    final var alternative = new Term.Alternative(
                            p.CONSTRUCTOR().getText(),
                            io.vavr.collection.Vector.ofAll(xs),
                            io.vavr.collection.Vector.empty(),
                            result);
                    result = new Term.Lambda(
                            v,
                            new Term.CaseOf(
                                    new Term.Variable(v),
                                    io.vavr.collection.Vector.of(alternative)));
                }
            }
            return result;
        }

        @Override
        public Term visitLetTerm(final MotorParser.LetTermContext ctx) {
            final var definition = ctx.definition();
            final var names = bindingNames(ctx, definition.SYMBOL());
            final var x = names.getFirst();
            final var parameters = names.subList(1, names.size());
            checkDefinitionParameters(definition, parameters);
            push(x);
            parameters.forEach(this::push);
            Term t1 = visit(definition.term());
            parameters.forEach(this::pop);
            for (final var p : parameters.reversed()) {
                t1 = new Term.Lambda(p, t1);
            }
            checkNonRecursiveRhs(ctx, List.of(x), t1);
            final var t2 = visit(ctx.term());
            pop(x);
            return new Term.Let(x, t1, t2);
        }

        @Override
        public Term visitCaseLetTerm(final MotorParser.CaseLetTermContext ctx) {
            final var name = ctx.CONSTRUCTOR().getText();
            final var parameters = ctx.SYMBOL();
            final var xs = bindingNames(ctx, parameters);
            final var seen = new LinkedHashSet<String>();
            for (final var x : xs) {
                if (!seen.add(x)) {
                    throw error(
                            filename,
                            ctx,
                            "Found a duplicate variable in the `let`-pattern: `%s`",
                            x);
                }
            }
            checkArity(ctx, name, parameters.size());
            xs.forEach(this::push);
            final var s = visit(ctx.term(0));
            checkNonRecursiveRhs(ctx, xs, s);
            final var continuation = visit(ctx.term(1));
            xs.forEach(this::pop);
            return new Term.Destructure(name, io.vavr.collection.Vector.ofAll(xs), s, continuation);
        }

        @Override
        public Term visitIfThenElseTerm(final MotorParser.IfThenElseTermContext ctx) {
            final var t1 = ctx.term(0);
            final var t2 = ctx.term(1);
            final var t3 = ctx.term(2);
            return new Term.IfThenElse(visit(t1), visit(t2), visit(t3));
        }

        @Override
        public Term visitCaseTerm(final MotorParser.CaseTermContext ctx) {
            for (int i = 0; i < ctx.case_().size(); i++) {
                final var myCase = ctx.case_(i);
                final var name = myCase.CONSTRUCTOR().getText();
                final var prefix = ctx.case_().subList(0, i);
                final var suffix = ctx.case_().subList(i + 1, ctx.case_().size());
                final Predicate<MotorParser.CaseContext> isFallback = c -> c.term().size() == 1
                        && c.CONSTRUCTOR().getText().equals(name);
                if (prefix.stream().anyMatch(isFallback)) {
                    throw error(
                            filename,
                            myCase,
                            "Found a provably unreachable case for `%s`",
                            name);
                }
                if (myCase.term().size() > 1 && suffix.stream().noneMatch(isFallback)) {
                    throw error(filename, myCase, "No fallback case for `%s` is provided", name);
                }
            }
            final var s = visit(ctx.term());
            final var alternatives = ctx.case_().stream().map(myCase -> {
                final var parameters = myCase.SYMBOL();
                final var xs = bindingNames(myCase, parameters);
                final var seen = new LinkedHashSet<String>();
                for (final var x : xs) {
                    if (!seen.add(x)) {
                        throw error(
                                filename,
                                myCase,
                                "Found a duplicate variable in a case pattern: `%s`",
                                x);
                    }
                }
                final var name = myCase.CONSTRUCTOR().getText();
                checkArity(myCase, name, parameters.size());
                final var terms = myCase.term();
                xs.forEach(this::push);
                final var guards = terms.subList(0, terms.size() - 1)
                        .stream()
                        .map(this::visit)
                        .collect(io.vavr.collection.Vector.collector());
                final var t = visit(terms.getLast());
                xs.forEach(this::pop);
                return new Term.Alternative(name, io.vavr.collection.Vector.ofAll(xs), guards, t);
            }).collect(io.vavr.collection.Vector.collector());
            return new Term.CaseOf(s, alternatives);
        }

        @Override
        public Term visitApplicationTerm(final MotorParser.ApplicationTermContext ctx) {
            return visit(ctx.application());
        }

        @Override
        public Term visitApplyTerm(final MotorParser.ApplyTermContext ctx) {
            return new Term.Application(visit(ctx.application()), visit(ctx.atom()));
        }

        @Override
        public Term visitAtomTerm(final MotorParser.AtomTermContext ctx) {
            return visit(ctx.atom());
        }

        @Override
        public Term visitOperatorTerm(final MotorParser.OperatorTermContext ctx) {
            return operatorOf(ctx.op2().getStart());
        }

        @Override
        public Term visitGroupTerm(final MotorParser.GroupTermContext ctx) {
            return visit(ctx.term());
        }

        @Override
        public Term visitOp1Term(final MotorParser.Op1TermContext ctx) {
            return operatorOf(ctx.op1().getStart());
        }

        @Override
        public Term visitIntrinsicTerm(final MotorParser.IntrinsicTermContext ctx) {
            return operatorOf(ctx.intrinsic().getStart());
        }

        @Override
        public Term visitConstructorTerm(final MotorParser.ConstructorTermContext ctx) {
            final var name = ctx.CONSTRUCTOR().getText();
            final var arity = arities.get(name);
            if (arity == null) {
                throw error(filename, ctx, "Constructor not declared: `%s`", name);
            }
            return new Term.Constructor(name, io.vavr.collection.Vector.empty(), arity);
        }

        @Override
        public Term visitTrueTerm(final MotorParser.TrueTermContext ctx) {
            return new Term.BooleanLiteral(true);
        }

        @Override
        public Term visitFalseTerm(final MotorParser.FalseTermContext ctx) {
            return new Term.BooleanLiteral(false);
        }

        @Override
        public Term visitIntegerTerm(final MotorParser.IntegerTermContext ctx) {
            final var text = ctx.INTEGER_LITERAL().getText();
            for (final var entry : INTEGER_TYPES.entrySet()) {
                final var suffix = entry.getKey();
                if (text.endsWith(suffix)) {
                    final var i = text.substring(0, text.length() - suffix.length());
                    try {
                        return new Term.IntegerLiteral(entry.getValue().parse(i));
                    } catch (final CheckedInteger.OutOfRange e) {
                        throw error(filename, ctx, "`%s` is out of range", text);
                    }
                }
            }
            throw new IllegalStateException(
                    String.format(
                            "Unrecognized integer literal: `%s`",
                            StringEscapeUtils.escapeJava(text)));
        }

        @Override
        public Term visitBigIntegerTerm(final MotorParser.BigIntegerTermContext ctx) {
            final var text = ctx.BIG_INTEGER_LITERAL().getText();
            final var suffix = "bigint";
            if (!text.endsWith(suffix)) {
                throw new IllegalStateException(
                        String.format(
                                "Unrecognized big-integer literal: `%s`",
                                StringEscapeUtils.escapeJava(text)));
            }
            final var i = text.substring(0, text.length() - suffix.length());
            try {
                return new Term.BigIntegerLiteral(MyBigInteger.parse(i));
            } catch (final MyBigInteger.OutOfRange e) {
                throw error(filename, ctx, "`%s` is out of range", text);
            }
        }

        @Override
        public Term visitCharacterTerm(final MotorParser.CharacterTermContext ctx) {
            final String text = ctx.CHARACTER().getText();
            final int code = MyString.unescapeCharacter(text.substring(1, text.length() - 1));
            return new Term.IntegerLiteral(IntegerTy.U8.of(code));
        }

        @Override
        public Term visitStringTerm(final MotorParser.StringTermContext ctx) {
            final String text = ctx.STRING().getText();
            final MyString s = MyString.unescape(text.substring(1, text.length() - 1));
            return new Term.StringLiteral(s);
        }

        @Override
        public Term visitVariableTerm(final MotorParser.VariableTermContext ctx) {
            final var x = ctx.SYMBOL().getText();
            if (bound.contains(x)) {
                return new Term.Variable(x);
            }
            if (globals.contains(x)) {
                return new Term.Reference(x);
            }
            throw error(filename, ctx, "Variable not in scope: `%s`", x);
        }

        private void checkDefinitionParameters(
                final MotorParser.DefinitionContext definition,
                final List<String> parameters) {
            final var seen = new LinkedHashSet<String>();
            for (final var p : parameters) {
                if (!seen.add(p)) {
                    throw error(
                            filename,
                            definition,
                            "Found a duplicate parameter in the definition: `%s`",
                            p);
                }
            }
        }

        private void checkNonRecursiveRhs(
                final ParserRuleContext site,
                final List<String> xs,
                final Term rhs) {
            final var occurring = rhs.freeVariables();
            for (final var x : xs) {
                if (occurring.contains(x)) {
                    throw error(
                            filename,
                            site,
                            "Recursive `let` is not supported: `%s` occurs in its own definition",
                            x);
                }
            }
        }

        private void checkNotRange(final MotorParser.TermContext ctx) {
            if (RANGE_CONTEXTS.contains(ctx.getClass())) {
                throw error(filename, ctx, "Chained ranges require parentheses");
            }
        }

        private void checkArity(final ParserRuleContext ctx, final String name, final int actual) {
            final var expected = arities.get(name);
            if (expected == null) {
                throw error(filename, ctx, "Constructor not declared: `%s`", name);
            }
            if (expected != actual) {
                throw error(
                        filename,
                        ctx,
                        "Constructor `%s` expects %d argument(s), but got %d",
                        name,
                        expected,
                        actual);
            }
        }

        private static Set<String> freeVariables(final ParseTree tree) {
            final var result = new LinkedHashSet<String>();
            for (final var node : Trees.findAllTokenNodes(tree, MotorLexer.SYMBOL)) {
                result.add(node.getText());
            }
            return result;
        }

        private static List<String> bindingNames(
                final ParserRuleContext site,
                final List<TerminalNode> parameters) {
            final var banlist = freeVariables(site);
            return IntStream.range(0, parameters.size()).mapToObj(i -> {
                final var p = parameters.get(i).getText();
                if (p.equals("_")) {
                    return Term.freshen("v" + i, banlist::contains);
                }
                return p;
            }).toList();
        }

        private Term operatorOf(final Token token) {
            final var text = token.getText();
            if (UNARY_OPS.containsKey(text)) {
                return new Term.Operator(UNARY_OPS.get(text));
            }
            if (BINARY_OPS.containsKey(text)) {
                return new Term.Operator(BINARY_OPS.get(text));
            }
            if (TERNARY_OPS.containsKey(text)) {
                return new Term.Operator(TERNARY_OPS.get(text));
            }
            throw unknownOperator(token);
        }

        private IllegalStateException unknownOperator(final Token token) {
            return new IllegalStateException(
                    String.format(
                            "Unknown operator: `%s`",
                            StringEscapeUtils.escapeJava(token.getText())));
        }
    }
}
