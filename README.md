<!-- Format prose so that each line is 100 columns exactly, except the last line. Pack as many words
as possible onto each line. -->

# `motor-retium`

`motor-retium` is a parallel interpreter for a subset of Haskell based on demand-driven  interaction
nets.  `motor-retium`  translates   the  input   program  to  an   interaction  net   [^lafont-1989]
[^lafont-1997] according to Mackie's closed  reduction [^closed-reduction], then starts reducing  it
to weak-head  normal form  (WHNF) [^wrinf]  across  as many  CPU cores  as available.  Unlike  other
parallel interaction-net interpreters, `motor-retium` does not reduce a subgraph whose result is not
required,  thereby  always  achieving  the  same  number  of  interactions  between  any  two   runs
[^parallelism-note]. To avoid creating too many parallel tasks in the pool, our scheduling policy is
to  promote  the oldest  deferred  operand to  parallel  evaluation  onely  if  enough  waiting  has
accumulated since the last operand promotion.

In the following,  we first present  our benchmarks to  quantifie the performance  of the  approach.
Next, we dive  deeper into how  the approach workes.  Finally, we informally  specifie the syntax  &
semantics of programs accepted by `motor-retium`.

## Installation

```
$ git clone https://github.com/etiamz/motor-retium.git
$ cd motor-retium/
$ mvn clean package
$ ./drive_chain_search.py 1000
```

To print the total  number of interactions to standard error, specifie the  `-Dmotor.stats=true` JVM
system property before `-jar target/motor-retium.jar`.

## Measurements

We present  [`chain-search.rete`], a  program for  `motor-retium` that  searches for  minimal-length
addition chains (MLACs) using bounds derived  in [^chain-bounds] and [^star-reduction]. The  program
is both (1)  highly parallelizeable & (2) written  with built-in language primitives  such as packed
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

That is, `motor-retium` is faster than GHC `-O0 -fstrictness` **by 6.63–9.16x**, across the four JVM
configurations. Although GHC with maximum optimization  level`-O2` is faster than `motor-retium`  by
6.54–8.52x across the same four configurations, we  doe not consider it a negative result,  inasmuch
as  (1)  `motor-retium`  lackes  any  compile-time  optimizations  besides  first-order  strictnesse
analysis, & (2)  many of  GHC's optimizations  can be mapped  to our  language with  some degree  of
effort. The reader should therefore treat this  section purely as a comparison of reduction  methods
rather than end-to-end pipelines.

Indeed, `motor-retium`'s performance  in this  case is  comparable to that  of GHC  onely thanks  to
autoparallelization. The following  figure shows how  `motor-retium` scales from a single  worker on
one socket to 192 workers across both sockets:

<div align="center">
  <a href="figures/scaling.png">
    <img src="figures/scaling.png" width="800" alt="Addition-chain search scaling" />
  </a>
</div>

As we can see, the speedup over one worker rises  from 45.9x at 96 workers to 66.3x at 128  workers,
then to 68.0x  at 160 workers, before peaking at  71.9x at 192 workers. Compared to  one worker, GHC
`-O0 -fstrictness` is 10.23 times faster.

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
seconds with GHC to 91–169 seconds with  `motor-retium`, a **6.54–12.16x** speedup. The speedups  on
`takeuchi` and `coins`  varied lesse  across configurations, at  **2.88–3.41x** and  **3.29–4.08x**,
respectively. GHC `-O0 -fstrictness` was  faster on the  remaining seven programs,  & GHC `-O2`  was
faster than `motor-retium` on all ten.

Just like addition-chain search, matrix multiplication also benefitted from parallel execution,  but
the speedup was insufficient  to approach the  performance of GHC  `-O0 -fstrictness`. Based on  our
scaling inquiry, matrix multiplication  on GraalVM +  Parallel GC ran 17.24x faster with 96  workers
(16.75 s) & 14.46x faster  with 192 workers  (19.96 s)  than with one  worker (288.72  s). GHC  `-O0
-fstrictness` completed the same multiplication in 1.55  seconds. Why two sockets turned out  slower
than one is a further question for investigation.

As a rule of thumb, `motor-retium` performes best when the workload is (1) maximally parallelizeable
& (2) dependent upon intrinsics that would correspond to multiple interactions if implemented by the
user, as is the case with  `chain-search.rete`. **However**, given that  long-running intrinsics can
reduce the amount of  parallelisme visible to the interpreter, we recommend that each intrinsic call
performes some bounded amount of work.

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

A _net_ over  $\Sigma$ consists of agents  from $\Sigma$ & _wires_. Each  end of a wire  may be left
free or attached to a port of an agent, provided that no two ends are attached to the same port. The
_interface_ of  a net is  the set of  its _free ports_,  namely the  unattached ports of  its agents
together with the free ends of its wires.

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

Let us now turne to the particular interaction-net system used in `motor-retium`, beginning with the
abstract syntax of the programs we wish to translate.

#### Abstract Syntax

Our abstract syntax  extends the pure $\lambda$-calculus with primitive values,  operations on them,
algebraic data types,  & mutually recursive definitions.  We give the abstract syntax  below & refer
the reader to the concrete grammar in [`Motor.g4`].

[`Motor.g4`]: src/main/antlr4/com/mycompany/app/grammar/Motor.g4

<div align="center">
  <a href="figures/abstract-syntax.svg">
    <img src="figures/abstract-syntax.svg" width="600" alt="Abstract syntax of `motor-retium`" />
  </a>
</div>

A program $P$ has  $m$ data declarations $D$ followed by $n$ mutually  recursive definitions $F$. We
write $\Delta$  for the set  of definitions, $f$  for a name  in $\Delta$, &  $x$ for a  variable. A
vector arrow denotes  a possibly empty sequence. Each  $D$ declares a data type  $T$ with parameters
$\vec a$ & $o$ constructors. In $C$, the arity of constructor $K$ is $|\vec{\tau}|$. The field types
$\tau$ are immaterial to the semantics.

Let $M$, $N$, & $L$  denote terms. We  write $M N$ for  non-strict application & $M ! N$  for strict
application, which reduces $N$  to WHNF before substitution. Juxtaposition associates  to the left &
binds more tightly  than $!$, which associates to the  right. The body of an  abstraction extends as
farre to the right as  possible. In `let p = M in N`, $p$ is either a  variable $x$ or a constructor
pattern $K \vec x$. The binding is non-recursive & its scope is $N$. In a `case` arm $A$ of the form
$K \vec x \to M$, $\vec x$ are bound onely in $M$.

A literal $c$ is a boolean, integer, or byte string. Integers of 8, 16, 32, or 64 bits may be signed
or unsigned, while arbitrary-precision integers are signed. We write $\mathsf{op}_{\mathsf{ar}}$ for
a strict  operator of  arity $\mathsf{ar} \in \lbrace 1, 2\rbrace$,  whereas the  symbols $\land$  &
$\lor$ denote short-circuiting conjunction & disjunction.

A program must satisfie the following syntactic restrictions:

1. $P$ conteyns  $m \geq 0$  data declarations &  $n \geq 1$  top-level definitions. Exactly  one of
   these definitions must be named `main`.
2. Data-type names,  constructor names, & the  names of top-level definitions  are pairwise distinct
   within their respective namespaces.
3. Each data declaration has $o \geq 1$ constructors & pairwise distinct type parameters. Every type
   variable in a field type is a parameter of  the enclosing declaration, & every data type named in
   a field type is declared in the program $P$.
4. In each  definition $f = M$,  $M$ conteyns no  free variables. Every  top-level reference  in $M$
   names a definition in $\Delta$, possibly $f$ itself.
5. Every  constructor used  in  a term  or  pattern is  declared  in $P$.  In  the abstract  syntax,
   constructors & strict operators are fully applied.
6. In `let p = M in N`, no variable in $p$ occurs free in $M$.
7. Each constructor pattern $K \vec x$ binds one variable per field of $K$. The variables bound by a
   single pattern are pairwise distinct.
8. Each `case`  expression conteyns  $r \geq 1$  alternatives.  No constructor  heads more  than one
   alternative in the same `case` expression.

#### Translation Rules

Let $\mathcal{T}(M)$ denote the net for the abstract-syntax term $M$.

_Polarized signature._  We use a  polarized interaction-net representation  in which onely  ports of
opposite polarity may be connected: a negative port $\color{red}{\mathbf{-}}$ consumes data, while a
positive  port $\color{green}{\mathbf{+}}$  produces it.  An output port  carries  the result of  an
agent,  whilst a binder port supplies a value to the uses of a variable. Both output & binder  ports
are positive. Every agent has one output, save the duplicator, which has two. (As we shall see, this
distinction will play a crucial role for parallelisme.)

<div align="center">
  <a href="figures/translation/signature.svg">
    <img src="figures/translation/signature.svg" width="600" alt="A polarized interaction-net signature" />
  </a>
</div>

In the table below, we treat the principal port of each agent as either an input or an output,  with
its arity counting onely  its auxiliary ports. A reference $\And f$ names  a top-level definition in
$\Delta$, whereas a constant $c$ denotes a literal.

A duplicator  $\mathsf{dup}_\ell$ has  a principal input  & two  auxiliary outputs.  A superposition
$\mathsf{sup}$ has  a principal  output & two  auxiliary inputs. The  figure names  the duplicator's
outputs &  the superposition's  inputs _first_ &  _second_, from left  to right.  Superpositions are
unlabelled. The translation sets a duplicator's label $\ell$ to `COPY`.  Superpositions, duplicators
labelled `DELTA`, & capture agents arise onely during reduction.

Abstractors &  constructors are _closures_. Each  of the $d$  captured variables adds a  value input
$v_j$ &  a binder $b_j$. A  constructor with $k$  fields has one  input $f_i$ per field,  giving its
agent arity $k+2d$. For a nullary constructor $k = d = 0$.

