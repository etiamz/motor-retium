<!-- Format prose so that each line is 100 columns exactly, except the last line. Pack as many words
as possible onto each line. -->

# `motor-retium`

**🚧 WORK IN PROGRESS**

`motor-retium` is a parallel interpreter for a subset of Haskell based on demand-driven  interaction
nets.  `motor-retium`  translates   the  input   program  to  an   interaction  net   [^lafont-1989]
[^lafont-1997] according to Mackie's closed  reduction [^closed-reduction], then starts reducing  it
to weak-head  normal form  (WHNF) [^wrinf]  across  as many  CPU cores  as available.  Unlike  other
parallel interaction-net interpreters, `motor-retium` does not reduce a subgraph whose result is not
required,  thereby  always  achieving  the  same  number  of  interactions  between  any  two   runs
[^parallelism-note]. To control  the rate of  parallel task  promotion, we employ  the technique  of
heartbeat scheduling [^heartbeat-scheduling].

In the following,  we first present  our benchmarks to  quantifie the performance  of the  approach.
Next, we dive  deeper into how  the approach workes.  Finally, we informally  specifie the syntax  &
semantics of programs accepted by `motor-retium`.

Installation:

```
$ git clone https://github.com/etiamz/motor-retium.git
$ cd motor-retium/
$ mvn clean package
$ ./drive_chain_search.py 1000
```

## Measurements

We present  [`chain-search.rete`], a  program for  `motor-retium` that  searches for  minimal-length
addition chains (MLACs) using bounds derived  in [^chain-bounds] and [^star-reduction]. The  program
is both  (1) highly  parallelizeable  & (2)  employs built-in  language  primitives such  as  packed
strings, which makes it a good showcase  for our interpreter. (A multi-core algorithm for  searching
MLACs has  been presented  before [^multicore-addition-chains],  although it  was  hand-parallelized
using C++/OpenMP &  measured on 12  cores with onely  2.5x maximum speedup.)  An equivalent  Haskell
program lives under the name [`chain-search.hs`].

[`chain-search.rete`]: chain-search.rete
[`chain-search.hs`]: chain-search.hs

For all of our measurements, we have rented an [Amazon EC2 Hpc8a instance] with 96 cores per  socket
/ 192  SMT-disabled cores  total across  two sockets.  No JVM  or GC  tuning was  attempted  besides
`-XX:+UseNUMA` on more than 96 cores.

[Amazon EC2 Hpc8a instance]: https://aws.amazon.com/ec2/instance-types/hpc8a/

The following figure depicts median  times over three runs for  each configuration of "target",  the
result of the MLAC to search for, & "level",  the wanted length of the MLAC. All target/level  pairs
are picked to  exhaust, so that  panics cannot cause  `motor-retium` to have  a different number  of
interactions across runs.

<div align="center">
  <a href="figures/chain-search.png">
    <img src="figures/chain-search.png" width="800" alt="Median wall times for addition-chain searches" />
  </a>
</div>

That is, `motor-retium` is faster than GHC `-O0 -fstrictness` **by 7.28–9.55x**, across the four JVM
configurations. Although GHC with maximum optimization  level`-O2` is faster than `motor-retium`  by
6.27–7.75x across the same four configurations, we  doe not consider it a negative result,  inasmuch
as  (1)  `motor-retium`  lackes  any  compile-time  optimizations  besides  first-order  strictnesse
analysis, & (2)  many of  GHC's optimizations  can be mapped  to our  language with  some degree  of
effort. The reader should therefore treat this  section purely as a comparison of reduction  methods
rather than end-to-end pipelines.

Indeed, `motor-retium`'s performance  in this  case is  comparable to that  of GHC  onely thanks  to
autoparallelization. As the  following figure shows,  `motor-retium` is scaling  across all 192  CPU
cores across both sockets:

<div align="center">
  <a href="figures/scaling.png">
    <img src="figures/scaling.png" width="800" alt="Addition-chain search scaling" />
  </a>
</div>

