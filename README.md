# OS Simulator

[![Java CI](https://github.com/JeevansGit/OS-Simulator/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JeevansGit/OS-Simulator/actions/workflows/ci.yml)

A Java simulator for exploring how a kernel shares one CPU and a limited set of physical frames. Each simulated process has a Java thread, a private address space, a message queue and local device handles.

Under CPU contention, switching from weighted scheduling to aging reduced the longest background wait from **67 to 14 turns**. On a memory workload with frequent page reuse, LRU reduced page faults by **42.9%** compared with random replacement. Both results use seed 404.

[Scheduling](#cpu-scheduling) · [Paging](#page-replacement) · [Tracing](#follow-a-page-fault) · [Design decisions](DESIGN.md)

## Build and run

Open the folder containing `pom.xml` in VS Code. With JDK 17 or newer, run these commands from that folder.

```sh
./mvnw clean verify
java -jar target/os-simulator.jar stats
java -jar target/os-simulator.jar scheduler
java -jar target/os-simulator.jar benchmark
```

The Maven Wrapper downloads Maven and dependencies on the first run. On Windows, use `mvnw.cmd clean verify`. The stats demo and both benchmarks finish automatically.

## CPU scheduling

Each worker completes one unit of work per turn, then yields or exits. All jobs start ready. The benchmark uses the simulator's actual scheduler and semaphore handoff with the wall-clock timer disabled. The results measure turns, so they can be reproduced on different machines.

![First 30 turns of the contended workload. The three background jobs first run on turns 13, 14 and 15 with aging.](docs/scheduler-timeline.svg)

Each cell identifies one worker. For example, **B2** is the second background worker. The weighted scheduler gives background work a 10% chance when all three queues are ready. Aging gives the oldest ready job the next turn once it has waited 12 turns. Several jobs can cross that threshold together. Round robin takes jobs in the order they joined the ready queues.

| Contended workload | Mean response | Mean turnaround | Longest background wait | Waits over 12 turns |
| --- | ---: | ---: | ---: | ---: |
| Weighted | 12.00 | 432.20 | 67 | 70 |
| Aging (default) | 6.60 | 369.40 | 14 | 3 |
| Round robin | 4.50 | 341.20 | 9 | 0 |

Round robin had the shortest waits here. In the mixed workload, the two priority-based policies finished jobs in 50.33 turns on average, compared with 54.83 for round robin. [See all nine measurements](docs/scheduler-results.csv).

<details>
<summary>Workloads, metric definitions and full results</summary>

- **Balanced** runs four background jobs for 16 turns each.
- **Mixed** runs two realtime jobs for 4 turns each, two interactive jobs for 12 each and two background jobs for 30 each.
- **Contended** runs four realtime jobs for 64 turns each, three interactive jobs for 48 each and three background jobs for 16 each.

Response counts turns before a job first runs. Turnaround counts turns through completion. A wait counts consecutive turns a ready job spends off the CPU, including its initial wait. The final column counts individual waits longer than 12 turns. A job may have several.

| Workload | Policy | Mean response | Mean turnaround | Max wait | Max background wait | Waits > 12 |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| BALANCED | WEIGHTED | 1.50 | 62.50 | 3 | 3 | 0 |
| BALANCED | AGING | 1.50 | 62.50 | 3 | 3 | 0 |
| BALANCED | ROUND_ROBIN | 1.50 | 62.50 | 3 | 3 | 0 |
| MIXED | WEIGHTED | 5.17 | 50.33 | 11 | 11 | 0 |
| MIXED | AGING | 5.17 | 50.33 | 11 | 11 | 0 |
| MIXED | ROUND_ROBIN | 2.50 | 54.83 | 5 | 5 | 0 |
| CONTENDED | WEIGHTED | 12.00 | 432.20 | 67 | 67 | 70 |
| CONTENDED | AGING | 6.60 | 369.40 | 14 | 14 | 3 |
| CONTENDED | ROUND_ROBIN | 4.50 | 341.20 | 9 | 9 | 0 |

```sh
java -jar target/os-simulator.jar scheduler --seed 404 --csv > target/scheduler.csv
java -jar target/os-simulator.jar scheduler --seed 404 --timeline > target/timeline.svg
```

</details>

## Page replacement

The benchmark replays 10,000 accesses to 64 virtual pages with 16 physical frames and a two-entry translation lookaside buffer (TLB). Each access has a 20% chance of writing. Every policy gets the same sequence within a workload, and the simulator checks every read.

| Page faults | Random replacement | FIFO | LRU | Clock |
| --- | ---: | ---: | ---: | ---: |
| Sequential scan | 9,826 | 10,000 | 10,000 | 10,000 |
| Uniform random access | 7,538 | 7,562 | 7,531 | 7,535 |
| Locality | 1,547 | 1,537 | 883 | 951 |

The locality workload directs 90% of accesses to eight pages. LRU kept those pages resident more often and skipped 671 writes across 867 evictions. During the sequential scan, FIFO, LRU and Clock evicted pages before the scan returned to them. Random occasionally kept a page long enough for reuse.

<details>
<summary>Swap activity, writes avoided and TLB hit rates</summary>

Each clean eviction saves one write compared with writing every evicted page. The [full CSV](docs/paging-results.csv) also includes eviction counts, TLB hits and misses.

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

Change `--seed` to try another sequence or use `--frames 64` to fit all pages in memory and eliminate evictions. The simulator accepts 1 to 1,024 frames.

```sh
java -jar target/os-simulator.jar benchmark --frames 16 --seed 404 --csv > target/paging.csv
```

</details>

## Follow a page fault

Use `--trace` on a demo to send numbered events to standard error. The statistics stay on standard output.

```sh
java -jar target/os-simulator.jar stats --trace 2> target/events.log
```

In this run, process 1 needs a frame for page 24. Frame 0 still holds a modified page owned by process 2, so the kernel saves that page to swap slot 0 before reusing the frame.

```text
2094 PAGE_FAULT pid=1 page=24 frame=0
2095 SWAP_WRITE pid=2 page=0 frame=0 slot=0
```

<details>
<summary>Why the default stats demo reports 1,176 faults and 2,100 TLB misses</summary>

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

</details>

## Interactive demos

Run `java -jar target/os-simulator.jar pingpong` or choose another demo below. **Press Ctrl+C to stop.** An idle process keeps the simulator running after the workers finish.

| Demo | What to watch |
| --- | --- |
| `pingpong` | Two processes exchange numbered messages and block while waiting for replies. |
| `piggy` (default) | Twenty workers each fill and verify 100 KiB of virtual memory. |
| `memory` | A and B store different values at the same virtual address. |
| `devices` | A seeded random stream and a file share one interface. |
| `priority` | Two workers at different priorities share the CPU. This demo prints continuously. |

<details>
<summary>Watch Ping/Pong and Piggy in 10 seconds</summary>

![Four Ping/Pong exchanges followed by twenty successful Piggy checks](docs/demo.gif)

The replay shows captured output at a slower pace for readability. Line numbers are added and Piggy results are arranged in two columns.

</details>

Demos default to FIFO paging and aging. You can supply a paging policy (`fifo`, `random`, `lru` or `clock`) after the demo name and choose a scheduler with `--scheduler` (`aging`, `weighted` or `round_robin`). For example, `java -jar target/os-simulator.jar stats clock --scheduler weighted` runs the fixed demo with Clock and the original scheduler.

## Architecture

```mermaid
flowchart TD
    D["Demos and benchmarks"] --> O["OS system calls"]
    O --> K["Kernel"]
    K --> S["Scheduler and process tables"]
    K --> M["Page tables and memory manager"]
    K --> V["Virtual file system"]
    M --> H["Physical memory and TLB"]
    M -->|Swap| V
    V --> F["File driver"]
    V --> R["Random driver"]
```

See [DESIGN.md](DESIGN.md) for the semaphore handoff, aging rules, memory isolation and benchmark limits.

## Tests and CI

Maven packages `src/main/java` into the JAR and compiles JUnit tests from `src/test/java` separately. GitHub Actions runs the test suite on Java 17 and 21 and compares regenerated CSVs and the timeline against the files in `docs/`.

```sh
./mvnw -Dtest=SchedulingPolicyTest,SchedulerBenchmarkTest test
./mvnw -Dtest=EventTraceTest,StatisticsTest,FaultTest test
./mvnw -Dtest=FrameTableTest,PageReplacementTest,PagingBenchmarkTest test
```

---

I used ChatGPT's Astra 6.3 to help make this README clearer and easier to read.