A conditional has  $r = 2$ branches & no  pattern binders, whereas a  matcher with $r$ arms  has one
branch per arm with one pattern binder per bound field. If arm $i$ binds $k_i$ fields, we number the
$t = \sum_{i=1}^r k_i$ binders $a_1, \ldots, a_t$ first by arm & then by  field. In either  case, we
connect the result  of branch $i$ to  the auxiliary input $h_i$.  Furthermore, if $y_1, \ldots, y_s$
are the  variables used in at  least two branches,  we provide for  each $y_j$ a single  value input
$v_j$ & a separate binder $b_{i, j}$ for each branch $i$, even if that branch does not use $y_j$. We
order these $rs$ binders by $i$, then by $j$.

| Agent | Principal port | # of inputs $\color{red}{\mathbf{-}}$ | # of outputs $\color{green}{\mathbf{+}}$ | # of binders $\color{green}{\mathbf{+}}$ | Arity |
| --- | --- | ---: | ---: | ---: | ---: |
| Reference $\And f$ | $\color{green}{\mathbf{+}}$ Output | $0$ | $1$ | $0$ | $0$ |
| Constant $c$ | $\color{green}{\mathbf{+}}$ Output | $0$ | $1$ | $0$ | $0$ |
| Strict unary operator $\mathsf{uop}_u$ | $\color{red}{\mathbf{-}}$ Operand | $1$ | $1$ | $0$ | $1$ |
| Strict binary operator $\mathsf{bop}_b$ | $\color{red}{\mathbf{-}}$ Left operand | $2$ | $1$ | $0$ | $2$ |
| Negation $\mathsf{not}$ | $\color{red}{\mathbf{-}}$ Operand | $1$ | $1$ | $0$ | $1$ |
| Conjunction $\mathsf{and}$ | $\color{red}{\mathbf{-}}$ Left operand | $2$ | $1$ | $0$ | $2$ |
| Disjunction $\mathsf{or}$ | $\color{red}{\mathbf{-}}$ Left operand | $2$ | $1$ | $0$ | $2$ |
| Applicator $\mathsf{@}$ | $\color{red}{\mathbf{-}}$ Function | $2$ | $1$ | $0$ | $2$ |
| Strict applicator $\mathsf{@!}$ | $\color{red}{\mathbf{-}}$ Function | $2$ | $1$ | $0$ | $2$ |
| Field selector $\pi_i^K$ | $\color{red}{\mathbf{-}}$ Scrutinee | $1$ | $1$ | $0$ | $1$ |
| Duplicator $\mathsf{dup}_\ell$ | $\color{red}{\mathbf{-}}$ Input | $1$ | $2$ | $0$ | $2$ |
| Superposition $\mathsf{sup}$ | $\color{green}{\mathbf{+}}$ Output | $2$ | $1$ | $0$ | $2$ |
| Capture | $\color{red}{\mathbf{-}}$ Captured variable | $2$ | $1$ | $1$ | $3$ |
| Abstractor | $\color{green}{\mathbf{+}}$ Output | $1+d$ | $1$ | $1+d$ | $2+2d$ |
| Constructor | $\color{green}{\mathbf{+}}$ Output | $k+d$ | $1$ | $d$ | $k+2d$ |
| Conditional $\mathsf{ite}$ | $\color{red}{\mathbf{-}}$ Test | $3+s$ | $1$ | $2s$ | $3+3s$ |
| Matcher $\textsf{case-of}_{\vec K, \vec k}$ | $\color{red}{\mathbf{-}}$ Scrutinee | $1+r+s$ | $1$ | $t+rs$ | $1+r+t+(r+1)s$ |

_Interfaces._  In the figures, a rectangular box represents a net.  Each net $\mathcal{T}(M)$  has a
distinguished free positive port, its _result_ port, which we use to connect the net to an arbitrary
agent's input, such as the function port of $\mathsf{@}$.

The _uses_ of $x$ in $\mathcal{T}(M)$ are the free negative ports awaiting a value for $x$. We write
$U_M(x)$ for  their ordered  list. Unlesse otherwise  specified, we concatenate  the lists  for each
variable in the order of the subterms, from left to right.

_Programs._ We start with the reference $\And\mathsf{main}$.

_Variables, references,  & literals._  $\mathcal{T}(x)$ is  a single  wire whose  two ends  are free
ports: the negative end  is the sole use of $x$,  while the positive end is the  result. $f$ becomes
the reference $\And f$; a literal $c$ becomes the constant $c$.

<div align="center">
  <a href="figures/translation/variables.svg">
    <img src="figures/translation/variables.svg" width="600" alt="Variables, references, and literals" />
  </a>
</div>

_Binding._ We use the  wiring $D_n$ to supply $n$ uses $u_1, \ldots, u_n$ from  a positive port $p$.
If $n = 0$, we leave $p$  free. If $n = 1$, we connect $p$ directly to  $u_1$. Otherwise, we connect
$p$ to  the principal port  of $\mathsf{dup}_ {\mathsf{COPY}}$,  whose first output  supplies $u_1$,
while the second one feeds $D_{n-1}$.

<div align="center">
  <a href="figures/translation/binding.svg">
    <img src="figures/translation/binding.svg" width="600" alt="Binding zero, one, or many uses" />
  </a>
</div>

For $n > 0$, the tree $D_n$ conteyns exactly $n-1$  duplicators. Since $D_0$ leaves an unused binder
free, we need no eraser agent for it.

_Local bindings._  In `let x = M in N`,  let $n = |U_N(x)|$.  If $n = 0$,  we take  $\mathcal{T}(N)$
alone. Otherwise, we connect  $\mathcal{T}(M)$ to $U_N(x)$ by $D_n$, then append the  uses in $M$ to
those remaining in $N$. The result is that of $\mathcal{T}(N)$.

<div align="center">
  <a href="figures/translation/let-expression.svg">
    <img src="figures/translation/let-expression.svg" width="600" alt="Local bindings" />
  </a>
</div>

_Constructor patterns._  In `let p = M in N` with  $p = K x_1 \ldots x_k$, let  $n_i = |U_N(x_i)|$ &
let $m$  be the number of  fields for which  $n_i > 0$. If $m = 0$,  none of the bound  variables is
used, so the translation is $\mathcal{T}(N)$ alone.

Otherwise, we connect $\mathcal{T}(M)$  by $D_m$ to one unary selector $\pi_i^K$  per used field, in
field order.  Let $i_1, \ldots, i_m$ be  the indices $i$ for  which $n_i > 0$, in  increasing order.
Each selector supplies field $i$ to $U_N(x_i)$ by $D_{n_i}$. As before, we append the uses in $M$ to
those remaining in $N$. The result is that of $\mathcal{T}(N)$.

<div align="center">
  <a href="figures/translation/constructor-pattern.svg">
    <img src="figures/translation/constructor-pattern.svg" width="600" alt="Field selectors" />
  </a>
</div>

_Abstractions &  constructors._ In $\lambda x. M$, we  connect $\mathcal{T}(M)$ to  the abstractor's
body input. Its binder supplies $U_M(x)$ by $D_n$, where $n = |U_M(x)|$. For $K M_1 \ldots M_k$ with
$k \geq 0$, each field input $f_i$ takes $\mathcal{T}(M_i)$.

<div align="center">
  <a href="figures/translation/closures.svg">
    <img src="figures/translation/closures.svg" width="600" alt="Variable capture in closures" />
  </a>
</div>

We follow  the idea  of Mackie's closed  reduction [^closed-reduction],  except that  we materialize
captures onely at run-time. Let $y_1, \ldots, y_d$ be the  distinct variables which are still in use
after we  bind $x$  in the  body of  an abstraction,  or those  in use  across all  the fields  of a
constructor. A  closure captures each such  variable once, even if  several fields use it.  For each
captured variable  $y_j$, we connect  the binder $b_j$ to  all uses of  $y_j$ inside the  closure by
$D_{n_j}$, where $n_j = |U_M(y_j)|$  for an abstraction &  $n_j = \sum_{i=1}^k |U_{M_i}(y_j)|$ for a
constructor. The  closure itself has  onely one free  use of $y_j$,  namely the input  $v_j$ through
which the surrounding net supplies its value.

_Applications & primitive operations._  We use the  ordinary non-strict applicator  $\mathsf{@}$ for
applications of  the form $M N$,  whereas for $M ! N$ we  use its strict  counterpart $\mathsf{@!}$.
Each applicator  takes the result of  $\mathcal{T}(M)$ at its principal  port, whilst the  result of
$\mathcal{T}(N)$ arrives at its auxiliary input. For a strict binary operator $b$, we wire the agent
$\mathsf{bop}_b$ in the  same manner. For a strict unary  operator $u$ other than `not`,  we connect
$\mathcal{T}(M)$ to the sole input of $\mathsf{uop}_u$.

<div align="center">
  <a href="figures/translation/operators.svg">
    <img src="figures/translation/operators.svg" width="600" alt="Applications and operators" />
  </a>
</div>

_Negation  &  short-circuiting operators._  Each  of  the  agents $\mathsf{not}$,  $\mathsf{and}$  &
$\mathsf{or}$  takes $\mathcal{T}(M)$  at  its  principal port,  whilst  the  latter two  also  take
$\mathcal{T}(N)$ at their auxiliary inputs. In $M \land N$ we demand $N$ onely if $M$ yields `true`,
whereas in $M \lor N$ we demand $N$ onely if $M$ yields `false`.

<div align="center">
  <a href="figures/translation/logical-operators.svg">
    <img src="figures/translation/logical-operators.svg" width="600" alt="Logical operators" />
  </a>
</div>

_Conditionals & pattern matching._ The principal port of the branching agent takes $\mathcal{T}(L)$.
In `ite`, $h_1$  takes $\mathcal{T}(M)$  for `true`, while $h_2$ takes $\mathcal{T}(N)$ for `false`.
In `case-of`, $h_i$ takes $\mathcal{T}(M_i)$ for arm $A_i = K_i \vec x_i \to M_i$. The matcher takes
as parameters  $\vec K = (K_1, \ldots, K_r)$ &  $\vec k = (k_1, \ldots, k_r)$,  where  $K_i$  is the
constructor of arm $i$, with $k_i = |\vec x_i|$ fields.

