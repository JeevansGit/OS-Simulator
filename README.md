# OS Simulator

A Java simulator for exploring how a kernel schedules processes, handles system calls and moves virtual pages between memory and disk. Each user process has a Java thread. Semaphores let the kernel choose which thread can run.

## Build and test

Use JDK 17 or newer. The Maven Wrapper downloads Maven and the build dependencies on the first run. On macOS or Linux, run these commands from the directory containing `pom.xml`.

```sh
./mvnw clean verify
java -jar target/os-simulator.jar
```

On Windows, use `mvnw.cmd clean verify`. In VS Code, open the directory containing `pom.xml` so the Java extension can discover the Maven project and its JUnit 5 tests.

The default demo starts 20 Piggy workers. Each prints `Piggy PASSED` after verifying all 100 KB of its virtual address space. The idle process stays alive after the workers finish. **Press Ctrl+C to stop an interactive demo.** The `stats` demo, the benchmark and the test suite exit automatically.

## Choose a demo

Pass a demo name to the JAR, for example `java -jar target/os-simulator.jar pingpong`.
Every demo accepts an optional replacement policy as its second argument. Choose `random`, `fifo` (the default), `lru` or `clock`. To run the fixed workload with Clock, use `java -jar target/os-simulator.jar stats clock`.

| Name | What to look for |
| --- | --- |
| `stats` | Run a fixed paging workload, print the counters and exit. |
| `piggy` | Twenty workers independently fill and verify their virtual memory. This is the default. |
| `memory` | A and B read different values at the same virtual address. B sleeps between reads. |
| `pingpong` | Two processes exchange numbered messages and block while waiting for a reply. |
| `devices` | A seeded random stream and a temporary file use the same device interface. |
| `priority` | Two workers with different priorities share the CPU. This demo prints continuously. |

Sample output from the memory demo includes both lines below. Scheduling can change their order.

```text
A wrote: 100, A reads back: 100
B wrote: 69, B reads back: 69
```

## Check the default paging counters

Run the following after building the JAR. The expected values below use FIFO.

```sh
java -jar target/os-simulator.jar stats
```

Ten workers each write and immediately read a byte on 100 pages. They yield while keeping their
pages allocated. The initial process fills another 100 pages, forcing 1,100 pages into 1,024
frames. It frees its own 100 pages before the other workers read back their data and exit.

| Counter | Expected value | What it counts |
| --- | ---: | --- |
| Memory accesses | 3,200 | Each attempted byte read or write counts once. |
| TLB hits | 1,100 | Immediate reads find a cached translation. |
| TLB misses | 2,100 | First touches and the 1,000 reads after switching processes need a translation. |
| TLB hit rate | 34.38% | Hits divided by all accesses, displayed as zero before the first access. |
| Page faults | 1,176 | 1,100 first touches plus 76 reloads of valid pages that have no frame. |
| Swap reads | 76 | Pages successfully read back from disk. |
| Swap writes | 76 | Pages successfully written to disk during eviction. |
| Writes avoided | 0 | Every page evicted in this demo has been modified. |
| Context switches | 22 | Changes between different process IDs, excluding the first dispatch. |
| System calls | 2,134 | Kernel requests, including TLB refills. Automatic cleanup on return is excluded. |

A TLB miss can find the page already in RAM. In this run, 924 of the misses need no new frame.
Invalid addresses count as missed lookups and are rejected before demand paging.
The numbers above describe this workload only. They serve as a check on future changes to the simulator.

Inside any user process, `os().statistics()` returns an immutable snapshot without incrementing
the counters. Call `os().statistics().summary()` for the same formatted report.

## Compare page replacement policies

Run all four policies on the same three workloads. The first command prints a table. The second exports the full counters, including evictions, TLB hits and misses.

```sh
java -jar target/os-simulator.jar benchmark
java -jar target/os-simulator.jar benchmark --frames 16 --seed 404 --csv > paging-results.csv
```

Each row starts a fresh kernel with a two-entry TLB, its own swap file and no timer interrupts. A single process makes 10,000 accesses to the first byte of one of 64 virtual pages. Each access has a 20% chance of writing. Every policy replays the same sequence for a given workload, and every read is checked against the last value written.

- **Sequential** cycles through all 64 pages in order.
- **Random** picks a page uniformly on each access.
- **Locality** chooses from eight frequently used pages 90% of the time and from the other 56 pages the rest of the time.

### Measured results

The [full CSV](docs/paging-results.csv) and this table use 16 physical frames and seed 404. Each clean eviction counts as one swap write avoided compared with writing every evicted page.

| Workload | Policy | Faults | Swap reads | Swap writes | Writes avoided | TLB hit rate |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| SEQUENTIAL | RANDOM | 9826 | 9531 | 1994 | 7816 | 0.00% |
| SEQUENTIAL | FIFO | 10000 | 9702 | 2002 | 7982 | 0.00% |
| SEQUENTIAL | LRU | 10000 | 9702 | 2002 | 7982 | 0.00% |
| SEQUENTIAL | CLOCK | 10000 | 9702 | 2002 | 7982 | 0.00% |
| RANDOM | RANDOM | 7538 | 7305 | 1877 | 5645 | 2.78% |
| RANDOM | FIFO | 7562 | 7327 | 1885 | 5661 | 2.78% |
| RANDOM | LRU | 7531 | 7300 | 1875 | 5640 | 2.78% |
| RANDOM | CLOCK | 7535 | 7299 | 1883 | 5636 | 2.78% |
| LOCALITY | RANDOM | 1547 | 1265 | 703 | 828 | 19.83% |
| LOCALITY | FIFO | 1537 | 1257 | 818 | 703 | 19.85% |
| LOCALITY | LRU | 883 | 599 | 196 | 671 | 19.83% |
| LOCALITY | CLOCK | 951 | 668 | 266 | 669 | 19.83% |

