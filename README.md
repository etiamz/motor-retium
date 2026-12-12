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

In the following, we first present our benchmarks to quantify the performance of the approach. Next,
we dive deeper into how the approach workes.  Finally, we informally specify the syntax &  semantics
of programs accepted by `motor-retium`.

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