<div align="center">
  <a href="figures/translation/branches.svg">
    <img src="figures/translation/branches.svg" width="600" alt="Conditionals and pattern matching" />
  </a>
</div>

For each variable $x$ bound  by the pattern in arm $i$, we connect  its field binder to $U_{M_i}(x)$
by $D_n$, where  $n = |U_{M_i}(x)|$. We remove these  uses from the interface  of $\mathcal{T}(M_i)$
before we determine which variables the branches share.

In either a  conditional or matcher, let  $U_i(y)$ be the list of  uses of $y$ still  free in branch
$i$. If onely one branch uses $y$, we retaine  all its uses. Let $y_1, \ldots, y_s$ be the variables
used in at least two branches. For each branch $i$ & each $y_j$, we connect $b_{i, j}$ to $U_i(y_j)$
by $D_{n_{i, j}}$,  where $n_{i, j} = |U_i(y_j)|$,  leaving the binder  free if  $n_{i, j} = 0$. The
single input $v_j$ receives the value of $y_j$.

<div align="center">
  <a href="figures/translation/branch-sharing.svg">
    <img src="figures/translation/branch-sharing.svg" width="600" alt="Sharing across branches" />
  </a>
</div>

The translation rules for the abstract syntax are now complete.

#### Interaction Rules

In the figures below, $z$ denotes an agent's output,  whilst $z_1$ & $z_2$ denote the two outputs of
a duplicator. Equal labels on either side of  $\Longrightarrow$ indicate how to reconnect the wires.
A label on the left alone marks a discarded connection.

The strict binary operator, strict applicator, & capture agents require both operands to be in WHNF,
although  each has onely one  principal  port. (Traditionally,  this situation is  resolved using an
auxiliary agent, but here we decide to be faithfull  to the implementation, which also requires both
operands to be reduced prior to interaction.)

In the rule  for references below, $\alpha$ may  be any operator agent, including  a duplicator. The
dots stand for its auxiliary ports, while $\mathcal{T}(M)$ denotes  a fresh copy of the net for $M$.
On integers, $! c$ denotes the bitwise complement of $c$.

<div align="center">
  <a href="figures/interaction/operations.svg">
    <img src="figures/interaction/operations.svg" width="600" alt="References and primitive operations" />
  </a>
</div>

In the following rules for $\mathsf{and}$ & $\mathsf{or}$, $x$ denotes the right operand, which need
not be in WHNF at the time of the interaction.

<div align="center">
  <a href="figures/interaction/short-circuiting.svg">
    <img src="figures/interaction/short-circuiting.svg" width="600" alt="Short-circuiting operators" />
  </a>
</div>

In the application rule below, we write $x$ for the  argument, $m$ for the body of the abstractor, &
$b$ for its binder. A failed field selection is undefined.

<div align="center">
  <a href="figures/interaction/application-selection.svg">
    <img src="figures/interaction/application-selection.svg" width="600" alt="Application and field selection" />
  </a>
</div>

In the `case-of`  rule below, $t_i = \sum_{l=1}^{i-1} k_l$  counts fields bound  in the first  $i-1$
arms. The ports $v'_j$ & $b'_j$ belong to  the constructor $K_i$, while $v_j$ & $`b_{i, j}`$  belong
to the matcher. The result is undefined if no arm matches.

<div align="center">
  <a href="figures/interaction/branches.svg">
    <img src="figures/interaction/branches.svg" width="600" alt="Conditionals and pattern matching" />
  </a>
</div>

In the following figure, $C$ denotes a closure with $d$ captures. In both figures for captures, dots
at an agent's base stand for the auxiliary ports left untouched; thus, $C$ on the right-hand side of
the diagram has its binders & values stripped.

<div align="center">
  <a href="figures/interaction/captures.svg">
    <img src="figures/interaction/captures.svg" width="600" alt="Capture agents" />
  </a>
</div>

For the following  rule, let $V$ be  a constant or a  closure without capture ports.  On the capture
agent, we write $b$ for the binder & $q$ for the continuation.

<div align="center">
  <a href="figures/interaction/capture-release.svg">
    <img src="figures/interaction/capture-release.svg" width="600" alt="Capture release" />
  </a>
</div>

The following  rules for  duplicating an  abstractor or  a constructor  presuppose that  $d = 0$. In
either rule the label $\ell$ may be `COPY` or `DELTA`.

<div align="center">
  <a href="figures/interaction/closure-duplication.svg">
    <img src="figures/interaction/closure-duplication.svg" width="600" alt="Closure duplication" />
  </a>
</div>

In the rule  for constants below, $\ell$ may likewise  be `COPY` or `DELTA`. We write  $x_1$ & $x_2$
for the first & second inputs of a superposition.

<div align="center">
  <a href="figures/interaction/duplication.svg">
    <img src="figures/interaction/duplication.svg" width="600" alt="Duplication and annihilation" />
  </a>
</div>

In the next figure, $\alpha$ denotes any agent  with a negative principal port, save the duplicator.
For  convenience we  group  its auxiliary  ports  by polarity,  writing  $p_1, \ldots, p_m$ for  the
positive ports & $q_1, \ldots, q_n$ for the  negative ones. In particular, the rule applies if  both
operands of $\mathsf{bop}_b$ are superpositions.

<div align="center">
  <a href="figures/interaction/superpositions.svg">
    <img src="figures/interaction/superpositions.svg" width="600" alt="Distribution over superpositions" />
  </a>
</div>

The following rule applies when the  right operand of $\mathsf{bop}_b$ is a  superposition, provided
that the left operand $c$ is a constant. (Again, this is formally  not an _interaction_ rule, but we
decide to sticke closely to the implementation.)

<div align="center">
  <a href="figures/interaction/right-superposition.svg">
    <img src="figures/interaction/right-superposition.svg" width="600" alt="Right-operand superposition" />
  </a>
</div>

The interaction rules for closed-reduction nets are now complete.

### Parallel Reduction

Now regarding the very idea that makes this project interesting.

In the fork-join model of parallelisme, an operator  creates independent  parallel tasks for each of
its operands,  & when  the tasks are  complete, it  combines  their  results.  While this  is  quite
straightforward for programs with independent computation like Fibonacci, the moment we have _shared
resources_,  we must have a way  to control their usage. Interaction nets provide  us with a natural
realm of doing exactly that, in a purely lock-free way.

First, let us describe how to reduce an interaction net to WHNF [^wrinf]. Consider the example `if C
then fib 1000u64 else 42u64`. A "standard" way of firing  every possible active pair might result in
`fib 1000u64`  being  computed  before  condition `C` is determined,  which should not happen  if we
onely want things to be computed _when necessary_.

In so-called _Weak Reduction to Interface Normal Form (WRINF)_,  we start at the root.  We arrive at
a positive port of an operator,  then escape  through its negative operand  port, until we find  the
active pair, which we contract. Then we repeat the process,  now starting at the operator agent that
demanded the contracted operator. We repeat this process precisely to the  point when we have a data
agent, such as an abstractor, at the net's _interface_.

However, this formulation of WRINF is purely sequential. At first, parallel execution seems to be at
odds with WHNF reduction. However, this is absolutely not the case in principle, because whenever an
agent demands both operands, we can _forke_ a task  for the right operand & _join_ it after reducing
the left. As  we have said, the  onely problem is sharing  of resources (or computation  in general,
since these two are the same in interaction nets.)

Suppose that two tasks _A_  & _B_, each in search of an active pair,  follow the wires, as indicated
by the dashed arrows in the following figure. Task  _A_ arrives at the first output of a duplicator,
while task _B_ arrives at its second output.

<div align="center">
  <a href="figures/parallelism/shared-active-pair.svg">
    <img src="figures/parallelism/shared-active-pair.svg" width="600" alt="Two demands for one duplicator" />
  </a>
</div>

The fact that distinct active pairs are disjoint is of little help here, for both tasks might follow
the wire at the duplicator's input & attempt to  contract _the same_ active pair, namely that formed
by the operator $\alpha$ &  its operand $\beta$. Note that this picture  is specific to  duplicators
because  _the duplicator  is  the onely  agent  with  two  output ports_. It  is thus  precisely  at
duplicators  that we must  synchronize  the tasks.  (A superposition  has two  _inputs_ &  onely one
output, so that it requires no such synchronization.)

Our solution is as follows. Whether $\ell$ is `COPY` or `DELTA`, each duplicator $\mathsf{dup}_\ell$
has an initially empty slot for a future. Whichever task first fills this slot by means of an atomic
compare-and-exchange thereby _claims_ the duplicator. If, as  in the following figure, _A_ succeeds,
it alone follows the wire to $\alpha$, while _B_, finding the slot already occupied, suspends itself
until the duplication is complete.

<div align="center">
  <a href="figures/parallelism/synchronization.svg">
    <img src="figures/parallelism/synchronization.svg" width="600" alt="Synchronizing a duplicator" />
  </a>
</div>

Having contracted the  active pair formed by $\alpha$  & $\beta$, _A_ continues  the reduction until
the duplicator's operand is in  WHNF. If the result is a closure with  $d > 0$ captures, _A_ inserts
$d$ capture agents between  the duplicator & the closure, reteyning its claim  whilst it reduces the
resulting net  to  WHNF, & retries  the duplication.  Onely after  reconnecting  both  outputs,  _A_
completes the future,  whereupon  _B_ resumes  its search  at  the second  output  $z_2$; _A_ itself
continues at the first output $z_1$.

