# No Spikes FPS 0.2.0-beta.7

Client-side Minecraft frame limiter for NeoForge 1.21.1 and Java 21. Beta 7 applies adaptive frame pacing, one-frame buffering, GPU feedback, scheduling for compatible Sodium versions and local diagnostics at every positive cap reported by Minecraft.

**[Download Beta 7 for NeoForge 1.21.1](https://github.com/WHITE32G/no-spikes-fps/releases/download/v0.2.0-beta.7/No-Spikes-FPS-0.2.0-beta.7-NeoForge-1.21.1.jar)** · [Release notes](https://github.com/WHITE32G/no-spikes-fps/releases/tag/v0.2.0-beta.7)

**All optimizations now adapt to any FPS cap set in Minecraft**, including 30, 60, 75, 100, 120, 144, 165 and 240 FPS. Change the cap while playing. No restart is needed.

## Installation

Close Minecraft and replace the old SwapClock or No Spikes FPS JAR with No-Spikes-FPS-0.2.0-beta.7-NeoForge-1.21.1.jar. Keep one copy. Minecraft lists the mod as SwapClock. Set Max Framerate and disable competing caps when testing. The mod follows the effective cap, including background limits. It does not add slider values or control external limiters. Unlimited bypasses pacing after any pending frame.

## Adaptive pacing

The target interval is 1000 divided by FPS in milliseconds. At 60 FPS this gives 16.67 ms, at 120 FPS 8.33 ms and at 240 FPS 4.17 ms. The previous cap stays with an already queued image. New frames use the updated limit. A missed deadline starts a fresh interval without a catch-up burst.

On supported Windows systems the client uses a private [high-resolution waitable timer](https://learn.microsoft.com/en-us/windows/win32/api/synchapi/nf-synchapi-createwaitabletimerexw) through JNA, followed by a short spin. Other systems use Java sleep and spin. Wake-up overshoot adjusts the safety margin. The spin uses some CPU.

When there is enough time, the next iteration can process tasks and ticks while the previous image remains in the OpenGL back buffer. This can increase input latency. Early OpenGL submission and nonblocking fences track work in flight. Two unfinished submissions or repeated long GPU spans reduce the allowance for scheduling new Sodium terrain jobs. The CPU avoids advancing the next iteration when a backlog is detected. Shader and world settings remain unchanged. Distant chunks can appear later. A long render or tick can still miss the target.

## Diagnostics

Keep a constant cap for 30 times the FPS in frames (1800 frames at 60 FPS, 3600 at 120). A cap change starts a new batch. Search the launcher log for [SwapClock]. A frame is late when it exceeds its target by more than 0.5 ms. Times ending in Us are microseconds.

- Summary separates arrival delays and waits at the limiter. The timings are CPU-side swap requests.
- Stages compares client tasks, ticks, world rendering, other rendering and swaps. nestedUpload is already included in the other measurements. GPU timestamp spans can include idle time. They do not measure monitor scanout.
- GcWindow and Hotspots appear after a short delay when JFR is available. They report GC overlaps and sampled render-thread stacks. Samples may be sparse and cannot establish causality.

For comparisons use the same route, cap and shader. Add a JVM flag and restart to disable individual features. Available flags include -Dswapclock.disableHighResTimer=true, -Dswapclock.disableBuffer=true, -Dswapclock.disableEarlyFlush=true, -Dswapclock.disableChunkBudget=true, -Dswapclock.disableGpuControl=true, -Dswapclock.disableGpuBudget=true, -Dswapclock.disableGpuProbe=true, -Dswapclock.disableSamples=true and -Dswapclock.disableProbe=true. The last option disables all JFR diagnostics.

## Build

Use JDK 21 and PowerShell 7 with Prism Launcher libraries for NeoForge 21.1.268, LWJGL 3.3.3 and JNA 5.14.0. Run ./build.ps1 and optionally pass -Libraries for a different libraries directory. Bench runs synthetic timing checks. GLTest separately uses a hidden GLFW window and requires the matching native libraries. Neither test measures Minecraft performance.
