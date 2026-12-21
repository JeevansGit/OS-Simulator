# OS Simulator

A Java simulator for exploring how a kernel schedules processes, handles system calls and moves virtual pages between memory and disk. Each user process has a Java thread. Semaphores let the kernel choose which thread can run.

## Build and test

Use JDK 17 or newer. The Maven Wrapper downloads Maven and the build dependencies on the first run. On macOS or Linux, run these commands from the directory containing `pom.xml`.

```sh
./mvnw clean verify
java -jar target/os-simulator.jar
```

On Windows, use `mvnw.cmd clean verify`. In VS Code, open the directory containing `pom.xml` so the Java extension can discover the Maven project and its JUnit 5 tests.

The default demo starts 20 Piggy workers. Each prints `Piggy PASSED` after verifying all 100 KB of its virtual address space. The idle process stays alive after the workers finish. **Press Ctrl+C to stop a demo.** The test suite exits automatically.

## Choose a demo

Pass a demo name to the JAR, for example `java -jar target/os-simulator.jar pingpong`.

| Name | What to look for |
| --- | --- |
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

## How it works

```mermaid
flowchart TD
    D["Demo processes"] --> O["OS system calls"]
    O --> K["Kernel"]
    K --> S["Scheduler and process tables"]
    K --> M["Page tables and memory manager"]
    K --> V["Virtual file system"]
    M --> H["Physical memory and TLB"]
    M -->|Swap| V
    V --> F["File driver"]
    V --> R["Random driver"]
```

Production code lives under `src/main/java/simulator`. Tests live under `src/test/java/simulator`.

| Package | Responsibility |
| --- | --- |
| `kernel` | System calls, scheduling, process control blocks, cleanup and fault handling |
| `process` | Java threads, semaphore handoff and cooperative yielding |
| `memory` | Address translation, frame allocation, two-entry TLB and swap slots |
| `devices` | VFS handles, file I/O and random streams |
| `messaging` | Messages and payload copies |
| `demos` | Startup process and sample programs |

### Scheduling and system calls

The host calls `OS.startup(...)` once. A scheduled `UserlandProcess` uses `os()` to access its own kernel. For example, `os().allocateMemory(1024)` reserves one page. System calls use lower camel case throughout the packaged version.

The scheduler selects among realtime, interactive and background queues. A timer requests a yield every 250 ms. A worker switches when it calls `cooperate()`. Five expired quanta demote a worker by one priority level. Sleeping and waiting for a message also hand control back to the scheduler. If all remaining processes are waiting for messages and no sleeper can wake up, the kernel reports a deadlock.

### Memory and faults

- Each process has 100 virtual pages of 1,024 bytes. The simulated machine has 1,024 physical frames.
- Allocation rounds positive sizes up to whole pages. A nonpositive size or insufficient contiguous space returns `-1`.
- Freeing requires an aligned pointer, a positive size and an entirely allocated range. Invalid requests return `false` and leave the range unchanged.
- A TLB miss asks the kernel for a translation. A page without a frame needs a zero-filled frame or a reload from swap. The kernel clears cached translations on a process switch or successful free.
- When memory is full, the scheduler starts at a random position in the process list and looks for another process with a resident page. The kernel evicts that process's first resident page.
- A bad address, missing mapping or invalid device ID terminates the caller and logs a stack trace. Exit releases descriptors, frames and swap slots. The file can remain at its largest size while slots are reused.

## Run focused tests

```sh
./mvnw test
./mvnw -Dtest=SchedulerTest test
./mvnw -Dtest=FaultTest,SwapTest test
```

JUnit tests use seeded random generators, a controllable clock, explicit timer ticks and temporary files. The threaded integration tests exercise the real semaphore handoff. Maven writes the results to `target/surefire-reports/`.

`SwapTest` keeps 1,100 pages live against 1,024 frames. It checks 76 swap slots in each of five rounds, verifies reloaded data and checks that both freeing pages and exiting processes return their slots. Run this test to exercise paging even when the Piggy workers finish one at a time.