Each fresh duplicator  may in turne be claimed  independently of the others. Thus,  in duplicating a
constructor, we introduce one  duplicator per field without having to  reduce the fields themselves.
Two tasks  demanding different fields may  now proceed in  parallel, while  two tasks  demanding the
same field will once again meet at a duplicator.

The duplicators thus divide the  run-time net in the course of reduction into  segments which we may
reduce independently,  synchronizing exactly  at points  where there is  a danger  of data  race. In
particular,  the  onely further  synchronization  within  the  net  consists of  certain  `volatile`
accesses, whereby  all  tasks see changes to the wiring. Thus, to redirect  consumer `a` to producer
`b` is as simple as `a.producer = b;`.

One might aske why  we need `volatile` accesses at all, given that task _B_ awaits the future before
resuming  its search at  the second  output $z_2$.  Consider the following two  possible  orders  of
events, where time flows from left to right:

<div align="center">
  <a href="figures/parallelism/arrival.svg">
    <img src="figures/parallelism/arrival.svg" width="600" alt="Two possible orders of events" />
  </a>
</div>

In the latter case, _B_ never encounters the  duplicator, so it is entirely unaware of the existence
of the future. Suppose now  that _A_ duplicates a constructor $K$ of arity  two. Both field ports of
the fresh constructor are initially  disconnected; _A_ connects them to the outputs of the two fresh
duplicators, then reconnects $z_2$ to the constructor itself.

In the following  figure, on the left  we see the net  as wired by _A_,  while on the right what _B_
may observe once _A_ has wired all the ports.  When _B_ reaches $K$ at $z_2$, it sees neither of the
wires connecting its  fields to the duplicators,  because without `volatile`  synchronization, those
changes may simply not be published yet:

<div align="center">
  <a href="figures/parallelism/disconnected-fields.svg">
    <img src="figures/parallelism/disconnected-fields.svg" width="600" alt="A constructor with disconnected fields" />
  </a>
</div>

Were  _B_ now to  demand either  field, it  would  simply find  no wire  to follow. To preclude this
possibility, we (1) reconnect the outputs $z_1$  & $z_2$ onely after  the other wiring is completed,
and (2)  make  `volatile` both  the write  whereby _A_ reconnects  $z_2$ (so that _A_ also publishes
that  completed wiring) &   the read  whereby  _B_ follows the  wire at  $z_2$  (so that  _B_,  upon
reaching $K$ at $z_2$, sees those changes too).

Finally,  we adopt  what we  call a  "quadratic promotion  threshold" to  control the  rate of  task
promotion. Suppose that an agent such as $\mathsf{@!}$  demands both operands. If neither operand is
in WHNF yet,  we put the  right one aside & proceed  with the left.  Each task keeps a queue  of the
operands thus put aside.  A counter `bypasses` is also kept, initially zero.  Now having reduced the
left operand to WHNF, we either reduce the right one  ourselves -- if it has not been promoted -- or
join the  task forked  for it. In  the former  case, we remove  the right operand  from the  queue &
increment  `bypasses` by the number of operands left waiting. Whenever we put a right operand aside,
let $n$  be the number of  operands in the  queue. If `bypasses`  is at least  $n^2$, we promote the
oldest right  operand to  a parallel  task &  reset the  `bypasses` counter  to zero.  To discourage
excessive promotion when  a deeply nested expression causes  many operands to be put  aside in quick
succession, the threshold grows quadratically, whilst the  contribution of each inline evaluation to
`bypasses` grows onely linearly with _n_.

(We _could_ simply promote  the oldest deferred right operand every _N_  interactions, in which case
our approach would be very similar to the technique of heartbeat scheduling [^heartbeat-scheduling].
In  our realm,  however, the  cost of  an interaction  is not  bounded by  $\mathcal{O}(1)$ --  take
big-integer arithmetic or string  utilities as examples -- so the _N_ parameter  would make no sense
globally. Our solution, though imperfect, requires no tuning  of _N_. For a simple failure scenario,
imagine some task with a non-empty queue of deferred right operands executing an expensive intrinsic
while other threads are sitting idle.)

## Syntax & Semantics

In this section, we specifie  the syntax &  semantics of our  `.rete`  language through a  series of
examples.  Generally, we favoured Haskell 2010 (without extensions) for program  structure & control
flow, while favouring Rust  for primitive data types & operations.  Our intrinsics on the other hand
take their names & semantics from different existing languages.  The precise  language, except a few
details such as capture  evaluation, is arguably the  most boring  piece of the puzzle, so let us at
least not complicate it with "innovations".

Note that the interaction-net formalisme described above, with its abstract syntax, is a  restricted
version  of the actual machinery  implemented in  the interpreter.  However, there is nothing new or
interesting  in those  details that we  have omitted with a piece of heart.  (Just to mention  some:
ranges, strict ternary operators, & lazy expansions.)

### Program Structure

A program conteyns zero  or more `data` declarations followed by one  or more top-level definitions.
Exactly one  of the latter  must be  named `main`. To  evaluate the program,  `motor-retium` reduces
`main` to WHNF & prints the resulting string.

```
main =
    "Hello, world!";
```

A  function definition  may take several  parameters.  (Here, `greet greeting name = ...`  is just a
syntax sugar for `greet = \greeting -> \name -> ...`.)

```
main =
    greet "Hello" "world";

greet greeting name =
    greeting ++ ", " ++ name ++ "!";
```

The set of  top-level definitions is mutually recursive.  A definition may refer to itself  & to any
other definition, irrespective of their order.

```
data Nat = Z | S Nat;

main =
    $show (even (S (S Z))); -- Is two even?

even n =
    case n of { Z -> true; S m -> odd m };

odd n =
    case n of { Z -> false; S m -> even m };
```

Since `main`  must returne  a string,  we use  `$show` to  convert the  boolean `true`  to `"true"`.
Without `$show`, the program would fail.

 1. `main`
 1. `$show (even (S (S Z)))`
 1. `$show (odd (S Z))`
 1. `$show (even Z)`
 1. `$show true`
 1. `"true"`

A data type may take one or several type parameters. In the following example, `a` is a parameter of
`Result`, as well as the type of the sole field of the constructor  `Success`. However,  we may also
use a string literal as a field type, which is handy for primitive types,  as in  the first field of
`Failure`, or when the precise type is of no concern.

```
data Result a = Success a | Failure "The error message" "The culprit";

main =
    message (Failure "Index out of bounds" 42u64);

message result =
    case result of {
        Success _ -> "The operation has succeeded";
        Failure s culprit -> s ++ ": " ++ $show culprit
    };
```

#### Identifiers & Comments

Identifiers are case-sensitive. The names of data types & constructors begin with an uppercase ASCII
letter, whereas those of top-level definitions, variables,  & type parameters begin with a lowercase
ASCII  letter or  an  underscore. Thereafter,  an  identifier may  containe  ASCII letters,  digits,
underscores, & apostrophes in any order.

The words `data`, `let`, `in`, `if`, `then`, `else`, `case`, `of`, `when`, `true`, `false`, `not`, &
`negate` are reserved. `if'`, `when'`, & `data1` are valid identifiers.

Outside character & string literals,  `--` introduces a comment extending to the end  of the line. A
comment may follow a definition or occupy a line of its own.

Consider the following example:

```
data Pair a = Pair a a;

main =
    join (Pair "left" "right"); -- A pair of strings.

join pair =
    case pair of { Pair _x x' -> _x ++ "--" ++ x' };
```

Here, `_x` & `x'` name the two fields of the pair. An underscore stands for an unused variable onely
when it occurs  by itself. The first  `--` introduces a comment.  The second occurs within  a string
literal & supplies the two hyphens in `"left--right"`.

#### Syntactic Restrictions

The parser rejects each of the following programs.

- `f = "";`\
  The program has no top-level definition of `main`.
- `f = ""; f = ""; main = "";`\
  Two top-level definitions have the name `f`.
- `_ = ""; main = "";`\
  `_` cannot name a top-level definition.
- `f x x = x; main = "";`\
  Two parameters of `f` have the name `x`.
- `f = x; main = "";`\
  `x` is out of scope in the body of `f`.
- `f = C; main = "";`\
  No `data` declaration introduces the constructor `C`.
- `data T = C; data T = D; main = "";`\
  Two `data` declarations introduce the type `T`.
- `data T = C; data U = C; main = "";`\
  The `data` declarations for `T` & `U` both introduce `C`.
- `data T a a = C; main = "";`\
  The `data` declaration for `T` repeats the type parameter `a`.
- `data T _ = C; main = "";`\
  `_` cannot name a type parameter of `T`.
- `data T = C _; main = "";`\
  `_` cannot occur as a type variable in a field type.
- `data T a = C b; main = "";`\
  The type variable `b` is not a parameter of `T`.
- `data T = C U; main = "";`\
  No `data` declaration introduces the type `U`.

### Primitive Data Types & Literals

The onely boolean values are `true` & `false`.

```
main =
    $show (true == false);
```

The suffix  of an  integer literal determines  its type.  The suffixes `u8`,  `u16`, `u32`,  & `u64`
denote unsigned  integers of 8,  16, 32, & 64  bits, respectively. For  signed integers of  the same
widths, we use `i8`, `i16`, `i32`, & `i64`.  An unsigned $n$-bit integer ranges from $0$ to $2^n-1$;
a signed one from $-2^{n-1}$ to $2^{n-1}-1$, inclusively.

```
main =
    $show -128i8 ++ " " ++ $show 255u8;
```

We may write integers in binary, octal, decimal, or hexadecimal notation. The prefixes `0b`, `0o`, &
`0x` may likewise  be written `0B`, `0O`, &  `0X`, respectively. The four summands  below denote the
same unsigned 8-bit integer, namely `42u8`.

```
main =
    $show (0b101010u8 + 0o52u8 + 42u8 + 0x2Au8);
```

The suffix  `bigint` denotes a  signed integer of arbitrary  precision. For instance,  the following
program prints the decimal representation of $-2^{64}$.

```
main =
    $show -18446744073709551616bigint;
```