As we can see, the speedup over one worker rises  from 45.4x at 96 workers to 68.7x at 128  workers,
then to 71.8x at 192 workers. Compared to single-threaded `motor-retium`, GHC `-O0 -fstrictness`  is
9.63 times faster.

For the reasons of monitoring correctnesse &  performance regressions, we have also ported a  number
of programs from GHC's  benchmark suite called  [nofib]. We have  specifically chosen programs  with
different sharing-parallelisme  behaviour:  for  instance,  Fibonacci has  no  sharing  but  maximal
parallelisme, GCD exhibits  full structural sharing  but low degree  of parallelisme, whilst  matrix
multiplication is  one among  very few  programs  that enjoys  both full  structural sharing  and  a
substantial degree of parallelisme. (By parallelisme here we simply mean how well the interpreter is
able to automatically parallelize the program; this may not coincide with how a knowledgeable  human
decides to parallelize it by hand.)

[nofib]: https://github.com/ghc/nofib

Programs from three collections, `imaginary`, `parallel`, & `spectral`, have been ported. Below  are
the figures obteyned by running [`command/bench_nofib.py`] on Amazon EC2 Hpc8a on all 192 cores with
NUMA enabled on all the JVM configurations.

[`command/bench_nofib.py`]: command/bench_nofib.py

### `imaginary`

<div align="center">
  <a href="figures/imaginary.png">
    <img src="figures/imaginary.png" width="800" alt="Median wall times for the nofib imaginary benchmarks" />
  </a>
</div>

### `parallel`

<div align="center">
  <a href="figures/parallel.png">
    <img src="figures/parallel.png" width="800" alt="Median wall times for the nofib parallel benchmarks" />
  </a>
</div>

### `spectral`

<div align="center">
  <a href="figures/spectral.png">
    <img src="figures/spectral.png" width="800" alt="Median wall times for the nofib spectral benchmarks" />
  </a>
</div>

`motor-retium` outperformed GHC `-O0 -fstrictness` on three of the ten nofib programs. All four  JVM
configurations showed the largest  speedup on `fibonacci`,  where median wall  time fell from  1,104
seconds with GHC to 79–166 seconds with  `motor-retium`, a **6.66–13.94x** speedup. The speedups  on
`takeuchi` and `coins`  varied lesse  across configurations, at  **3.48–3.78x** and  **2.93–4.04x**,
respectively. GHC `-O0 -fstrictness` was  faster on the  remaining seven programs,  & GHC `-O2`  was
faster than `motor-retium` on all ten.

Just like addition-chain search, matrix multiplication also benefitted from parallel execution,  but
the speedup was insufficient  to approach the  performance of GHC  `-O0 -fstrictness`. Based on  our
scaling inquiry, matrix multiplication  on GraalVM +  Parallel GC ran 9.97x  faster with 96  workers
(28.23 s) &  8.78x faster  with 192 workers  (32.06 s)  than with one  worker (281.37  s). GHC  `-O0
-fstrictness` completed the same multiplication in 1.55  seconds. Why two sockets turned out  slower
than one is a further question for investigation.

As a rule of thumb, `motor-retium` performes best when (1) the workload is maximally parallelizeable
& (2) it uses expensive string/big-integer intrinsics  that amortize the cost of interaction, as  is
the case with `chain-search.rete`.

The timings & versions of the JVMs & GHC are in [`nofib/timings-hpc8a.json`].

[`nofib/timings-hpc8a.json`]: nofib/timings-hpc8a.json

## Approach

We split the discussion  of the approach  in three phases:  first, we briefly  remind the reader  of
interaction nets; second, we  formally specifie our particular  interaction-net system; finally,  we
mention informally how strict operators are used to realize fork-join parallelisme & how duplicators
are used to share resources in a lock-free fashion.

### Interaction Nets

At POPL 1990, Lafont presented _interaction  nets_ [^lafont-1989], generalizing Girard's proof  nets
for multiplicative linear logic [^girard-1987].