On the locality workload, LRU reduced page faults by **42.9%** and Clock by **38.5%** relative to Random. LRU skipped 671 writes across 867 evictions. On the sequential scan, FIFO, LRU and Clock evicted pages before the scan returned to them. Random occasionally kept a page long enough for reuse.

These measurements describe one seed and frame count. Try `benchmark --frames 64` to fit every page in memory. All four policies then avoid eviction. Change `--seed` to sample a different sequence. The simulator accepts 1 to 1,024 frames.

## How it works

```mermaid
flowchart TD
    D["Demos and benchmark"] --> O["OS system calls"]
    O --> K["Kernel"]
    K --> S["Scheduler and process tables"]
    K --> M["Page tables and memory manager"]
    K --> V["Virtual file system"]
    M --> H["Physical memory and TLB"]
    M -->|Swap| V
    V --> F["File driver"]
    V --> R["Random driver"]
```

### Source and test layout

| Source directory | Maven output | Contents |
| --- | --- | --- |
| `src/main/java/simulator` | `target/classes` | Simulator, runnable demos and benchmark packaged in the JAR |
| `src/test/java/simulator` | `target/test-classes` | JUnit tests and test helpers, excluded from the JAR |

The `memory` demo runs `MemoryDemoA` and `MemoryDemoB`. Their names distinguish them from JUnit classes such as `PageReplacementTest` and `FrameTableTest`.

### Packages

| Package | Responsibility |
| --- | --- |
| `kernel` | System calls, scheduling, process control blocks, cleanup and fault handling |
| `process` | Java threads, semaphore handoff and cooperative yielding |
| `memory` | Address translation, frame allocation, two-entry TLB and swap slots |
| `devices` | VFS handles, file I/O and random streams |
| `messaging` | Messages and payload copies |
| `demos` | Startup process and sample programs |
| `benchmark` | Seeded workloads, replay, data checks and CSV output |

### Scheduling and system calls

The host calls `OS.startup(...)` once. A scheduled `UserlandProcess` uses `os()` to access its own kernel. For example, `os().allocateMemory(1024)` reserves one page. System calls use lower camel case throughout the packaged version.

The scheduler selects among realtime, interactive and background queues. A timer requests a yield every 250 ms. A worker switches when it calls `cooperate()`. Five expired quanta demote a worker by one priority level. Sleeping and waiting for a message also hand control back to the scheduler. If all remaining processes are waiting for messages and no sleeper can wake up, the kernel reports a deadlock.

### Memory and faults

- Each process has 100 virtual pages of 1,024 bytes. The simulated machine defaults to 1,024 physical frames.
- Allocation rounds positive sizes up to whole pages. A nonpositive size or insufficient contiguous space returns `-1`.
- Freeing requires an aligned pointer, a positive size and an entirely allocated range. Invalid requests return `false` and leave the range unchanged.
- A TLB miss asks the kernel for a translation. A page without a frame needs a zero-filled frame or a reload from swap. The kernel clears cached translations on a process switch or successful free.
- The memory manager takes a free frame first. Once memory fills, the policy chooses among all resident frames, including those of the requesting process. The kernel invalidates cached translations to the evicted frame before reuse.
- Every write sets the dirty bit, including writes on TLB hits. A dirty eviction writes the page into a new or existing swap slot. A clean page can be reconstructed from zeros or its existing disk copy. Freeing memory and exiting release the associated slots.
- A bad address, missing mapping or invalid device ID terminates the caller and logs a stack trace. Exit releases descriptors, frames and swap slots. The file can remain at its largest size while slots are reused.

### How a frame is chosen

| Policy | Victim selection |
| --- | --- |
| Random | Pick a frame uniformly with a seeded random generator independent of TLB replacement. |
| FIFO | Evict the earliest loaded page. Reads and writes leave the load order unchanged. |
| LRU | Evict the page with the oldest access. Each access advances a logical counter, including TLB hits. |
| Clock | Move a circular hand past recently used frames, clearing their reference bits. Evict the first frame with a clear bit. |

FIFO and LRU scan the frame table on eviction. This keeps their ordering easy to inspect at the cost of a linear scan. Clock keeps its position between evictions and uses one reference bit per frame for its decision.

## Run focused tests

```sh
./mvnw test
./mvnw -Dtest=SchedulerTest test
./mvnw -Dtest=StatisticsTest,SwapTest test
./mvnw -Dtest=FaultTest,SwapTest test
./mvnw -Dtest=FrameTableTest,PageReplacementTest,PagingBenchmarkTest test
```

JUnit tests use seeded random generators, a controllable clock, explicit timer ticks and temporary files. The threaded integration tests exercise the real semaphore handoff. Maven writes the results to `target/surefire-reports/`.

`SwapTest` keeps 1,100 pages live against 1,024 frames. It checks 76 swap slots in each of five rounds, verifies reloaded data and checks that both freeing pages and exiting processes return their slots. Run this test to exercise paging even when the Piggy workers finish one at a time.