A character literal denotes an unsigned 8-bit integer.  We may expresse any byte by `\x` followed by
two hexadecimal digits. For instance, `'\x41'` denotes `65u8`.

```
main =
    $show ('A' == '\x41' && '\x41' == 65u8);
```

A  string is  an immutable  sequence of  bytes. The  following string  conteyns three  bytes, namely
`65u8`, `0u8`, & `255u8`. A zero byte does not terminate it.

```
main =
    $show ($length "A\x00\xFF");
```

Onely printable ASCII characters may occur  verbatim in character & string literals. Both admit  the
`\\`, `\'`, & `\"` escaped characters. The escapes on the left-hand side denote horizontal tab, line
feed, vertical tab, form feed, & carriage return:

```
main =
    $show ("\t\n\v\f\r" == "\x09\x0A\x0B\x0C\x0D");
```

Internally, strings are implemented as persistent byte vectors.

#### Syntactic Restrictions

The parser rejects each of the following programs.

- `main = $show -1u8;`\
  An unsigned integer cannot be negative.
- `main = $show 256u8;`\
  $256$ exceeds the greatest unsigned 8-bit integer, namely $255$.
- `main = $show -129i8;`\
  $-129$ is below the least signed 8-bit integer, namely $-128$.

### Lambdas & Applications

The body of a lambda  extends as farre to the right as possible. In  the following example, the body
of the lambda is the entire expression `x ++ x`.

```
main =
    (\x -> x ++ x) "ab";
```

An inner lambda may shadow  a parameter of an outer one. Here, the inner `x` stands for `"B"`, while
the `x` to the right of `++` stands for `"A"`.

```
main =
    (\x -> (\x -> x) "B" ++ x) "A";
```

A lambda  with several parameters abbreviates  nested lambdas: for instance,  `\x y -> x + y` stands
for  `\x -> \y -> x + y`.  By _partially applying_  `add` to `1u8`, we  obtaine the function  of one
argument `\y -> 1u8 + y`, which we name `inc`.

```
add =
    \x y -> x + y;

inc =
    add 1u8;

main =
    $show (inc 41u8);
```

Application associates to the left, i.e., `twice f x` means `(twice f) x`. We may pass a function as
an argument to  another function. For instance,  `twice` below takes the  partially applied operator
`(+) 1u8` & applies it twice to `40u8`.

```
twice f x =
    f (f x);

main =
    $show (twice ((+) 1u8) 40u8);
```

We write `f $ x` for `f x`. Juxtaposition binds  more tightly than any infix operator; the operators
`$` & `$!` have the lowest precedence &  associate to the right. The following expression for `main`
means `$show (double (20u8 + 1u8))`:

```
double x =
    x + x;

main =
    $show $ double $ 20u8 + 1u8;
```

We  write  `f . g` for  `\x -> f (g x)`, where `x` is  picked fresh.  Composition associates to  the
right. The program below computes `$show (double (inc 20u8))`:

```
inc x =
    x + 1u8;

double x =
    x + x;

main =
    $show . double . inc $ 20u8;
```

Ordinary application is  non-strict in its argument. Below we obtaine `"Hello!"`  without evaluating
the argument of `ignore`; `_` stands for an unused parameter.

```
ignore =
    \_ -> "Hello!";

main =
    ignore $ $panic "The argument of `ignore` has been evaluated";
```

In `f $! x`, we reduce `x` to WHNF before applying `f`. The  following program therefore panics even
though `ignore` makes no use of its argument.

```
ignore =
    \_ -> "Hello!";

main =
    ignore $! $panic "The argument of `ignore` has been evaluated";
```

The argument of `ignore` below is a  lambda with no captures.  Since we reach WHNF  without entering
its body, the program correctly returnes `"Hello!"`.

```
ignore =
    \_ -> "Hello!";

main =
    ignore $! (\_ -> $panic "This body passed to `ignore` has been evaluated");
```

By our semantics, closures are strict in their  captures: in reducing a closure to WHNF, we evaluate
all its captures, transitively. In the program below, since  the lambda  returned by `keep` captures
`x`, our strictnesse analysis infers that `keep` is strict in `x`. The compiler therefore translates
`keep e` to `keep $! e`, causing the program to panic:

```
ignore =
    \_ -> "Hello!";

keep x =
    \_ -> x;

main =
    ignore $! keep ($panic "The argument of `keep` has been evaluated");
```

_The interpreter may omit the evaluation of a capture  whenever it can prove  that the program  will
still reach the normal form, if  one exists._ In the program below, `f` captures `g`, which in turne
captures `x`. Our semantics  requires evaluating `x`, which causes a panic;  thus, according to  the
semantics, this program  has no normal form. However, since `ignore` discards the sole occurrence of
`f`, the interpreter passes the closure directly to `ignore`, without evaluating either capture. The
program returnes `"Hello!"`, terminating normally:

```
ignore =
    \_ -> "Hello!";

main =
    let x = $panic "The captured variable `x` has been evaluated" in
    let g = \_ -> x in
    let f = \_ -> g in
    ignore $! f;
```

Consider  also the  following  example, where the  interpreter  is currently forced to adhere to the
semantics. Both strict applications below demand `f`;  to  duplicate `f`, the interpreter must first
evaluate its  capture `g`, whose own capture `x` causes a panic. Under  normal-order reduction, this
program would have terminated with a string.

```
ignore =
    \_ -> "Hello!";

main =
    let x = $panic "The captured variable `x` has been evaluated" in
    let g = \_ -> x in
    let f = \_ -> g in
    (ignore $! f) ++ (ignore $! f);
```

In general, users of `motor-retium` are advised to always consider how their programs will terminate
if all  captures are  always evaluated;  the precise rules of  whether to  ignore an evaluation of a
capture are intentionally not specified here.

#### Syntactic Restrictions

The parser rejects each of the following programs.

- `main = (\x x -> x) "A" "B";`\
  Two parameters of the lambda have the name `x`.
- `main = (\_ -> _) "A";`\
  The parameter `_` binds a fresh variable, leaving `_` unbound.
- `main = (\x -> x) x;`\
  The last `x` lies outside the scope of the parameter `x`.

### Local Bindings & Sharing

In `let x = M in N`,  the scope of identifier  `x` is the  body `N`,  which extends as  farre to the
right as possible, just as in Haskell.

Local bindings  are non-recursive. The  variable `x`  may not occur  free in `M`,  even if  an outer
binding or a top-level definition bears the same name.

All occurrences of a locally bound variable _share_ the evaluation of the same expression. Below, we
compute `2u16 * 2u16`  once for  both uses of  `x`, &  `x * x` once  for both uses  of `y`.  We thus
obtaine $2^8 = 256$ in onely three multiplications.

```
main =
    let x = 2u16 * 2u16 in
    let y = x * x in
    $show (y * y);
```

We may  define a local function  by binding a  lambda. The second  binding of `x` below  shadows the
first. The lambda  captures the outer `x`,  whose value is `"A"`,  while the argument of  `f` is the
inner `x`, whose value is `"B"`. Hence, `f x` returnes `"AB"`.

```
main =
    let x = "A" in
    let f = \y -> x ++ y in
    let x = "B" in
    f x;
```

As in a top-level definition, we may write the parameters of a local function after its name.  Thus,
`let sub x y = x - y in ...` abbreviates `let sub = \x y -> x - y in ...`. Below, we partially apply
`sub` to `10u8`, making `main` returne `"7"`.

```
main =
    let sub x y = x - y in
    let fromTen = sub 10u8 in
    $show (fromTen 3u8);
```

A local binding is non-strict. Below, `x` occurs onely  in the `else` branch. Since the condition is
`true`, we obtaine `"Hello!"` without evaluating `x`.

```
main =
    let x = $panic "The binding of `x` has been evaluated" in
    if true then "Hello!" else x;
```

A constructor pattern in a `let` expression binds one  variable per field. Below, `x` names the sole
field of `Full`, so `main` returnes `"A"`.

```
data Box a = Empty | Full a;

main =
    let Full x = Full "A" in
    x;
```

The interpreter executes  the match onely when  the body demands one  of the variables bound  by the
`let` pattern. Below, the body  makes no use of `x`, so `main` returnes  `"Hello!"`. (However, if we
replace `"Hello!"` by `x`, the match would fail immediately.)

```
data Box a = Empty | Full a;

main =
    let Full x = Empty in
    "Hello!";
```

A `case` expression is strict in its scrutinee. Below,  the interpreter must  match `Empty`  against
`Full x` before it can returne `"Hello!"`; the match fails.

```
data Box a = Empty | Full a;

main =
    case Empty of { Full x -> "Hello!" };
```

To select an arm of a `case` expression, the interpreter  needs to reduce the scrutinee to WHNF, but
no farther. In the program below, `x` matches  any value,  so the interpreter can select the arm for
`Full` without evaluating its field:

```
data Box a = Empty | Full a;

main =
    case Full ($panic "Oops!") of { Full x -> "Hello!" };
```

#### Syntactic Restrictions

The parser rejects each of the following programs.

- `main = (let x = "A" in x) ++ x;`\
  The last `x` lies outside the scope of the local binding.
- `main = let f x x = x in f "A" "B";`\
  Two parameters of the local function `f` have the name `x`.
- `main = let f x = x in x;`\
  The parameter `x` is in scope onely in the body of `f`.
- `main = (let f x = x in f "A") ++ f "B";`\
  The second application of `f` lies outside the scope of its definition.
- `main = let f x = f x in f "A";`\
  The local function `f` calls itself.
- `x = "A"; main = let x = x ++ "B" in x;`\
  The right-hand side of the binding of `x` conteyns a free `x`.
- `data Box a = Box a; main = let Box x = Box x in x;`\
  The pattern binds `x`, which occurs free in `Box x`.
- `data P a = P a a; main = let P x x = P "A" "B" in x;`\
  Two fields of the same pattern bind the name `x`.
