# No Spikes FPS 0.2.0-beta.6

Minecraft FPS limiter for NeoForge 1.21.1 and Java 21. No Spikes FPS uses the in-game Max Framerate setting to smooth frame pacing at **60 FPS, 120 FPS** and other caps without RTSS. Long frames can still stutter.

**[Download Beta 6 for NeoForge 1.21.1](https://github.com/WHITE32G/no-spikes-fps/releases/download/v0.2.0-beta.6/No-Spikes-FPS-0.2.0-beta.6-NeoForge-1.21.1.jar)** · [All releases](https://github.com/WHITE32G/no-spikes-fps/releases)

Minecraft lists the mod as **SwapClock**. Remove any older version and install one JAR on the client. Set Max Framerate to your preferred cap and disable other FPS limiters.

| In-game cap | Target interval | Features |
| --- | --- | --- |
| 60 FPS | 16.67 ms | Core frame pacing and timing summaries |
| 90 FPS and above | Varies | Also enables early OpenGL submission and adaptive scheduling with compatible Sodium versions |
| 120 FPS | 8.33 ms | Also enables the one-frame queue, GPU feedback and detailed frame diagnostics |

## Beta 6 at 120 FPS

At the start of rendering, the mod checks up to three earlier OpenGL fences with a zero timeout. Two or more unfinished submissions at that point keep the CPU from starting the next tick ahead of presentation. The existing frame deadline still applies. The mod never waits for a fence to finish. The driver still controls its own queue.

A backlog or repeated GPU timeline spans of at least 8 ms lower the budget for new Sodium terrain jobs in stages. The controller relaxes as the backlog clears. Shader settings and urgent jobs stay unchanged. Terrain can take longer to appear. In the Stages log, peakPending is the largest observed fence count. cpuBackoffs counts decisions to bypass advance processing. budgetClamps counts reductions of the scheduling ceiling, including passes without jobs.

JFR samples Java and native stacks periodically. Hotspots lists the most frequent sampled methods on late frames and compares external classes on late versus normal frames. Samples are local, approximate and may be sparse. Library names, mixed-in code and longer frames can skew these rankings. Treat them as leads for repeatable comparisons. The listener adds profiling overhead.

For a comparison with Beta 5 behavior restart with -Dswapclock.disableGpuControl=true -Dswapclock.disableSamples=true. To isolate only terrain feedback use -Dswapclock.disableGpuBudget=true. To disable all JFR monitoring use -Dswapclock.disableProbe=true.

## Beta 5 scheduling and diagnostics

The queue measures tasks and client ticks even when they run after a swap. It estimates the next cost with a 0.5 ms margin and lowers that estimate gradually. Use -Dswapclock.legacyGuards=true to compare the previous scheduling rules with the same instrumentation. Timing changes may help some workloads and hurt others.

At 120 FPS each complete group of 3600 frames produces a Stages line. Compare late and normal means in microseconds, and inspect the single worst pre-wait frame separately. Tasks, tick, world, otherRender, swap and rest are CPU-side durations between consecutive swap requests. They can include blocking and work on the next tick. nestedUpload is already included in those durations. OtherRender includes the HUD and menus. Rest includes work outside the measured stages. Keep startup and menu transitions separate from world traversal.

gpuSpanUs uses deferred OpenGL timestamps around GameRenderer.render. Driver queue gaps may contribute. This span is neither GPU utilization nor scanout time. Pending samples at window boundaries are omitted. To turn these queries off restart with -Dswapclock.disableGpuProbe=true. To disable the queue use -Dswapclock.disableBuffer=true.

The sleep margin grows after delayed wake-ups and decays toward 1.35 ms. Longer margins can use more CPU. At a constant cap, look for [SwapClock] Summary in the launcher console after 3,600 capped frames at 120 FPS. lateBefore counts arrivals more than 0.5 ms late. lateWaiting counts waits that finished more than 0.5 ms late. Maxima are in microseconds. These are CPU-side timings before buffer swaps, not GPU display timestamps.

## Beta 4 at 120 FPS

The optional one-frame queue retains the finished image in the OpenGL back buffer. When the previous swap leaves enough slack, the client starts processing the next iteration before presenting that image. Deadline checks precede scheduled tasks and client ticks. Presentation stays on the render thread and occurs before rendering the next image. Long tasks can still block the swap. Input sampling may move earlier, increasing perceived latency. No shader changes or extra framebuffer copies are involved.

Use -Dswapclock.disableBuffer=true to compare against immediate pacing in the same build. Keep the shader, cap, monitor settings and route fixed. Summary reports buffered frames and bufferOverruns (queued frames arriving over 0.5 ms late). At other caps the queue is bypassed.

The JFR listener watches GCPhasePause and render-thread ZAllocationStall events. GcWindow compares batches of 3600 consecutive 120 FPS intervals against recorded events after a four-second reporting delay. late counts intervals over 8.833 ms. lateWithEither counts late intervals overlapping one or both kinds of event, onTimeWithEither counts the same among timely frames. maxOverlapUs is the largest individual event overlap. Timings are approximate. A coincident pause may be much smaller than a hitch. Concurrent GC CPU contention and driver display timing are outside this measurement. The listener adds recording overhead and uses bounded temporary JFR storage. Disable with -Dswapclock.disableProbe=true. No GC flags are changed.

BufferTest with the smoke argument exercises JFR in a separate test JVM. GLTest uses a hidden GLFW window and synthetic CPU work, first with a tick every sixth frame coinciding with 7.5 ms render work, or 10 ms with the overloaded argument. Use LWJGL 3.3.3 core, GLFW and OpenGL with matching natives on the test classpath. Neither test measures Minecraft or actual display scanout.

## Early OpenGL submission

At caps of 90 FPS and above, if more than 0.5 ms remains, the mod calls glFlush before waiting so buffered rendering commands can start sooner. There is no glFinish, generated frame or forced swap interval. This may cost extra driver time. Compare the same route with -Dswapclock.disableEarlyFlush=true after restarting.

earlyFlushes counts early submissions and maxFlushUs measures CPU time around the call. lateHalfToTwoMs counts arrivals over 0.5 ms and up to 2 ms late. maxSwapUs measures CPU time inside GLFW swap. swapAtWorstUs and uploadAtWorstUs describe the longest interval, including the preceding swap. worstEpochMs is the approximate end of that interval in Unix milliseconds for comparing with timestamped JVM logs. None of these metrics measure scanout or prove a GC pause.

## Sodium 0.8.13 on Minecraft 1.21.1

At 90 FPS and above, the optional Sodium integration adjusts the estimated upload time available to newly scheduled terrain jobs. At 120 FPS the target varies between 0.35 and 1.25 ms per pass. The controller tracks recent frame cost excluding time in Sodium's uploadChunks and leaves room for scheduling jitter. Sodium retains the final say on urgent jobs, staging-buffer sizes and processing of completed results. Terrain can appear later under load.

For an A/B test, add -Dswapclock.disableChunkBudget=true to the Java arguments and restart to bypass the budget adjustments while keeping the frame limiter active. Remove that argument to restore adaptive scheduling. In the summary, budgetCuts counts reduced scheduling budgets, including passes with no jobs. maxUploadUs measures CPU time spent inside uploadChunks per frame. A nonzero budgetCuts confirms the budget hook ran. For diagnostic comparisons, keep the FPS cap, route, shaders and render distance the same.

## How it works

SwapClock waits immediately before GLFW swaps buffers. It reads the in-game FPS limit for the next frame, sleeps for most of the remaining interval and uses a short spin at the end. A late frame resets the schedule. The final spin can increase CPU use. Frames that take longer to render than the target interval can still stutter.

## Install

1. Copy No-Spikes-FPS-0.2.0-beta.6-NeoForge-1.21.1.jar into the client mods folder.
2. Disable other frame limiter mods and external caps for the test.
3. Set Max Framerate in Minecraft. Choose 60 FPS for a 16.67 ms target or 120 FPS for 8.33 ms. Unlimited bypasses pacing after one frame.

## Build

Use a JDK 21 with javac, java and jar on PATH. Run ./build.ps1 in PowerShell 7 with a Prism Launcher installation containing NeoForge 21.1.268. Pass -Libraries to specify another Prism libraries directory. The script builds the mod and runs a synthetic timing check. Results depend on system scheduling and do not measure in-game performance.
