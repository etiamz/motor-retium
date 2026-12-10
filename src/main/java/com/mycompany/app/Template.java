package com.mycompany.app;

import com.mycompany.app.Primitives.StrictOp1;
import com.mycompany.app.Primitives.StrictOp2;
import com.mycompany.app.Term.StrictnessSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.SequencedMap;

public final class Template {
    private sealed interface Payload permits
            // The interface.
            PRoot,
            // Operators.
            PReference, PStrictOp1, PStrictOp2, PIfThenElse, PExpansion, PNot, PAnd, POr, PDoUpdate,
            PDoInsert, PDoRange, PDoRangeFrom, PDoRangeTo, PApplicator, PStrictApplicator, PCapture,
            PMatch, PSelect, PDuplicator,
            // Data.
            PLambda, PTrue, PFalse, PInteger, PBigInteger, PString, PRangeFull, PIdentity,
            PConstructor {
    }

    private record PRoot() implements Payload {
    }

    private record PReference(String name) implements Payload {
    }

    private record PStrictOp1(StrictOp1 op) implements Payload {
    }

    private record PStrictOp2(StrictOp2 op) implements Payload {
    }

    private record PIfThenElse(int nshared) implements Payload {
    }

    private record PExpansion(Template template) implements Payload {
    }

    private record PNot() implements Payload {
    }

    private record PAnd() implements Payload {
    }

    private record POr() implements Payload {
    }

    private record PDoUpdate() implements Payload {
    }

    private record PDoInsert() implements Payload {
    }

    private record PDoRange(boolean inclusive) implements Payload {
    }

    private record PDoRangeFrom() implements Payload {
    }

    private record PDoRangeTo(boolean inclusive) implements Payload {
    }

    private record PApplicator() implements Payload {
    }

    private record PStrictApplicator() implements Payload {
    }

    private record PCapture() implements Payload {
    }

    private record PMatch(String[] names /* interned */, int[] arities, int nshared)
            implements
                Payload {
    }

    private record PSelect(String name /* interned */, int index) implements Payload {
    }

    private record PDuplicator() implements Payload {
    }

    private record PLambda(int ncaptures) implements Payload {
    }

    private record PTrue() implements Payload {
    }

    private record PFalse() implements Payload {
    }

    private record PInteger(CheckedInteger.Value value) implements Payload {
    }

    private record PBigInteger(MyBigInteger value) implements Payload {
    }

    private record PString(MyString value) implements Payload {
    }

    private record PRangeFull() implements Payload {
    }

    private record PIdentity() implements Payload {
    }

    private record PConstructor(String name /* interned */, int arity, int ncaptures)
            implements
                Payload {
    }

    // The array of objects that hold auxiliary data for run-time agents.
    private final Payload[] payloads;
    // `links[i]` is the index of the producer that the `i`th consumer reads.
    private final int[] links;
    // The total number of template-local producers.
    private final int nproducers;
    // The total number of imported producers.
    private final int nimports;

    private Template(
            final Payload[] payloads,
            final int[] links,
            final int nproducers,
            final int nimports) {
        this.payloads = payloads;
        this.links = links;
        this.nproducers = nproducers;
        this.nimports = nimports;
    }

    public int nimports() {
        return nimports;
    }