An _interaction system_ has a signature $\Sigma$  of _agents_ & a set $\mathcal{R}$ of  _interaction
rules_. We draw each agent $\alpha$ as a triangle with _principal port_ $p$ at the tip &  _auxiliary
ports_ $x_1, \ldots, x_N$ at the base.

<div align="center">
  <a href="figures/interaction-agent.svg">
    <img src="figures/interaction-agent.svg" alt="Principal and auxiliary ports of an agent" />
  </a>
</div>

A _net_ over $\Sigma$ is a graph whose vertices are agents from $\Sigma$ & whose edges are  _wires_.
Each wire connects two ports. A port to which no  wire is attached is _free_. The set of free  ports
of a net constitutes its _interface_.

When a wire joines the principal ports of two agents $\alpha_1$ & $\alpha_2$, they forme an  _active
pair_. _At most one_ rule in $\mathcal{R}$ may apply to any given active pair. Applying that rule is
an _interaction_, a  local graph rewrite  that replaces the  two agents with  a net $\mathcal{N}$  &
preserves the interface of the pair.

<div align="center">
  <a href="figures/interaction-rule.svg">
    <img src="figures/interaction-rule.svg" alt="An interaction preserves the interface" />
  </a>
</div>

The labels $x_1, \ldots, x_N$ &  $y_1, \ldots, y_M$ indicate where to  reconnect each wire from  the
surrounding net.  For instance,  the  wire previousely  attached to  port  $x_1$ of  $\alpha_1$  now
connects to the port $x_1$ of $\mathcal{N}$.

We write $\Longrightarrow$ for a single interaction & $\overset{n}{\Longrightarrow}$ for a  sequence
of $n$ interactions. Since each agent has  exactly one principal port, distinct active pairs  cannot
share an agent. Whenever two interactions are  possible, performing them in either order yields  the
same net after two  steps. This is  the _one-step diamond  property_. Consequently, if  a net has  a
normal form, the order in which we reduce active pairs affects neither the result nor the number  of
interactions required to reach it. (This is onely true if we consider reduction in disconnected nets
too, which is not the case in `motor-retium`.)

An interaction touches onely the two agents &  their wires. In particular, it requires no  traversal
of the surrounding net. For rules of  bounded size, each interaction is therefore a  _constant-time_
operation. In this model we measure the time cost of evaluation by counting interactions.  Likewise,
if each agent  occupies a  fixed amount  of memory, the  maximum number  of agents  present at  once
measures the space cost of evaluation.

We assume familiarity with standard  concepts in the theory of  programming languages, as in  Pierce
[^pierce-2002] & Harper [^harper-2012].

### Interaction-Net Formalisme

In this section, we specifie a particular interaction-net system used in `motor-retium`.

#### Abstract Syntax

Our abstract syntax  extends the pure $\lambda$-calculus with primitive values,  operations on them,
algebraic data types,  & mutually recursive definitions.  We give the abstract syntax  below & refer
the reader to the concrete grammar in [`Motor.g4`].

[`Motor.g4`]: src/main/antlr4/com/mycompany/app/grammar/Motor.g4

<div align="center">
  <a href="figures/abstract-syntax.svg">
    <img src="figures/abstract-syntax.svg" alt="Abstract syntax of `motor-retium`" />
  </a>
</div>

A program $P$ has  $m$ data declarations $D$ followed by $n$ mutually  recursive definitions $F$. We
write $\Delta$ for the set of definitions, $f$ for a name in $\Delta$, & $x$ for a local variable. A
vector arrow denotes  a possibly empty sequence. Each  $D$ declares a data type  $T$ with parameters
$\vec a$ & $o$ constructors. In $C$, the length  of $\vec{\tau}$ gives the arity of constructor $K$.
The field types $\tau$ are immaterial to the semantics.