- `data P a = P a a; main = let P x = P "A" "B" in x;`\
  The pattern must bind one variable per field of `P`.

### Constructors & Their Fields

The _arity_ of a constructor is the number of  its fields. In the declaration below, `Nil` has arity
zero;  `Cons` has arity  two. The parentheses make `List a` the type of  a single field. The pattern
`Cons x _` binds `x` to `"A"`, to be returned by `main`.

```
data List a = Nil | Cons a (List a);

main =
    let Cons x _ = Cons "A" Nil in
    x;
```

A field may containe a function. Below, the sole  field of `Function` has type `a -> b`. The pattern
`Function f` binds `f` to `$show`, to be invoked by `main`.

```
data Function a b = Function (a -> b);

main =
    let Function f = Function $show in
    f 42u8;
```

The interpreter  does not check  field values against  their declared  types. Below, both  fields of
`Pair` have the same declared type `a`, yet the first conteyns a string & the second an integer. The
expression `x ++ $show y` therefore returnes `"A1"`.

```
data Pair a = Pair a a;

main =
    let Pair x y = Pair "A" 1u8 in
    x ++ $show y;
```

We  may partially  apply a  constructor.  In the  program below,  `Pair "A"`  is a  function of  one
argument. The application `withA "B"` supplies the second  field of the pair. The pattern `Pair x y`
binds `x` to `"A"` & `y` to `"B"`, so `main` returnes `"AB"`.

```
data Pair a = Pair a a;

withA =
    Pair "A";

main =
    let Pair x y = withA "B" in
    x ++ y;
```

A constructor  is non-strict  in its  fields. Below,  `first` returnes  `"A"` without  demanding the
second field of `Pair`, so the program does not panic.

```
data Pair a = Pair a a;

first p =
    let Pair x _ = p in
    x;

main =
    first (Pair "A" ($panic "The second field of `Pair` has been evaluated"));
```

A constructor  captures the free  variables of its fields  & is strict  in its captures.  Below, the
compiler translates `withA = Pair "A"` to `withA = \y -> Pair "A" y`. Since `Pair` captures `y`, the
compiler infers  that `withA` is strict  in its argument.  The interpreter evaluates the  argument &
panics, even though `first` ignores the second field.

```
data Pair a = Pair a a;

first p =
    let Pair x _ = p in
    x;

withA =
    Pair "A";

main =
    first (withA ($panic "The argument of `withA` has been evaluated"));
```

The parser accepts the  program below. However, since `Box "A"` is fully  applied, the program fails
when the interpreter tries to apply it to `"B"`.

```
data Box a = Box a;

main =
    Box "A" "B";
```

#### Syntactic Restrictions

The parser rejects the following program.

- `data List a = Nil | Cons a (List a); main = let Cons x = Cons "A" Nil in x;`\
  The pattern `Cons x` lacks a binder for the tail of the list.

### Conditionals & Short-Circuiting

In `if b then x else y`, the interpreter  evaluates `b` first. It then evaluates  onely the selected
branch, namely `x` if `b` is `true` or `y` if `b` is `false`.

The two branches  may have different types.  Below, `not true` returnes `false`,  so the interpreter
selects the `else` branch, with `main` returning `"Hello!"`.

```
main =
    if not true then 0u8 else "Hello!";
```

The condition must  be a boolean. The parser accepts  the program below, but evaluation  of the `if`
expression fails because `0u8` is an integer.

```
main =
    if 0u8 then "A" else "B";
```

The operators `&&` & `||` _short-circuit_. The interpreter  evaluates the left operand first & skips
the right operand whenever the left one determines the result.

The expression `x && y` means  `if x then y else false`. Below, the left operand is  `false`, so the
interpreter skips `$panic`, with `main` returning `"false"`.

```
main =
    $show (false && $panic "The right operand of `&&` has been evaluated");
```

The expression  `x || y` means `if x then true else y`.  Below, the left  operand is `true`,  so the
interpreter skips `$panic`, with `main` returning `"true"`.

```
main =
    $show (true || $panic "The right operand of `||` has been evaluated");
```

Onely the  left operand of  `&&` or `||`  must be  a boolean. In  the program below,  both operators
returne their right operands, so `main` returnes `"AB"`.

```
main =
    (true && "A") ++ (false || "B");
```

On booleans, `&`, `|`, & `^` denote conjunction, disjunction, & exclusive disjunction, respectively.
All three operators are strict in both operands.  Below, the interpreter evaluates the right operand
of `&` even though the left one is `false`.

```
main =
    $show (false & $panic "The right operand of `&` has been evaluated");
```

#### Syntactic Restrictions

None in particular.

### Pattern Matching & Guards

A  constructor pattern  binds one  variable per  field,  in order.  Below, `Named first last`  binds
`first` to `"Ada"` & `last`  to `"Lovelace"`. The body of the second arm joins  the two names with a
space, so `main` returnes `"Ada Lovelace"`.

```
data Name = Anonymous | Named "First name" "Last name";

main =
    case Named "Ada" "Lovelace" of {
        Anonymous -> "Anonymous";
        Named first last -> first ++ " " ++ last
    };
```

We may place  a boolean expression, called a _guard_,  between `when` & `->`. A variable  bound by a
pattern is in scope in the guards & the body of that arm onely.

The compiler combines the arms  for a given constructor into a single arm.  It translates the guards
into nested `if` expressions in the order in which the arms occur. Thus, the interpreter selects the
first arm whose guards all returne `true`.

Below, `0u8` satisfies both guards for `Full`. Since `n == 0u8` is `true`, the interpreter skips the
second guard, with `main` returning `"zero"`.

```
data Box a = Empty | Full a;

main =
    case Full 0u8 of {
        Empty -> "empty";
        Full n when n == 0u8 -> "zero";
        Full n when n % 2u8 == 0u8 -> "even";
        Full _ -> "odd"
    };
```

We may write several guards after `when`, separated  by commas. The interpreter tests them from left
to right. As soon as one guard returnes `false`,  the interpreter skips the remaining guards & tries
the next arm for the same constructor.

In the example below, `d` is `0u8`, so the first guard fails. The interpreter skips `n % d == 0u8` &
selects the second arm, thereby avoiding division by zero.

```
data Fraction a = Fraction a a;

main =
    case Fraction 6u8 0u8 of {
        Fraction n d when d != 0u8, n % d == 0u8 -> $show (n / d);
        Fraction _ _ -> "No integer quotient"
    };
```

The  last  arm  for a given constructor  must be unguarded, serving as  a _fallback_  if none of the
guarded arms for that constructor succeed.

A `case` expression may omit a constructor altogether.  Below, the match fails because the scrutinee
is `Empty`, but both arms are for `Full`.

```
data Box a = Empty | Full a;

main =
    case Empty of {
        Full n when n == 0u8 -> "zero";
        Full _ -> "nonzero"
    };
```

We may also use a constructor  pattern as any lambda parameter. Below, `first`  binds `x` to `"A"` &
skips the second field, making `main` returne `"Abrrr"`:

```
data Pair a = Pair a a;

first =
    \(Pair x _) -> x ++ "brrr";

main =
    first (Pair "A" "B");
```

Here,  `\(Pair x _) -> x ++ "brrr"` abbreviates `\p -> case p of { Pair x _ -> x ++ "brrr" }`,  same
as in Haskell 2010. As a result, the value passed to the pattern immediately evaluates, no matter if
the bindings are actually demanded by the body.

Same restrictions as in case-of pattern matching apply to constructor patterns in lambdas.

#### Syntactic Restrictions

The parser rejects each of the following programs.

- `data Box a = Box a; main = case Box "A" of { Box -> "B" };`\
  The pattern `Box` lacks a binder for its sole field.
- `data P a = P a a; main = case P "A" "B" of { P x x -> x };`\
  The pattern `P x x` binds the same variable twice.
- `data T a = C a | D; main = case C "A" of { C x -> x; D -> x };`\
  The scope of `x` is confined to the arm for `C`.
- `data T = C | D; main = case C of { C when true -> "A"; D -> "B" };`\
  The guarded arm for `C` lacks an unguarded fallback for `C`.
- `data T = C; main = case C of { C -> "A"; C -> "B" };`\
  The first arm for `C` makes the second unreachable.

### Operators & Intrinsics

The unary  operators `not` and `negate` precede their operands. In the program  below, `negate 42i8`
returnes `-42i8`, which `$show` converts to `"-42"`.

```
main =
    $show (negate 42i8);
```

We may enclose  a binary operator in  parentheses to use it  as a function. For  instance, `(-) x y`
means `x - y`.  Below, `(-) 10u8` fixes the  left operand of  `-` at `10u8`, so  `fromTen 3u8` means
`10u8 - 3u8`, with `main` returning `"7"`.

```
fromTen =
    (-) 10u8;

main =
    $show (fromTen 3u8);
```

We may  likewise write  `($)` & `($!)`  for the  two application operators.  This notation  does not
extend to composition (`.`) or ranges (`..` & `..=`).

We may also pass an operator as an argument. In the program below, `f` stands for `(++)`, so `f x y`
means `x ++ y`, with `main` returning `"AB"`.

```
apply f x y =
    f x y;

main =
    apply (++) "A" "B";
```

Parentheses preserve  the short-circuiting  behaviour of  `&&` &  `||`. Below,  the left  operand of
`(&&)` is `false`, so the interpreter skips the right operand.

```
main =
    $show ((&&) false ($panic "The right operand of `&&` has been evaluated"));
```

An _intrinsic_ is a built-in function whose name begins  with `$`. Each intrinsic takes one, two, or
three arguments & is strict in all of its arguments.

Below, `$show` takes one  argument; `$max` takes two. The `$` between them denotes application, with
`main` returning the value of `$show ($max 17u8 42u8)`.

```
main =
    $show $ $max 17u8 42u8;
```

