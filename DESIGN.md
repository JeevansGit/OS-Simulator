# Design decisions

This simulator models one CPU. The Java runtime supplies threads and files. The simulator decides which process may run, what a virtual address means and which pages to evict.

## Why use semaphores for system calls?

Each process has a private semaphore. The kernel has a separate semaphore for requests. At startup every process waits for a permit. The kernel resumes one process, waits for its next request, handles it and decides who runs next. This keeps the scheduling decision in the kernel while letting each Java thread retain its own call stack.

A single pending request is sufficient because only the running process can submit one. Each call keeps its own result object. If the caller blocks, another process can make calls without overwriting the suspended caller's result.

Consider two processes exchanging messages.

1. Ping calls `waitForMessage()` with an empty inbox. The scheduler records Ping as waiting and selects another process once.
2. Pong sends a reply. The kernel records the sender, copies the payload, appends the message to Ping's queue and makes Ping ready.
3. When Ping runs again, it retries the receive and takes the oldest message. If a message was already queued on entry, Ping can take it immediately.

## What happens when no process can run?

I removed the idle worker because it could take a turn while real work was waiting. When the ready queues are empty, the kernel waits until the next sleeper is due to wake up. If every remaining process is waiting for a message, the kernel reports a deadlock. When the last process exits, the simulator stops.

## How large can a device read be?

I capped each read at 100 KiB, the size of one simulated address space. Both the file and random drivers check the size before allocating a Java array. Zero returns an empty array. A negative or oversized request triggers the same process cleanup as a bad device ID. For a larger transfer, use multiple reads.

## Why add aging to a weighted scheduler?

Weighted selection expresses a preference for latency-sensitive work. With all queues populated, realtime, interactive and background queues receive 60%, 30% and 10% of the draws. Each queue serves jobs in FIFO order. The original rule is still available with `--scheduler weighted`.

A low probability of a long losing streak still allows a long wait. The default `aging` policy keeps weighted selection until the oldest ready process has missed 12 dispatches. Then that process runs. Its base priority stays the same. This gives waiting jobs a turn while preserving the original policy for shorter waits.

- The scheduler records the dispatch count and a unique insertion order whenever a process joins a ready queue. The count measures how long it has waited. The order breaks ties when several jobs become ready together.
- Each queue is FIFO, so comparing the three heads finds the oldest ready process in constant time. Round robin always takes that oldest process, regardless of priority.
- Sleeping and message waits do not earn ready time. On wake-up, the process joins the tail of its queue. An idle check with no runnable process does not increment the dispatch count.

**Twelve is an intervention threshold.** If three jobs become overdue together, they can run after 12, 13 and 14 missed turns. A job that has reached the threshold can only be delayed by older jobs already ahead of it. Once one runs, it exits, blocks or rejoins behind the others. That is why a continuously ready process eventually runs as long as processes keep returning control to the scheduler.

Live demos request a yield every 250 ms. A volatile flag makes the request visible when a process calls `cooperate()`. Five expired quanta demote the running process one priority level, down to background. A process that never yields, blocks or exits can still monopolize this cooperative simulator. The aging guarantee is about scheduling opportunities, with no wall-clock deadline.

### What the scheduling experiment measures

The launcher creates all jobs before it exits. The first worker dispatch begins the measurement. A worker records its identity, consumes one unit, then yields or returns. The kernel makes every scheduling decision. No worker sleeps, and the timer is disabled to isolate policy effects from host speed and timer-based demotion.

The benchmark checks that each job received its full service demand. With zero-based turns, a job that runs on turns 2 and 6 has a response of 2, a wait of 3 between turns, and a turnaround of 7 if it finishes then. The timeline numbers those same turns 3 and 7 for display.

The contended batch needs 448 turns under every policy. The policies change who waits and who finishes first. The number of waits longer than 12 is a measure of long delays within a finite run. A finite experiment alone cannot establish starvation freedom. `SchedulingPolicyTest` also forces a generator to pick realtime on every draw and checks that ready background work still runs repeatedly with aging.

As a sensitivity check, repeating the contended workload with seeds 0 through 19 produced these longest background waits, in turns.

| Policy | Minimum | Median | Maximum |
| --- | ---: | ---: | ---: |
| Weighted | 44 | 63 | 84 |
| Aging | 12 | 14 | 17 |
| Round robin | 9 | 9 | 9 |

To reproduce the sample, build the JAR, then run this loop in Bash or Zsh. It prints the policy, seed and longest background wait for each run.

```sh
for seed in {0..19}; do
  java -jar target/os-simulator.jar scheduler --seed "$seed" --csv |
    awk -F, '$1 == "CONTENDED" {print $2, $3, $9}'
done
```

## How memory stays isolated

Each process has its own page table, but the two-entry TLB stores only a virtual page number and a frame number. Two processes can use virtual page zero for entirely different data. The kernel flushes the TLB when the running process changes. This trades cached translations for simple isolation. Keeping entries across switches would require address-space tags and careful handling of their reuse.

Freeing a range also flushes cached translations. On eviction, only translations to the selected frame are invalidated. The requesting process can evict one of its own pages, so waiting for a context switch would leave a stale mapping.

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

FIFO is the default so the fixed `stats` demo has a predictable eviction order. LRU benefits from recent reuse. Clock approximates that behavior with a circular scan. A cyclic scan longer than memory can defeat all three, which is why the benchmark keeps a random baseline.

### What counts as a disk write?

A page read back from swap keeps its slot. If the kernel evicts it again before the next write, the existing copy is current. A clean page with no slot can be recreated as zeros. Both count as writes avoided. A dirty page reuses its slot or allocates one, and the kernel releases the frame only after a full write succeeds. Freeing memory and process exit discard pages without counting evictions.

The paging benchmark uses separate random streams for page references, read/write choices, TLB slots and page victims. Every policy replays the same accesses and verifies the bytes it reads. The table reports simulated I/O counts. Measuring elapsed speed would require separate timing experiments that account for JVM warm-up, host scheduling and filesystem caching.

## Tracing and verification

The optional trace records event order within one boot. Each mapping carries its owning PID and virtual page number so swap events identify the victim even when another process triggered the fault. Trace lines omit message contents and memory values. The default sink emits nothing. Live tracing can change host timing, so the published benchmarks run with it disabled.

| Concern | Checks |
| --- | --- |
| Scheduler choice, wake-up order and aging | `SchedulerTest`, `SchedulingPolicyTest`, `SchedulerBenchmarkTest` |
| Thread handoff, messaging and fault containment | `KernelTest`, `KernelMessageTest`, `FaultTest` |
| Device routing, read limits and demo shutdown | `VFSTest`, `FaultTest`, `DemoTest` |
| TLB, page tables, replacement and cleanup | `HardwareTest`, `PageTableTest`, `FrameTableTest`, `PageReplacementTest`, `SwapTest` |
| Counter consistency and replay | `StatisticsTest`, `EventTraceTest`, `PagingBenchmarkTest` |

The tests use seeded draws, a controllable clock, explicit ticks and private temporary directories. Threaded tests relay assertion failures from worker threads to JUnit. The CI workflow also runs the packaged JAR and compares both benchmark CSVs and the scheduler SVG with the committed outputs.
