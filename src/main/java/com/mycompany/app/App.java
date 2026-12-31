package com.mycompany.app;

import com.mycompany.app.Compiler.Compilation;
import com.mycompany.app.passes.GuardEliminator;
import com.mycompany.app.passes.OperatorSaturator;
import com.mycompany.app.passes.StrictnessAnalyzer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class App {
    private App() {
    }

    public static void main(final String[] args) throws IOException {
        final var source = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        try {
            final var compilation = new Compiler().compile(
                    new StrictnessAnalyzer().analyze(
                            new OperatorSaturator().saturate(
                                    new GuardEliminator()
                                            .eliminate(Parser.parse("<stdin>", source)))));
            switch (compilation) {
                case Compilation(var main, var book) -> {
                    try (final var motor = new Motor(book)) {
                        final var root = new Port.Consumer(null);
                        main.materialize(root, new Port.Producer[0]);
                        final var result = motor.whnf(root);
                        System.out.println(result.output());
                        result.interactions()
                                .ifPresent(n -> System.err.printf("Interactions: %d\n", n));
                    }
                }
            }

        } catch (final SyntaxError e) {
            System.err.println(e.getMessage());
            System.exit(1);
        } catch (final Panic e) {
            System.err.println("Panic: " + e.getMessage());
            System.exit(1);
        }
    }
}