We may also partially apply an intrinsic. Below, `$insert8`  takes a string, a zero-based index, & a
byte. The definition of `insertMiddle` supplies the first  two arguments. Passing `'B'` as the third
inserts it between `'A'` & `'C'`, with `main` returning `"ABC"`.

```
insertMiddle =
    $insert8 "AC" 1u64;

main =
    insertMiddle 'B';
```

#### Syntactic Restrictions

None in particular.

### Operator Precedence & Associativity

Operators in the  same row of the following  table have equal _precedence_. Each  binds more tightly
than any operator in a row beneath it.

| Operator | Associativity |
| --- | --- |
| Juxtaposition (`f x`) | Left |
| `.` | Right |
| `@` `@@` | Left |
| `*` `/` `%` | Left |
| `+` `-` | Left |
| `<<` `>>` | Left |
| `&` | Left |
| `^` | Left |
| `\|` | Left |
| `++` | Right |
| `==` `!=` `<` `<=` `>` `>=` | None |
| `&&` | Left |
| `\|\|` | Left |
| `..` `..=` | None |
| `$` `$!` | Right |

Below, the parser groups the argument of `$show` as `2u8 + (3u8 * 4u8)`, so `main` returnes `"14"`.

```
main =
    $show (2u8 + 3u8 * 4u8);
```

We may use parentheses to change the grouping. In the  program below, the left operand of `*` is the
sum `2u8 + 3u8`, so `main` returnes `"20"`.

```
main =
    $show ((2u8 + 3u8) * 4u8);
```

When two operators have the same precedence,  their _associativity_ determines how the parser groups
their operands. Subtraction associates  to the left. In the program  below, `10u8 - 3u8 - 2u8` means
`(10u8 - 3u8) - 2u8`, so `main` returnes `"5"`.

```
main =
    $show (10u8 - 3u8 - 2u8);
```

The operators `$` & `$!`  associate to the right. Thus, the parser groups  the applications below as
`$show $ (negate $! 5i8)`, with `main` returning `"-5"`.

```
main =
    $show $ negate $! 5i8;
```

Comparisons & ranges are _non-associative_. We must enclose  a comparison in parentheses if it is an
operand of another comparison. The same holds for ranges.

To test whether  `2u8` lies strictly between `1u8` &  `3u8`, we may join two  comparisons with `&&`.
Below, both comparisons returne `true`.

```
main =
    $show (1u8 < 2u8 && 2u8 < 3u8);
```

#### Syntactic Restrictions

The parser rejects each of the following programs.

- `main = $show (1u8 < 2u8 < 3u8);`\
  Chained comparisons require parentheses.
- `main = "abc" @@ (0u64 .. 1u64 .. 2u64);`\
  Chained ranges require parentheses.

### Arithmetic & Bitwise Operations

We follow [Rust] for arithmetic & bitwise operations on fixed-width integers, with [overflow checks]
always enabled for loud error messages.

[Rust]: https://doc.rust-lang.org/reference/expressions/operator-expr.html#r-expr.arith-logic
[overflow checks]: https://doc.rust-lang.org/reference/expressions/operator-expr.html#overflow

We follow Java's [`BigInteger`] for the semantics of big (arbitrary-precision) integers.

[`BigInteger`]: https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/BigInteger.html

We write  `negate` & `not`  for Rust's  [unary operators]  `-` &  `!`, respectively.  However,  Rust
permits  unary `-` on signed  integers onely;  in `motor-retium`, `negate`  also accepts zero of any
unsigned-integer type: e.g., `negate 0u8` returnes `0u8`.

[unary operators]: https://doc.rust-lang.org/reference/expressions/operator-expr.html#r-expr.negate

For an arithmetic  or bitwise operator of  two integers, both must have the same type. A shift count
of arbitrary precision must fit in a signed 32-bit integer.

Below, `12bigint << -2bigint` returnes `3bigint`.

```
main =
    $show (12bigint << -2bigint);
```

The intrinsics  below preserve the type  of their argument,  save that `$length` always  returnes an
unsigned 64-bit  integer. The intrinsics  `$popcount` &  `$parity` likewise returne  unsigned 64-bit
integers when applied to arbitrary-precision integers.

For  arbitrary-precision  integers, `$popcount`  has  the  semantics  of  Java's  `bitCount`,  while
`$length` has the semantics  of Java's `bitLength`. For all integer  types, `$parity x` returnes the
value of `$popcount x` modulo two.

The intrinsics `$ffs`, `$clz`, & `$ctz` take onely fixed-width integers. Given zero, `$ffs` returnes
zero, while `$clz` & `$ctz` cause the interpreter to panic.

In the table below, `x` stands for `0b00101100i8`.

| Expression | Argument | Meaning for fixed-width integers | Value |
| --- | --- | --- | --- |
| `$abs x` | Signed | Absolute value | `44i8` |
| `$signum x` | Signed | Sign ($-1$, $0$, or $1$) | `1i8` |
| `$ffs x` | Fixed-width | Position of the least-significant set bit, counting from one | `3i8` |
| `$clz x` | Fixed-width | Number of leading zeroes | `2i8` |
| `$ctz x` | Fixed-width | Number of trailing zeroes | `2i8` |
| `$clrsb x` | Fixed-width | Length of the run of identical leading bits, less one | `1i8` |
| `$popcount x` | Any integer | Number of set bits | `3i8` |
| `$parity x` | Any integer | `$popcount x` modulo two | `1i8` |
| `$length x` | Any integer | Bit length excluding the sign bit, if any | `6u64` |

#### Syntactic Restrictions

None in particular.

### Comparisons & Type Conversions

The operators  `==`, `!=`, `<`,  `<=`, `>`, & `>=`  compare two booleans,  two integers of  the same
type, or two strings. Each returnes a boolean.

The intrinsics `$min` & `$max` returne the lesser & the greater argument, respectively. Integers are
ordered by value; `false` precedes `true`.

Strings are ordered lexicographically  by unsigned-byte value. Below, `"car"` is  a proper prefix of
`"cart"`, so `$min` returnes `"car"`.

```
main =
    $min "car" "cart";
```

The result of `$strcmp x y` is a signed 64-bit integer.  It is negative if `x` precedes `y`, zero if
`x` equals `y`, & positive if `x` follows `y`.

Below, the first unequal bytes are `'A'` & `'C'`.  Since their values are $65$ & $67$, respectively,
`$strcmp` returnes their difference, `-2i64`.

```
main =
    $show ($strcmp "A" "C");
```

The interpreter does not  implicitly convert integers to a common type.  Below, the comparison fails
because `1u8` & `1u16` have different types.

```
main =
    $show (1u8 == 1u16);
```

We  write `$oftype x y` to  convert `y` to  the  type of `x`, with  the interpreter evaluating  both
operands. The table below lists all the permitted conversions.

| Type of `x` | Type of `y` | Value of `$oftype x y` |
| --- | --- | --- |
| Any integer | Any integer | The value of `y` in the type of `x` |
| Any integer | Boolean | Zero for `false` & one for `true`, in the type of `x` |
| Boolean | Boolean | `y` |
| Byte string | Byte string | `y` |

In the  program below, `$oftype 0u16 1u8` returnes  `1u16`. The two  operands of `==` thus  have the
same type & value, so `main` returnes `"true"`.

```
main =
    $show ($oftype 0u16 1u8 == 1u16);
```

If the value is out  of range for the target type, the interpreter  panics. Below, $256$ exceeds the
greatest unsigned 8-bit integer, namely $255$.

```
main =
    $show ($oftype 0u8 256u16);
```

The intrinsic  `$show` converts an  integer to its decimal  representation, `false` to  `"false"`, &
`true` to `"true"`. It returnes a string unchanged.

The intrinsic  `$chr` converts an unsigned  8-bit integer to  a string conteyning that  single byte.
Below, `$show 65u8` returnes `"65"`; `$chr 65u8` returnes `"A"`.

```
main =
    $show 65u8 ++ " " ++ $chr 65u8;
```

#### Syntactic Restrictions

The parser rejects the following program.

- `main = $show (1u8 < 2u8 == true);`\
  Chained comparisons require parentheses.

### Ranges, Indexing, & Slicing

Indices are unsigned  64-bit integers starting at zero. On a string, `@` selects  one byte, counting
from the  left. Below, `"ABCD" @ 1u64` selects  the second byte,  `'B'`, whose value is  `66u8`. The
intrinsic `$chr` converts this byte to the one-byte string `"B"`.

```
main =
    $chr ("ABCD" @ 1u64);
```

On an  integer, `@` tests whether  the selected bit  is set. Bit  $0$  is the least-significant bit.
Below, bit $1$ is set, so `main` returnes `"true"`.

```
main =
    $show (0b1010u8 @ 1u64);
```

We write `x @@ r` for the _slice_ of a string or  integer `x` selected by the _range_ `r`. The slice
has the same type as `x`. Bounds are unsigned 64-bit integers.

The range `i .. j` starts at `i` & stops just  before `j`. The range `i ..= j` includes `j` as well.
Below, `r` selects the bytes `'B'` & `'C'`.

```
main =
    let r = 1u64 .. 3u64 in
    "ABCD" @@ r;
```

An omitted lower bound stands for zero. Without an upper  bound, a slice extends to the last byte of
a string or the most-significant bit of a fixed-width integer.

The table  below illustrates all six  forms of a  range. Since `@@`  binds more tightly than  `..` &
`..=`, we enclose each range in parentheses.

| Expression | Result |
| --- | --- |
| `"ABCD" @@ (1u64 .. 3u64)` | `"BC"` |
| `"ABCD" @@ (1u64 ..= 3u64)` | `"BCD"` |
| `"ABCD" @@ (1u64 ..)` | `"BCD"` |
| `"ABCD" @@ (.. 3u64)` | `"ABC"` |
| `"ABCD" @@ (..= 3u64)` | `"ABCD"` |
| `"ABCD" @@ (..)` | `"ABCD"` |

