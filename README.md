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
| Conditional | $\color{red}{\mathbf{-}}$ Test | $3+s$ | $1$ | $2s$ | $3+3s$ |
| Matcher $\mathsf{case}_{\vec K, \vec k}$ | $\color{red}{\mathbf{-}}$ Scrutinee | $1+r+s$ | $1$ | $t+rs$ | $1+r+t+(r+1)s$ |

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
In a conditional,  $h_1$ takes $\mathcal{T}(M)$ for  `true`, while $h_2$ takes  $\mathcal{T}(N)$ for
`false`. In `case`, $h_i$ takes $\mathcal{T}(M_i)$ for arm $A_i = K_i \vec x_i \to M_i$. The matcher
takes as  parameters $\vec K = (K_1, \ldots, K_r)$ &  $\vec k = (k_1, \ldots, k_r)$, where  $K_i$ is
the constructor of arm $i$, with $k_i = |\vec x_i|$ fields.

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

In the `case` rule below, $t_i = \sum_{l=1}^{i-1} k_l$ counts  fields bound in the first $i-1$ arms.
The ports $v'_j$ & $b'_j$  belong to the constructor $K_i$,  while $v_j$ & $b_{i, j}$  belong to the
matcher. A `case` expression is undefined if no arm matches.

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

Finally, heartbeat  scheduling [^heartbeat-scheduling] is used to control the rate of parallel  task
promotion. Suppose that an agent such as $\mathsf{@!}$  demands both operands. If neither operand is
in WHNF yet,  we put the right  one aside & proceed  with the left. Each  task keeps a queue  of the
operands thus put aside &  promotes the oldest of them to a parallel task at  most once in every _N_
interactions it performes. Having  reduced the left operand to WHNF, we either  reduce the right one
ourselves or join the  task forked for it. The advantage  of deferring the fork is that  we need not
estimate the  cost of reducing  the right operand, which  is in general  not possible. On  the other
hand, even if  the new task finishes almost at  once, its parent has already performed  at least _N_
interactions used  to amortize  the cost  of the fork.  (Strictly speaking,  interactions are  not a
proper measure of  computational steps, especially if the  cost is not bound  by $\mathcal{O}(1)$ --
take big-integer  arithmetic or string  utilities as examples. However,  for our tested  programs we
find using this approximation sufficient.)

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