    public void materialize(final Port.Consumer consumer, final Port.Producer[] imports) {
        if (imports.length != nimports) {
            throw new IllegalArgumentException(
                    String.format("Expected %d imports, got %d", nimports, imports.length));
        }
        final Port.Consumer[] consumers = new Port.Consumer[links.length];
        final Port.Producer[] producers = new Port.Producer[nproducers + nimports];
        int i = 0, j = 0;
        for (final Payload payload : payloads) {
            switch (payload) {
                case PRoot _ -> consumers[i++] = consumer;
                case PReference p -> producers[j++] = new Motor.AReference(p.name).a;
                case PStrictOp1 p -> {
                    final var agent = new Motor.AStrictOp1(p.op);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                }
                case PStrictOp2 p -> {
                    final var agent = new Motor.AStrictOp2(p.op);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case PIfThenElse p -> {
                    final var agent = new Motor.AIfThenElse(p.nshared);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                    consumers[i++] = agent.d;
                    for (final var port : agent.values) {
                        consumers[i++] = port;
                    }
                    for (final var port : agent.binders) {
                        producers[j++] = port;
                    }
                }
                case PExpansion p -> {
                    final var agent = new Motor.AExpansion(p.template);
                    producers[j++] = agent.a;
                    for (final var port : agent.imports) {
                        consumers[i++] = port;
                    }
                }
                case PNot _ -> {
                    final var agent = new Motor.ANot();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                }
                case PAnd _ -> {
                    final var agent = new Motor.AAnd();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case POr _ -> {
                    final var agent = new Motor.AOr();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case PDoUpdate _ -> {
                    final var agent = new Motor.ADoUpdate();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case PDoInsert _ -> {
                    final var agent = new Motor.ADoInsert();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case PDoRange p -> {
                    final var agent = new Motor.ADoRange(p.inclusive);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case PDoRangeFrom _ -> {
                    final var agent = new Motor.ADoRangeFrom();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                }
                case PDoRangeTo p -> {
                    final var agent = new Motor.ADoRangeTo(p.inclusive);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                }
                case PApplicator _ -> {
                    final var agent = new Motor.AApplicator();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case PStrictApplicator _ -> {
                    final var agent = new Motor.AStrictApplicator();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                }
                case PCapture _ -> {
                    final var agent = new Motor.ACapture();
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    producers[j++] = agent.c;
                    consumers[i++] = agent.d;
                }
                case PMatch p -> {
                    final var agent = new Motor.AMatcher(p.names, p.arities, p.nshared);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    for (final var port : agent.handlers) {
                        consumers[i++] = port;
                    }
                    for (final var port : agent.parameters) {
                        producers[j++] = port;
                    }
                    for (final var port : agent.values) {
                        consumers[i++] = port;
                    }
                    for (final var port : agent.binders) {
                        producers[j++] = port;
                    }
                }
                case PSelect p -> {
                    final var agent = new Motor.ASelector(p.name, p.index);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                }
                case PDuplicator _ -> {
                    final var agent = new Motor.ADuplicator(Motor.Label.COPY);
                    consumers[i++] = agent.a;
                    producers[j++] = agent.b;
                    producers[j++] = agent.c;
                }
                case PLambda p -> {
                    final var agent = new Motor.ALambda(p.ncaptures);
                    producers[j++] = agent.a;
                    producers[j++] = agent.b;
                    consumers[i++] = agent.c;
                    for (int k = 0; k < p.ncaptures; k++) {
                        consumers[i++] = agent.value(k);
                        producers[j++] = agent.binder(k);
                    }
                }
                case PTrue _ -> producers[j++] = Motor.ATrue.INSTANCE.a;
                case PFalse _ -> producers[j++] = Motor.AFalse.INSTANCE.a;
                case PInteger p -> producers[j++] = new Motor.AInteger(p.value).a;
                case PBigInteger p -> producers[j++] = new Motor.ABigInteger(p.value).a;
                case PString p -> producers[j++] = new Motor.AString(p.value).a;
                case PRangeFull _ -> producers[j++] = Motor.ARangeFull.INSTANCE.a;
                case PIdentity _ -> producers[j++] = Motor.AIdentity.INSTANCE.a;
                case PConstructor p -> {
                    final var agent = new Motor.AConstructor(p.name, p.arity, p.ncaptures);
                    producers[j++] = agent.a;
                    for (final var port : agent.arguments) {
                        consumers[i++] = port;
                    }
                    for (int k = 0; k < p.ncaptures; k++) {
                        consumers[i++] = agent.value(k);
                        producers[j++] = agent.binder(k);
                    }
                }
            }
        }
        System.arraycopy(imports, 0, producers, j, nimports);
        for (int k = 0; k < links.length; k++) {
            consumers[k].setProducer(producers[links[k]]);
        }
    }

    public static final class Builder {
        // This class follows the same design as run-time `Port.Consumer`.
        public static final class Consumer {
            private Producer producer;

            public Consumer(final Producer producer) {
                this.producer = producer;
            }

            public Producer producer() {
                return this.producer;
            }

            public Agent chase() {
                Producer port = this.producer;
                while (port.meaning instanceof Producer forwarder) {
                    port = forwarder;
                }
                this.producer = port;
                return (Agent) port.meaning;
            }

            public void setProducer(final Producer producer) {
                this.producer = producer;
            }
        }

        // This class follows the same design as run-time `Port.Producer`.
        public static final class Producer {
            private Object meaning;

            public Producer(final Agent owner) {
                this.meaning = owner;
            }

            public void forward(final Producer other) {
                this.meaning = other;
            }
        }

        public sealed interface Agent permits
                // The interface.
                ARoot,
                // Operators.
                AReference, AStrictOp1, AStrictOp2, AIfThenElse, AExpansion, ANot, AAnd, AOr,
                ADoUpdate, ADoInsert, ADoRange, ADoRangeFrom, ADoRangeTo, AApplicator,
                AStrictApplicator, ACapture, AMatcher, ASelector, ADuplicator,
                // Data.
                Closure, ATrue, AFalse, AInteger, ABigInteger, AString, ARangeFull, AIdentity {
            // Enumerate each consumer port in the order used by `Template.materialize`.
            List<Consumer> consumers();

            // Enumerate each producer port in the order used by `Template.materialize`.
            List<Producer> producers();
        }

        // if-then-else & case-of. Our rationale here is to elide duplicators for same-variable
        // occurrences in mutually exclusive branches; in order to accomplish it, in each
        // `Branching` agent we keep an array of consumers for the shared variables & a per-branch
        // array of producers, which behave like binders. When a `Branching` agent fires, it
        // forwards the producers of the corresponding branch to where the consumers point; on a
        // superposition, the shared variables are duplicated & the binders superposed. For the
        // exact wiring semantics, see `Motor.java`.
        // One nasty consequence of _not_ performing this optimization is that some programs change
        // their asymptotic complexity. For instance, `append xs ys` on cons-lists would take
        // _O(|xs| * |ys|)_ time instead of _O(|xs|)_, because of the `ys` variable that occurs in
        // both branches of the case-of.
        public sealed interface Branching permits AIfThenElse, AMatcher {
            // The consumer pointing to the value shared among the branches.
            Consumer value(int slot);

            // The producer of the value requested by this `branch`.
            Producer binder(int slot, int branch);
        }

        public static final class ARoot implements Agent {
            private final Consumer a;

            private ARoot() {
                this.a = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of(a);
            }

            public List<Producer> producers() {
                return List.of();
            }
        }

        public static final class AReference implements Agent {
            private final String name;
            private final Producer a;

            private AReference(final String name) {
                this.name = name;
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class AStrictOp1 implements Agent {
            private final StrictOp1 op;
            private final Consumer a;
            private final Producer b;

            private AStrictOp1(final StrictOp1 op) {
                this.op = op;
                this.a = new Consumer(null);
                this.b = new Producer(this);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public List<Consumer> consumers() {
                return List.of(a);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class AStrictOp2 implements Agent {
            private final StrictOp2 op;
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private AStrictOp2(final StrictOp2 op) {
                this.op = op;
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class AIfThenElse implements Agent, Branching {
            private final Consumer a;
            private final Producer b;
            private final Consumer c;
            private final Consumer d;
            private final Consumer[] values;
            private final Producer[][] binders;

            private AIfThenElse(final int nshared) {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
                this.d = new Consumer(null);
                this.values = new Consumer[nshared];
                this.binders = new Producer[nshared][2];
                for (int i = 0; i < nshared; i++) {
                    this.values[i] = new Consumer(null);
                    this.binders[i][0] = new Producer(this);
                    this.binders[i][1] = new Producer(this);
                }
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public Consumer d() {
                return d;
            }

            @Override
            public Consumer value(final int slot) {
                return values[slot];
            }

            @Override
            public Producer binder(final int slot, final int branch) {
                return binders[slot][branch];
            }

            public List<Consumer> consumers() {
                final var result = new ArrayList<Consumer>();
                result.add(a);
                result.add(c);
                result.add(d);
                result.addAll(List.of(values));
                return result;
            }

            public List<Producer> producers() {
                final var result = new ArrayList<Producer>();
                result.add(b);
                for (int j = 0; j < 2; j++) {
                    for (final var row : binders) {
                        result.add(row[j]);
                    }
                }
                return result;
            }
        }

        public static final class AExpansion implements Agent {
            private final Builder inner;
            private final Producer a;
            private final SequencedMap<String, Consumer> imports;

            private AExpansion(final Builder inner) {
                this.inner = inner;
                this.a = new Producer(this);
                this.imports = new LinkedHashMap<>();
                for (final String name : inner.imports.keySet()) {
                    this.imports.put(name, new Consumer(null));
                }
            }

            public Producer a() {
                return a;
            }

            public Consumer imported(final String name) {
                return imports.get(name);
            }

            public List<Consumer> consumers() {
                return List.copyOf(imports.values());
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class ANot implements Agent {
            private final Consumer a;
            private final Producer b;

            private ANot() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public List<Consumer> consumers() {
                return List.of(a);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class AAnd implements Agent {
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private AAnd() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class AOr implements Agent {
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private AOr() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class ADoUpdate implements Agent {
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private ADoUpdate() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class ADoInsert implements Agent {
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private ADoInsert() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class ADoRange implements Agent {
            private final boolean inclusive;
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private ADoRange(final boolean inclusive) {
                this.inclusive = inclusive;
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class ADoRangeFrom implements Agent {
            private final Consumer a;
            private final Producer b;

            private ADoRangeFrom() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public List<Consumer> consumers() {
                return List.of(a);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class ADoRangeTo implements Agent {
            private final boolean inclusive;
            private final Consumer a;
            private final Producer b;

            private ADoRangeTo(final boolean inclusive) {
                this.inclusive = inclusive;
                this.a = new Consumer(null);
                this.b = new Producer(this);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public List<Consumer> consumers() {
                return List.of(a);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class AApplicator implements Agent {
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private AApplicator() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class AStrictApplicator implements Agent {
            @SuppressWarnings("unused")
            private final StrictnessSource source;
            private final Consumer a;
            private final Producer b;
            private final Consumer c;

            private AStrictApplicator(final StrictnessSource source) {
                this.source = source;
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a, c);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class ACapture implements Agent {
            private final Consumer a;
            private final Producer b;
            private final Producer c;
            private final Consumer d;

            private ACapture() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Producer(this);
                this.d = new Consumer(null);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Producer c() {
                return c;
            }

            public Consumer d() {
                return d;
            }

            public List<Consumer> consumers() {
                return List.of(a, d);
            }

            public List<Producer> producers() {
                return List.of(b, c);
            }
        }

        public static final class AMatcher implements Agent, Branching {
            private final String[] names;
            private final Consumer a;
            private final Producer b;
            private final Consumer[] handlers;
            private final int[] arities;
            private final Producer[][] parameters;
            private final Consumer[] values;
            private final Producer[][] binders;

            private AMatcher(final String[] names, final int[] arities, final int nshared) {
                this.names = Arrays.stream(names).map(String::intern).toArray(String[]::new);
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.handlers = new Consumer[names.length];
                this.arities = arities;
                this.parameters = new Producer[names.length][];
                for (int i = 0; i < names.length; i++) {
                    this.handlers[i] = new Consumer(null);
                    this.parameters[i] = new Producer[arities[i]];
                    for (int j = 0; j < arities[i]; j++) {
                        this.parameters[i][j] = new Producer(this);
                    }
                }
                this.values = new Consumer[nshared];
                this.binders = new Producer[nshared][names.length];
                for (int i = 0; i < nshared; i++) {
                    this.values[i] = new Consumer(null);
                    for (int j = 0; j < names.length; j++) {
                        this.binders[i][j] = new Producer(this);
                    }
                }
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer handler(final int i) {
                return handlers[i];
            }

            public Producer parameter(final int i, final int j) {
                return parameters[i][j];
            }

            @Override
            public Consumer value(final int slot) {
                return values[slot];
            }

            @Override
            public Producer binder(final int slot, final int branch) {
                return binders[slot][branch];
            }

            public List<Consumer> consumers() {
                final var result = new ArrayList<Consumer>();
                result.add(a);
                result.addAll(List.of(handlers));
                result.addAll(List.of(values));
                return result;
            }

            public List<Producer> producers() {
                final var result = new ArrayList<Producer>();
                result.add(b);
                for (final var row : parameters) {
                    result.addAll(List.of(row));
                }
                for (int j = 0; j < names.length; j++) {
                    for (final var row : binders) {
                        result.add(row[j]);
                    }
                }
                return result;
            }
        }

        public static final class ASelector implements Agent {
            private final String name;
            private final int index;
            private final Consumer a;
            private final Producer b;

            private ASelector(final String name, final int index) {
                this.name = name.intern();
                this.index = index;
                this.a = new Consumer(null);
                this.b = new Producer(this);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public List<Consumer> consumers() {
                return List.of(a);
            }

            public List<Producer> producers() {
                return List.of(b);
            }
        }

        public static final class ADuplicator implements Agent {
            private final Consumer a;
            private final Producer b;
            private final Producer c;

            private ADuplicator() {
                this.a = new Consumer(null);
                this.b = new Producer(this);
                this.c = new Producer(this);
            }

            public Consumer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Producer c() {
                return c;
            }

            public List<Consumer> consumers() {
                return List.of(a);
            }

            public List<Producer> producers() {
                return List.of(b, c);
            }
        }

        public abstract static sealed class Closure implements Agent permits ALambda, AConstructor {
            protected final Consumer[] values;
            protected final Producer[] binders;

            private Closure(final int ncaptures) {
                this.values = new Consumer[ncaptures];
                this.binders = new Producer[ncaptures];
                for (int i = 0; i < ncaptures; i++) {
                    this.values[i] = new Consumer(null);
                    this.binders[i] = new Producer(this);
                }
            }

            public Consumer value(final int i) {
                return values[i];
            }

            public Producer binder(final int i) {
                return binders[i];
            }
        }

        public static final class ALambda extends Closure {
            private final Producer a;
            private final Producer b;
            private final Consumer c;

            private ALambda(final int ncaptures) {
                super(ncaptures);
                this.a = new Producer(this);
                this.b = new Producer(this);
                this.c = new Consumer(null);
            }

            public Producer a() {
                return a;
            }

            public Producer b() {
                return b;
            }

            public Consumer c() {
                return c;
            }

            public List<Consumer> consumers() {
                final var ports = new ArrayList<>(List.of(c));
                ports.addAll(List.of(values));
                return ports;
            }

            public List<Producer> producers() {
                final var ports = new ArrayList<>(List.of(a, b));
                ports.addAll(List.of(binders));
                return ports;
            }
        }

        public static final class ATrue implements Agent {
            private final Producer a;

            private ATrue() {
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class AFalse implements Agent {
            private final Producer a;

            private AFalse() {
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class AInteger implements Agent {
            private final CheckedInteger.Value value;
            private final Producer a;

            private AInteger(final CheckedInteger.Value value) {
                this.value = value;
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class ABigInteger implements Agent {
            private final MyBigInteger value;
            private final Producer a;

            private ABigInteger(final MyBigInteger value) {
                this.value = value;
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class AString implements Agent {
            private final MyString value;
            private final Producer a;

            private AString(final MyString value) {
                this.value = value;
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class ARangeFull implements Agent {
            private final Producer a;

            private ARangeFull() {
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class AIdentity implements Agent {
            private final Producer a;

            private AIdentity() {
                this.a = new Producer(this);
            }

            public Producer a() {
                return a;
            }

            public List<Consumer> consumers() {
                return List.of();
            }

            public List<Producer> producers() {
                return List.of(a);
            }
        }

        public static final class AConstructor extends Closure {
            private final String name;
            private final Producer a;
            private final Consumer[] arguments;

            private AConstructor(final String name, final int arity, final int ncaptures) {
                super(ncaptures);
                this.name = name.intern();
                this.a = new Producer(this);
                this.arguments = new Consumer[arity];
                for (int i = 0; i < arity; i++) {
                    this.arguments[i] = new Consumer(null);
                }
            }

            public Producer a() {
                return a;
            }

            public Consumer argument(final int i) {
                return arguments[i];
            }

            public boolean isNullary() {
                return arguments.length == 0;
            }

            public List<Consumer> consumers() {
                final var ports = new ArrayList<>(List.of(arguments));
                ports.addAll(List.of(values));
                return ports;
            }

            public List<Producer> producers() {
                final var ports = new ArrayList<>(List.of(a));
                ports.addAll(List.of(binders));
                return ports;
            }
        }

        private final SequencedMap<String, Producer> imports = new LinkedHashMap<>();
        private ARoot root;

        public ARoot mkRoot() {
            if (root != null) {
                throw new IllegalStateException("Attempting to create a second root");
            }
            root = new ARoot();
            return root;
        }

        public AReference mkReference(final String name) {
            return new AReference(name);
        }

        public AStrictOp1 mkStrictOp1(final StrictOp1 op) {
            return new AStrictOp1(op);
        }

        public AStrictOp2 mkStrictOp2(final StrictOp2 op) {
            return new AStrictOp2(op);
        }

        public AIfThenElse mkIfThenElse(final int nshared) {
            return new AIfThenElse(nshared);
        }

        public AExpansion mkExpansion(final Builder inner) {
            return new AExpansion(inner);
        }

        public ANot mkNot() {
            return new ANot();
        }

        public AAnd mkAnd() {
            return new AAnd();
        }

        public AOr mkOr() {
            return new AOr();
        }

        public ADoUpdate mkDoUpdate() {
            return new ADoUpdate();
        }

        public ADoInsert mkDoInsert() {
            return new ADoInsert();
        }

        public ADoRange mkDoRange(final boolean inclusive) {
            return new ADoRange(inclusive);
        }

        public ADoRangeFrom mkDoRangeFrom() {
            return new ADoRangeFrom();
        }

        public ADoRangeTo mkDoRangeTo(final boolean inclusive) {
            return new ADoRangeTo(inclusive);
        }

        public AApplicator mkApplicator() {
            return new AApplicator();
        }

        public AStrictApplicator mkStrictApplicator(final StrictnessSource source) {
            return new AStrictApplicator(source);
        }

        public ACapture mkCapture() {
            return new ACapture();
        }

        public AMatcher mkMatcher(final String[] names, final int[] arities, final int nshared) {
            return new AMatcher(names, arities, nshared);
        }

        public ASelector mkSelector(final String name, final int index) {
            return new ASelector(name, index);
        }

        public ADuplicator mkDuplicator() {
            return new ADuplicator();
        }

        public ALambda mkLambda() {
            return mkLambda(0);
        }

        public ALambda mkLambda(final int ncaptures) {
            return new ALambda(ncaptures);
        }

        public ATrue mkTrue() {
            return new ATrue();
        }

        public AFalse mkFalse() {
            return new AFalse();
        }

        public AInteger mkInteger(final CheckedInteger.Value i) {
            return new AInteger(i);
        }

        public ABigInteger mkBigInteger(final MyBigInteger i) {
            return new ABigInteger(i);
        }

        public AString mkString(final MyString s) {
            return new AString(s);
        }

        public ARangeFull mkRangeFull() {
            return new ARangeFull();
        }

        public AIdentity mkIdentity() {
            return new AIdentity();
        }

        public AConstructor mkConstructor(final String name, final int arity) {
            return mkConstructor(name, arity, 0);
        }

        public AConstructor mkConstructor(final String name, final int arity, final int ncaptures) {
            return new AConstructor(name, arity, ncaptures);
        }

        public Producer mkImport(final String name) {
            return imports.computeIfAbsent(name, _ -> new Producer(null));
        }

        private static Payload buildPayload(final Agent agent) {
            return switch (agent) {
                case ARoot _ -> new PRoot();
                case AReference ref -> new PReference(ref.name);
                case AStrictOp1 op1 -> new PStrictOp1(op1.op);
                case AStrictOp2 op2 -> new PStrictOp2(op2.op);
                case AIfThenElse ite -> new PIfThenElse(ite.values.length);
                case AExpansion exp -> new PExpansion(exp.inner.build());
                case ANot _ -> new PNot();
                case AAnd _ -> new PAnd();
                case AOr _ -> new POr();
                case ADoUpdate _ -> new PDoUpdate();
                case ADoInsert _ -> new PDoInsert();
                case ADoRange doRng -> new PDoRange(doRng.inclusive);
                case ADoRangeFrom _ -> new PDoRangeFrom();
                case ADoRangeTo doRng -> new PDoRangeTo(doRng.inclusive);
                case AApplicator _ -> new PApplicator();
                case AStrictApplicator _ -> new PStrictApplicator();
                case ACapture _ -> new PCapture();
                case AMatcher mat -> new PMatch(mat.names, mat.arities, mat.values.length);
                case ASelector sel -> new PSelect(sel.name, sel.index);
                case ADuplicator _ -> new PDuplicator();
                case ALambda lam -> new PLambda(lam.values.length);
                case ATrue _ -> new PTrue();
                case AFalse _ -> new PFalse();
                case AInteger i -> new PInteger(i.value);
                case ABigInteger i -> new PBigInteger(i.value);
                case AString s -> new PString(s.value);
                case ARangeFull _ -> new PRangeFull();
                case AIdentity _ -> new PIdentity();
                case AConstructor ctr ->
                    new PConstructor(ctr.name, ctr.arguments.length, ctr.values.length);
            };
        }

        public Template build() {
            // The payloads for the agents, in the order they will materialize.
            final var payloads = new ArrayList<Payload>();
            // The map from each consumer to its creation index in `Template.materialize`.
            final var consumerIndex = new IdentityHashMap<Consumer, Integer>();
            // Same for the producers.
            final var producerIndex = new IdentityHashMap<Producer, Integer>();
            // Traverse the virtual net, populating the collections defined above.
            {
                final var visitedSet = new LinkedHashSet<Agent>();
                final var pending = new ArrayDeque<Agent>();
                int i = 0, j = 0; // next consumer, next producer
                visitedSet.add(root);
                pending.add(root);
                while (!pending.isEmpty()) {
                    final Agent agent = pending.poll();
                    payloads.add(buildPayload(agent));
                    for (final Consumer consumer : agent.consumers()) {
                        consumerIndex.put(consumer, i++);
                        final Agent owner = consumer.chase();
                        if (owner != null && visitedSet.add(owner)) {
                            pending.add(owner);
                        }
                    }
                    for (final Producer producer : agent.producers()) {
                        producerIndex.put(producer, j++);
                    }
                }
                for (final Producer producer : imports.values()) {
                    producerIndex.put(producer, j++);
                }
                assert i == consumerIndex.size();
                assert j == producerIndex.size();
            }
            final var links = new int[consumerIndex.size()];
            for (final var entry : consumerIndex.entrySet()) {
                final Consumer consumer = entry.getKey();
                final int index = entry.getValue();
                // Resolve the producer chain so that `consumer.producer` is definite.
                consumer.chase();
                links[index] = producerIndex.get(consumer.producer);
            }
            return new Template(
                    payloads.toArray(Payload[]::new),
                    links,
                    producerIndex.size() - imports.size(),
                    imports.size());
        }
    }
}