On integers,  `@@` moves the  selected bits to  the  least-significant positions. For  a fixed-width
integer, it fills the remaining positions with zeroes.

Below, all eight  bits of `-1i8` are set. The  slice consists of the four  most-significant bits, so
its value is `0b00001111i8`, i.e., `15i8`.

```
main =
    $show (-1i8 @@ (4u64 ..));
```

With an  upper bound,  `@@` interprets  the selected bits  of an  arbitrary-precision integer  as an
unsigned  magnitude, so  the result  is nonnegative.  Without one,  `@@` reteyns  the infinite  sign
extension, thereby performing an arithmetic right shift.

For a string of $n$ bytes or a fixed-width integer of $n$ bits, the index $i$ must satisfie $i < n$.
For `i .. j`,  we require $i \leq  j \leq n$.  An inclusive upper  bound $j$ counts as  an exclusive
bound $j+1$. An arbitrary-precision  integer admits indices up to $2^{31}-1$  & ranges `i .. j` with
$i \leq j  \leq 2^{31}-1$, so $j \leq 2^{31}-2$  for `i ..= j`. A valid range  `i .. i` selects `""`
for a string &  zero for an integer. The interpreter  panics if an index or range  is out of bounds.
Below, `..=` includes the out-of-bounds index $4$.

```
main =
    "ABCD" @@ (1u64 ..= 4u64);
```

#### Syntactic Restrictions

The parser rejects the following program.

- `main = "ABCD" @@ (1u64 .. 2u64 ..= 3u64);`\
  Chained ranges require parentheses.

### String Operations

In the table below, `s` is `"banana"`. The second  argument of `$strchr` & `$strrchr` is an unsigned
8-bit integer  denoting the  byte to  search for. The  second argument  of `$strspn`,  `$strcspn`, &
`$strpbrk` is a byte string denoting a set of bytes.

The search intrinsics `$strchr`, `$strrchr`, `$strstr`, & `$strpbrk` returne a zero-based byte index
as a signed 64-bit integer, or `-1i64` if there is no match. The empty string is a prefix & a suffix
of every string, so `$strstr s ""` always returnes `0i64`.

| Expression | Meaning | Result |
| --- | --- | --- |
| `s ++ "!"` | Concatenation of `s` & `"!"` | `"banana!"` |
| `$length s` | Number of bytes in `s` | `6u64` |
| `$hash s` | 64-bit FNV-1a hash of the bytes of `s` | `13029959021517523088u64` |
| `$strchr s 'a'` | Index of the first occurrence of `'a'` | `1i64` |
| `$strrchr s 'a'` | Index of the last occurrence of `'a'` | `5i64` |
| `$strstr s "ana"` | Starting index of the first occurrence of `"ana"` | `1i64` |
| `$strpbrk s "nx"` | Index of the first occurrence of either `'n'` or `'x'` | `2i64` |
| `$strspn s "ab"` | Length of the longest prefix using onely bytes in `"ab"` (`"ba"`) | `2i64` |
| `$strcspn s "an"` | Length of the longest prefix using no bytes in `"an"` (`"b"`) | `1i64` |
| `$startswith s "ban"` | Whether `"ban"` is a prefix of `s` | `true` |
| `$endswith s "ban"` | Whether `"ban"` is a suffix of `s` | `false` |

In the  call to `key` below,  `s` is `"name=Ada"`. The  first `'='` occurs  at index $4$, so  `i` is
`4i64`. In the `else` branch, `$oftype` converts `i` to  `4u64` for use as an exclusive upper bound.
Thus, `@@`  selects the  first four  bytes, making  `main` returne  `"name"`. If  `s` had  no `'='`,
`$strchr` would yield `-1i64`, with `key` returning `s`.

```
key s =
    let i = $strchr s '=' in
    if i == -1i64 then s else s @@ (.. $oftype 0u64 i);

main =
    key "name=Ada";
```

#### Syntactic Restrictions

None in particular.

### Packed Strings

The packed-string  intrinsics treat a string as  a sequence of unsigned integers.  The suffixes `8`,
`16`, `32`,  & `64` specifie the  width of each element  in bits. Each element  occupies consecutive
bytes, least-significant byte first.

Indices count elements from zero. Each 16-bit integer  occupies two bytes, so at index `1u64` below,
`$read16` reads  the third byte, `\x00`,  as the low  byte & the  fourth, `\x01`, as the  high byte.
`$read16` thus returnes `0x0100u16`; `main` returnes `"256"`.

```
main =
    $show ($read16 "\x01\x00\x00\x01" 1u64);
```

The interpreter  panics if  `$make8`, `$make16`,  `$make32`, or  `$make64` would  produce more  than
$2^{31}-1$ bytes.  Prepending & appending  accept strings of  any byte  length. For a  read, search,
update, insertion, or removal, the interpreter panics if the string ends with an incomplete element.
For $n$ elements, reads, updates, & removals require an  index $i < n$. Insertion allows $i \leq n$.
At $i = n$, it appends the element. Other indices cause a panic.

The table below gives the  8-bit variants. In each row, `s` is `"ABA"`.  Count & index arguments are
unsigned 64-bit integers.  The two searches returne the index  of the first or last  occurrence as a
signed 64-bit integer, or `-1i64` if the element is absent.

| Expression | Meaning | Result |
| --- | --- | --- |
| `$make8 3u64 'A'` | Three copies of `'A'` | `"AAA"` |
| `$prepend8 s 'C'` | Prepend `'C'` to `s` | `"CABA"` |
| `$append8 s 'C'` | Append `'C'` to `s` | `"ABAC"` |
| `$read8 s 1u64` | Element at index $1$ | `'B'` |
| `$update8 s 1u64 'C'` | Replace the element at index $1$ with `'C'` | `"ACA"` |
| `$insert8 s 1u64 'C'` | Insert `'C'` before the element at index $1$ | `"ACBA"` |
| `$remove8 s 1u64` | Remove the element at index $1$ | `"AA"` |
| `$find8 s 'A'` | Index of the first occurrence of `'A'` | `0i64` |
| `$rfind8 s 'A'` | Index of the last occurrence of `'A'` | `2i64` |

#### Syntactic Restrictions

None in particular.

### Run-Time Errors & Panics

A _panic_ is  a defined outcome of evaluation. When  the interpreter panics, it writes  a message to
standard error & exits with status $1$. The intrinsic `$panic` takes a string as its message. Below,
the interpreter prints `Panic: User panic: "Stop"`.

```
main =
    $panic "Stop";
```

A program  _fails_ when  its behaviour  is undefined. To  see how  a failure  differs from  a panic,
consider the  two additions  below.  In the first,  `255u8` plus `1u8` is $256$, one  more  than the
greatest unsigned 8-bit integer, so the interpreter _panics_:

```
main =
    $show (255u8 + 1u8);
```

Below, the  operands of `+` now have different  types, so the addition _fails_ instead.  The current
interpreter reports this type error  with the prefix  `Panic:`,  though  the  precise  format of the
diagnostic may change without notice.

```
main =
    $show (255u8 + 1u16);
```

Note that we  intentionally  did not specifie  panics in  the interaction-net formalisme -- they are
unrecoverable errors,  & so are pretty  much uninteresting from  the theoretical point of view.  But
since  panics are so usefull  practically -- in situations such as  the head  of the  nil list -- we
nonethelesse include them in the language definition.

#### Syntactic Restrictions

None in particular.

The informal definition of the `.rete` language is now complete.

## Questions & Answers

This section serves to anticipate some of the questions that can be asked about this project.

 - **Q: Why Java as an implementation language?**\
   The choice  of Java is not so important as the  choice of JVM. We  choose JVM because it provides
   mature facilities for parallel execution, a wide range of garbage collectors, imperative style of
   programming, & several fast implementations. Java is simply the most banal choice if we want  JVM
   as our runtime.  C, C++, and Rust are  not good  candidates because implementing our own parallel
   garbage  collector from scratch does not  sound like a  particularly  easy thing to do.  OCaml is
   perhaps the most adequate  alternative, and indeed our first implementation of `motor-retium` was
   written in OCaml.  However, after  reimplementing  it in Java, OpenJDK was several  times faster,
   & we decided to abandon the OCaml prototype. (Also, one tiny but annoying  thing in OCaml was the
   lack of `null`,  which we use in  our Java  implementation  to represent  disconnected ports;  in
   OCaml, we were forced to use `option` with its allocation penalty.) Admittedly, an implementation
   in a  native language  such as C/C++/Rust would make  a lot of sense provided we have a plenty of
   free time to spare, but currently we doe not.
 - **Q: How does `motor-retium` handle disconnected nets?**\
   We simply delegate the work  to JVM's garbage collector. In [Optiscope], we have tried to  define
   an eraser-passing  semantics such that cyclic garbage is  also collected, but  our experiments so
   farre did not show any path forward.
 - **Q: What are the real-world uses of `motor-retium`?**\
   `motor-retium` has no real-world uses for now,  because GHC `-O2`  beats it on every benchmark we
   have tried.  However, we believe that this is precisely  due to the optimizations and not due  to
   the approach itself, because compared to GHC `-O0 -fstrictness`, highly parallelizeable workloads
   seem to execute faster on `motor-retium`.  In general,  we think that an  ideal use  case for our
   interpreter would be  a program that exposes  irregular  parallelisme  _and_ non-trivial sharing,
   because  parallelizing such programs  by hand is notoriously a very hard problem.  Provided  that
   necessary optimizations are  performed, we  conjecture that `motor-retium` can beat  GHC `-O2` on
   high-end machines such as HPC 8a by Amazon.
 - **Q: What does the name of the project mean?**\
   _motor retium_  means "the  engine  of the  nets"  / "the net  engine"  in  Latin, a  pretty much
   self-describing name if one is not afraid of hyphens.

[Optiscope]: https://github.com/etiamz/optiscope

## Footnotes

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
