package com.mycompany.app;

public record Program(Term main, io.vavr.collection.Map<String, Term> definitions) {
}