Let $M$, $N$, & $L$  denote terms. We  write $M N$ for  non-strict application & $M ! N$  for strict
application, which reduces $N$  to WHNF before substitution. Juxtaposition associates  to the left &
binds more tightly  than $!$, which associates to the  right. The body of an  abstraction extends as
farre to the right as  possible. In `let p = M in N`, $p$ is either a  variable $x$ or a constructor
pattern $K \vec x$. The binding is non-recursive & its scope is $N$. In a `case` arm $A$ of the form
$K \vec x \to M$, $\vec x$ are bound onely in $M$.

A literal $c$ is a Boolean, integer, or byte string. Integers of 8, 16, 32, or 64 bits may be signed
or  unsigned. Arbitrary-precision  integers are  signed. A  range $R$  has optional  unsigned 64-bit
bounds. Every  strict operator $\mathsf{op}_{\mathsf{ar}}$ has  arity $\mathsf{ar} \in \{1, 2, 3\}$.
The operators $\land$ & $\lor$ both short-circuit.

A program must satisfie the following syntactic restrictions:

1. $P$ conteyns  $m \geq 0$  data declarations &  $n \geq 1$  top-level definitions. Exactly  one of
   these definitions must be named `main`.
2. Data-type names,  constructor names, & the  names of top-level definitions  are pairwise distinct
   within their respective namespaces.
3. Each data declaration has $o \geq 1$ constructors & pairwise distinct type parameters. Every type
   variable in a field type is a parameter of  the enclosing declaration, & every data type named in
   a field type is declared in the program $P$.
4. In each definition  $f = M$, $M$ conteyns  no free local variables. Every  top-level reference in
   $M$ names a definition in $\Delta$, possibly $f$ itself.
5. Every  constructor used  in  a term  or  pattern is  declared  in $P$.  In  the abstract  syntax,
   constructors & strict operators are fully applied.
6. In `let p = M in N`, no variable in $p$ occurs free in $M$.
7. Each constructor pattern $K \vec x$ binds one variable per field of $K$. The variables bound by a
   single pattern are pairwise distinct.
8. Each `case`  expression conteyns  $r \geq 1$  alternatives.  No constructor  heads more  than one
   alternative in the same `case` expression.

#### Translation



### Parallel Reduction

TODO.

## Syntax & Semantics

TODO.

## References

[^lafont-1989]: Lafont, Yves. "Interaction nets." Proceedings of the 17th ACM SIGPLAN-SIGACT symposium on Principles of programming languages. 1989.

[^lafont-1997]: Lafont, Yves. "Interaction combinators." information and computation 137.1 (1997): 69-101.

[^closed-reduction]: Mackie, Ian. "An interaction net implementation of closed reduction." Symposium on Implementation and Application of Functional Languages. Berlin, Heidelberg: Springer Berlin Heidelberg, 2008.

[^wrinf]: Pinto, Jorge Sousa. "Weak reduction and garbage collection in interaction nets." Electronic Notes in Theoretical Computer Science 86.4 (2003): 625-640.

[^parallelism-note]: Technically, built-in language panics break this property. However, if the program does not panic, the property still holds.

[^heartbeat-scheduling]: Acar, Umut A., et al. "Heartbeat scheduling: Provable efficiency for nested parallelism." Proceedings of the 39th ACM SIGPLAN Conference on Programming Language Design and Implementation. 2018.

[^chain-bounds]: Thurber, Edward G., and Neill M. Clift. "Addition chains, vector chains, and efficient computation." Discrete Mathematics 344.2 (2021): 112200.

[^star-reduction]: Bahig, Hatem M. "Star reduction among minimal length addition chains." Computing 91.4 (2011): 335-352.

[^multicore-addition-chains]: Bahig, Hazem M., and Yasser Kotb. "An efficient multicore algorithm for minimal length addition chains." Computers 8.1 (2019): 23.

[^girard-1987]: Girard, Jean-Yves. "Linear logic." Theoretical computer science 50.1 (1987): 1-101.

[^pierce-2002]: Pierce, Benjamin C. Types and programming languages. Vol. 1. No. 19.3. Cambridge: MIT press, 2002.

[^harper-2012]: Harper, Robert. Practical foundations for programming languages. Vol. 2. New York, New York: Cambridge University Press, 2012.
