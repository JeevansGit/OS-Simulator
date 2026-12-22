# OS Simulator

[![Java CI](https://github.com/JeevansGit/OS-Simulator/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/JeevansGit/OS-Simulator/actions/workflows/ci.yml)

I built this Java simulator to see how long a process can wait for the CPU and which pages the kernel should evict when memory fills up.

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

I ran the same ten jobs under all three policies. I counted turns until each job first ran (response) and until it finished (turnaround).

| Contended workload | Mean response | Mean turnaround | Longest background wait | Waits over 12 turns |
| --- | ---: | ---: | ---: | ---: |
| Weighted | 12.00 | 432.20 | 67 | 70 |
| Aging (default) | 6.60 | 369.40 | 14 | 3 |
| Round robin | 4.50 | 341.20 | 9 | 0 |

Round robin had the shortest waits here. In the mixed workload, the two priority-based policies finished jobs in 50.33 turns on average, compared with 54.83 for round robin. [See all nine measurements](docs/scheduler-results.csv).

Follow **B3**, the third background job. It first runs on turn 10 with round robin and turn 15 with aging. With weighted scheduling, it’s still waiting at the end of the chart.

![First 30 turns of the contended workload. The three background jobs first run on turns 13, 14 and 15 with aging.](docs/scheduler-timeline.svg)

[How aging works](DESIGN.md#why-add-aging-to-a-weighted-scheduler) · [How I measured wait times](DESIGN.md#what-the-scheduling-experiment-measures)

## Page replacement

I gave each policy the same 10,000 memory accesses and room for just 16 of the 64 pages.

| Page faults | Random replacement | FIFO | LRU | Clock |
| --- | ---: | ---: | ---: | ---: |
| Sequential scan | 9,826 | 10,000 | 10,000 | 10,000 |
| Uniform random access | 7,538 | 7,562 | 7,531 | 7,535 |
| Locality | 1,547 | 1,537 | 883 | 951 |

Random replacement caused 174 fewer faults than the other policies on the sequential scan. It sometimes kept a page around long enough for the next pass. When I sent 90% of accesses to just eight pages, LRU had the fewest faults. [See swap activity and TLB hit rates](docs/paging-results.csv).

## Follow a page fault

Look for the first `SWAP_WRITE` in `target/events.log` and read the line just above it. You’ll see process 1 request page 24 and the kernel save process 2’s data before reusing frame 0.

```sh
java -jar target/os-simulator.jar stats --trace 2> target/events.log
```

## Try the demos

Watch two processes trade numbered messages, then press **Ctrl+C** to stop.

```sh
java -jar target/os-simulator.jar pingpong
```

Replace `pingpong` with `piggy` to run the memory check. Each of the 20 workers should print `Piggy PASSED`.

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

I explain [why I used semaphores](DESIGN.md#why-use-semaphores-for-system-calls) and [how memory stays isolated](DESIGN.md#how-memory-stays-isolated) in the design notes.

## Tests and CI

I keep the simulator in `src/main/java` and the JUnit tests in `src/test/java`. GitHub Actions runs the tests on Java 17 and 21, then checks that both benchmark CSVs and the timeline match the files in [docs/](docs/).

---

I used ChatGPT's Astra 6.3 to help make this README clearer and easier to read.
