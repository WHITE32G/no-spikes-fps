# No Spikes FPS 0.2.0-beta.2

Local test build for NeoForge 1.21.1 and Java 21. Replace the old SwapClock JAR with No-Spikes-FPS-0.2.0-beta.2-NeoForge-1.21.1.jar. Use one copy and set the in-game cap to 120 FPS with external caps disabled.

The sleep margin grows after delayed wake-ups and decays toward 1.35 ms. Longer margins can use more CPU. At a constant cap, look for [SwapClock] Summary in the launcher console after 3,600 capped frames at 120 FPS. lateBefore counts arrivals more than 0.5 ms late. lateWaiting counts waits that finished more than 0.5 ms late. Maxima are in microseconds. These are CPU-side timings before buffer swaps, not GPU display timestamps.

## Sodium 0.8.13 on Minecraft 1.21.1

At 90 FPS and above, the optional Sodium integration adjusts the estimated upload time available to newly scheduled terrain jobs. At 120 FPS the target varies between 0.35 and 1.25 ms per pass. The controller tracks recent frame cost excluding time in Sodium's uploadChunks and leaves room for scheduling jitter. Sodium retains the final say on urgent jobs, staging-buffer sizes and processing of completed results. Terrain can appear later under load.

For an A/B test, add -Dswapclock.disableChunkBudget=true to the Java arguments and restart to bypass the budget adjustments while keeping the frame limiter active. Remove that argument to restore adaptive scheduling. In the summary, budgetCuts counts reduced scheduling budgets, including passes with no jobs. maxUploadUs measures CPU time spent inside uploadChunks per frame. A nonzero budgetCuts confirms the budget hook ran. For diagnostic comparisons, keep the FPS cap, route, shaders and render distance the same.

## How it works

SwapClock waits immediately before GLFW swaps buffers. It reads the in-game FPS limit for the next frame, sleeps for most of the remaining interval and uses a short spin at the end. A late frame resets the schedule. The final spin can increase CPU use. Frames that take longer to render than the target interval can still stutter.

## Install

1. Copy No-Spikes-FPS-0.2.0-beta.2-NeoForge-1.21.1.jar into the client mods folder.
2. Disable other frame limiter mods and external caps for the test.
3. Set Max Framerate in Minecraft. At 120 FPS the target interval is 8.33 ms. Unlimited bypasses pacing after one frame.

## Build

Use a JDK 21 with javac, java and jar on PATH. Run ./build.ps1 in PowerShell 7 with a Prism Launcher installation containing NeoForge 21.1.268. Pass -Libraries to specify another Prism libraries directory. The script builds the mod and runs a synthetic timing check. Results depend on system scheduling and do not measure in-game performance.
