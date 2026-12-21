# OS Simulator (Java)

A multi-threaded operating system simulator with a kernel/userland split.

## Features

- Priority scheduler (realtime / interactive / background) with timer preemption and demotion
- Inter-process messaging (Ping/Pong demo)
- Virtual file system routing to pluggable devices (file, random)
- Virtual memory with 1 KB pages, a software-managed TLB and demand paging

## Run the demo

From the project directory with a JDK installed (tested with JDK 21), run

```sh
javac -d out src/*.java
java -cp out Main
```

The host thread starts the simulator once. The scheduled `Init` process in
`src/Main.java` starts the idle process and 20 PIGGY workers. After the workers
finish, the idle process keeps the simulator running. Press Ctrl+C to stop it.
To try another demo, change the calls inside `Init.main()`.

## Memory and fault handling

- `AllocateMemory(size)` rounds positive byte counts up to whole pages. It returns
  `-1` for a nonpositive size or if no contiguous range fits.
- `FreeMemory(pointer, size)` uses the same rounding. It returns `false` without
  changing memory if the pointer is unaligned, the size is nonpositive, or any
  page in the range is invalid or unallocated.
- Accessing an invalid or unallocated address, or using an invalid or closed
  device ID, logs a stack trace and terminates the calling process. Its devices,
  frames and swap slots become available to other processes.
- Freed swap slots are reused. The swap file can stay at its largest size.

## Run the regression tests

```sh
sh tests/run.sh
```

The script builds in a temporary directory and uses a separate swap file.
It checks allocation boundaries, TLB invalidation, message ordering, timer
handoff, fault isolation and swap reuse. The swap test keeps 1,100 pages live
against 1,024 physical frames for five rounds.
